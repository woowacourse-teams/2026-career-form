import os
import re
import subprocess
import tempfile
import unittest
from pathlib import Path

import yaml

from harness.lib.pr_contract import validate_pr


ROOT = Path(__file__).resolve().parents[2]
WORKFLOWS = ROOT / ".github" / "workflows"
# macOS의 bash 3.2에는 mapfile이 없어 테스트에서만 같은 동작을 채운다.
MAPFILE_SHIM = (
    "type mapfile >/dev/null 2>&1 || mapfile() { releases=(); "
    'while IFS= read -r line; do releases+=("$line"); done; }\n'
)


def _condition(expression: str, **values: str) -> bool:
    """GitHub Actions의 if 조건식을 주어진 값으로 계산한다."""
    text = expression.replace("always()", "True")
    for name, value in values.items():
        text = text.replace(
            {
                "event": "github.event_name",
                "kind": "needs.classify.outputs.kind",
                "attempted": "needs.deploy.outputs.attempted",
                "result": "needs.deploy.result",
            }[name],
            repr(value),
        )
    text = text.replace("&&", " and ").replace("||", " or ")
    return bool(eval(text, {"__builtins__": {}}))  # noqa: S307


def _isolated_git_env(**extra: str) -> dict[str, str]:
    # Git 훅 안에서는 GIT_DIR 등이 실제 저장소를 가리키므로 임시 저장소 명령에서 제거한다.
    env = {key: value for key, value in os.environ.items() if not key.startswith("GIT_")}
    env.update(extra)
    return env


class WorkflowContractTest(unittest.TestCase):
    def test_backend_ci_runs_gradle_contract_on_pull_requests(self) -> None:
        workflow = self._workflow("backend-ci.yml")

        self.assertIn("pull_request", workflow["on"])
        job = workflow["jobs"]["backend"]
        self.assertEqual("ubuntu-latest", job["runs-on"])
        build_step = next(
            step for step in job["steps"] if "./gradlew" in step.get("run", "")
        )
        self.assertEqual("backend", build_step["working-directory"])
        self.assertIn("clean check bootJar", build_step["run"])
        self.assertNotIn("self-hosted", str(workflow))

    def test_frontend_ci_runs_only_for_frontend_changes(self) -> None:
        workflow = self._workflow("frontend-ci.yml")
        expected_paths = ["frontend/**", ".github/workflows/frontend-ci.yml"]

        self.assertEqual(expected_paths, workflow["on"]["pull_request"]["paths"])
        self.assertEqual(expected_paths, workflow["on"]["push"]["paths"])
        self.assertEqual(["develop", "main"], workflow["on"]["push"]["branches"])
        test_job = workflow["jobs"]["test"]
        self.assertEqual(
            [str(shard) for shard in range(1, 9)],
            [str(shard) for shard in test_job["strategy"]["matrix"]["shard"]],
        )
        shard_step = next(
            step for step in test_job["steps"] if "coverage:shard" in step.get("run", "")
        )
        self.assertIn("--maxWorkers=1", shard_step["run"])
        self.assertEqual("test", workflow["jobs"]["coverage"]["needs"])

    def test_development_builds_arm64_then_deploys_digest(self) -> None:
        workflow = self._workflow("deploy-development.yml")

        self.assertEqual(["develop"], workflow["on"]["push"]["branches"])
        build = workflow["jobs"]["build"]
        deploy = workflow["jobs"]["deploy"]
        image_step = next(
            step for step in build["steps"] if step.get("id") == "image"
        )
        self.assertEqual(
            "${{ steps.image.outputs.digest }}", build["outputs"]["digest"]
        )
        self.assertEqual("linux/arm64", image_step["with"]["platforms"])
        self.assertEqual("true", image_step["with"]["push"])
        self.assertIn("${{ github.sha }}", image_step["with"]["tags"])
        self.assertEqual(
            ["self-hosted", "linux", "ARM64", "development"], deploy["runs-on"]
        )
        self.assertEqual("development", deploy["environment"])
        self.assertEqual("deploy-development", deploy["concurrency"]["group"])
        self.assertEqual("false", deploy["concurrency"]["cancel-in-progress"])
        self.assertEqual("dev", deploy["env"]["SPRING_PROFILES_ACTIVE"])
        self.assertEqual(
            "${{ vars.DOCKERHUB_IMAGE }}@${{ needs.build.outputs.digest }}",
            deploy["env"]["BACKEND_IMAGE"],
        )
        checkout = next(
            step
            for step in deploy["steps"]
            if step.get("uses", "").startswith("actions/checkout@")
        )
        self.assertEqual("${{ github.sha }}", checkout["with"]["ref"])
        self.assertIn("infra/scripts/deploy.sh", deploy["steps"][-1]["run"])

    def test_release_push_only_verifies_and_publishes_the_image(self) -> None:
        workflow = self._workflow("release-image.yml")

        self.assertEqual("릴리스 이미지 준비", workflow["name"])
        self.assertEqual(["release/**"], workflow["on"]["push"]["branches"])
        self.assertEqual({"contents": "read"}, workflow["permissions"])
        self.assertEqual(["build"], list(workflow["jobs"]))
        build = workflow["jobs"]["build"]
        self.assertEqual("ubuntu-latest", build["runs-on"])
        self.assertNotIn("environment", build)
        steps = build["steps"]
        gradle = next(step for step in steps if "./gradlew" in step.get("run", ""))
        image = next(step for step in steps if step.get("id") == "image")
        self.assertIn("clean check bootJar", gradle["run"])
        self.assertLess(steps.index(gradle), steps.index(image))
        self.assertEqual("linux/arm64", image["with"]["platforms"])
        self.assertEqual("true", image["with"]["push"])

    def test_no_workflow_targets_the_removed_staging_server(self) -> None:
        for path in sorted(WORKFLOWS.glob("*.yml")):
            workflow = self._workflow(path.name)
            for name, job in workflow["jobs"].items():
                with self.subTest(workflow=path.name, job=name):
                    self.assertNotIn("staging", str(job.get("runs-on", "")))
                    self.assertNotIn("staging", str(job.get("environment", "")))
            with self.subTest(workflow=path.name):
                text = path.read_text(encoding="utf-8")
                self.assertNotRegex(text, r"(?i)staging|스테이징")

    def test_production_looks_up_the_tag_that_release_publishes(self) -> None:
        release = self._workflow("release-image.yml")
        production = self._workflow("deploy-production.yml")
        published = next(
            step for step in release["jobs"]["build"]["steps"]
            if step.get("id") == "image"
        )
        lookup = next(
            step for step in production["jobs"]["image"]["steps"]
            if step.get("id") == "release"
        )

        # release PR의 head SHA가 곧 release 이미지를 만든 커밋이다.
        self.assertEqual(
            published["with"]["tags"].replace(
                "${{ github.sha }}", "${{ needs.classify.outputs.head_sha }}"
            ),
            lookup["env"]["IMAGE_TAG"],
        )

    def test_deploy_jobs_inject_the_repository_openai_secret_only_at_runtime(self) -> None:
        for filename in (
            "deploy-development.yml",
            "deploy-production.yml",
        ):
            with self.subTest(filename=filename):
                workflow = self._workflow(filename)
                deploy = workflow["jobs"]["deploy"]

                self.assertEqual(
                    "${{ secrets.OPENAI_API_KEY }}",
                    deploy["env"]["OPENAI_API_KEY"],
                )
                for job_name, job in workflow["jobs"].items():
                    if job_name != "deploy":
                        self.assertNotIn("OPENAI_API_KEY", str(job))

    def test_deploy_jobs_alone_receive_address_search_key(self) -> None:
        for filename in (
            "deploy-development.yml",
            "deploy-production.yml",
        ):
            with self.subTest(filename=filename):
                workflow = self._workflow(filename)
                self.assertEqual(
                    "${{ secrets.JUSO_API_KEY }}",
                    workflow["jobs"]["deploy"]["env"]["JUSO_API_KEY"],
                )
                for job_name, job in workflow["jobs"].items():
                    if job_name != "deploy":
                        self.assertNotIn("JUSO_API_KEY", str(job))

    def test_deploy_jobs_alone_receive_jev_provider_settings(self) -> None:
        for filename in (
            "deploy-development.yml",
            "deploy-production.yml",
        ):
            with self.subTest(filename=filename):
                workflow = self._workflow(filename)
                deploy = workflow["jobs"]["deploy"]
                self.assertEqual(
                    "${{ secrets.TYPESAFE_API_KEY }}",
                    deploy["env"]["TYPESAFE_API_KEY"],
                )
                self.assertEqual(
                    "${{ vars.CAREER_FORM_JEV_DATA_POLICY_REVIEWED }}",
                    deploy["env"]["CAREER_FORM_JEV_DATA_POLICY_REVIEWED"],
                )
                for job_name, job in workflow["jobs"].items():
                    if job_name != "deploy":
                        self.assertNotIn("TYPESAFE_API_KEY", str(job))

    def test_deploy_jobs_inject_llm_enabled_variable_only_at_runtime(self) -> None:
        for filename in (
            "deploy-development.yml",
            "deploy-production.yml",
        ):
            with self.subTest(filename=filename):
                workflow = self._workflow(filename)
                deploy = workflow["jobs"]["deploy"]

                self.assertEqual(
                    "${{ vars.CAREER_FORM_LLM_ENABLED }}",
                    deploy["env"].get("CAREER_FORM_LLM_ENABLED"),
                )
                self.assertNotIn(
                    "CAREER_FORM_LLM_ENABLED", workflow.get("env", {})
                )
                for job_name, job in workflow["jobs"].items():
                    if job_name != "deploy":
                        self.assertNotIn("CAREER_FORM_LLM_ENABLED", str(job))

    def test_start_release_creates_one_release_branch_and_draft_pr(self) -> None:
        workflow = self._workflow("start-release.yml")

        release_input = workflow["on"]["workflow_dispatch"]["inputs"]["version"]
        self.assertEqual("true", release_input["required"])
        self.assertEqual("write", workflow["permissions"]["contents"])
        self.assertEqual("write", workflow["permissions"]["pull-requests"])
        self.assertEqual("write", workflow["permissions"]["actions"])
        self.assertEqual("start-release", workflow["concurrency"]["group"])
        self.assertEqual("false", workflow["concurrency"]["cancel-in-progress"])
        script = "\n".join(
            step.get("run", "") for step in workflow["jobs"]["start"]["steps"]
        )
        self.assertIn(
            "^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$",
            script,
        )
        self.assertIn("refs/heads/release/", script)
        self.assertIn("git switch --create", script)
        self.assertIn("origin/develop", script)
        self.assertIn("gh pr create", script)
        self.assertIn("--draft", script)
        self.assertIn("--base main", script)
        self.assertIn("--body-file", script)
        dispatched = re.findall(r"gh workflow run (\S+)", script)
        self.assertEqual(["release-image.yml"], dispatched)
        self.assertTrue((WORKFLOWS / dispatched[0]).is_file())
        self.assertIn('--ref "$branch"', script)

    def test_start_release_accepts_optional_develop_base_commit(self) -> None:
        workflow = self._workflow("start-release.yml")

        ref_input = workflow["on"]["workflow_dispatch"]["inputs"]["ref"]
        self.assertEqual("false", ref_input["required"])
        self.assertEqual("", ref_input.get("default", ""))
        steps = workflow["jobs"]["start"]["steps"]
        base = next(step for step in steps if step.get("id") == "base")
        self.assertLess(
            steps.index(base),
            next(
                index for index, step in enumerate(steps)
                if "git switch --create" in step.get("run", "")
            ),
        )
        self.assertEqual("${{ inputs.ref }}", base["env"]["REF_INPUT"])
        self.assertNotIn("${{", base["run"])
        self.assertIn("merge-base --is-ancestor", base["run"])
        create = next(step for step in steps if "gh pr create" in step.get("run", ""))
        self.assertEqual("${{ steps.base.outputs.sha }}", create["env"]["RELEASE_SHA"])
        self.assertEqual(
            "${{ steps.base.outputs.source }}", create["env"]["BASE_SOURCE"]
        )
        self.assertIn('git switch --create "$branch" "$RELEASE_SHA"', create["run"])
        self.assertNotIn("git rev-parse origin/develop", create["run"])

    def test_start_release_base_commit_resolves_only_develop_history(self) -> None:
        workflow = self._workflow("start-release.yml")
        base = next(
            step for step in workflow["jobs"]["start"]["steps"]
            if step.get("id") == "base"
        )
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            repo = self._release_repository(root)
            git = lambda *args: subprocess.run(
                ["git", "-C", str(repo), *args],
                check=True, capture_output=True, text=True, env=_isolated_git_env(),
            ).stdout.strip()
            older = git("rev-parse", "origin/develop~1")
            head = git("rev-parse", "origin/develop")
            side = git("rev-parse", "side")
            hex_tag = next(
                name for name in ("abcdef0", "fedcba9") if not head.startswith(name)
            )
            git("tag", hex_tag, head)

            cases = {
                hex_tag: (1, None, None),
                "": (0, head, "develop HEAD"),
                older[:7]: (0, older, "지정 커밋"),
                older.upper(): (0, older, "지정 커밋"),
                side: (1, None, None),
                "0" * 40: (1, None, None),
                "develop": (1, None, None),
                "HEAD~1": (1, None, None),
            }
            for value, (code, sha, source) in cases.items():
                with self.subTest(ref=value):
                    output = root / f"output-{len(list(root.iterdir()))}"
                    output.write_text("", encoding="utf-8")
                    result = subprocess.run(
                        ["bash", "-c", base["run"]], cwd=repo,
                        check=False, capture_output=True, text=True,
                        env=_isolated_git_env(
                            REF_INPUT=value, GITHUB_OUTPUT=str(output),
                        ),
                    )
                    self.assertEqual(code, result.returncode, result.stderr)
                    outputs = dict(
                        line.split("=", 1)
                        for line in output.read_text(encoding="utf-8").splitlines()
                    )
                    if code:
                        self.assertEqual({}, outputs)
                        self.assertTrue(result.stderr.strip())
                    else:
                        self.assertEqual({"sha": sha, "source": source}, outputs)

    def test_generated_release_body_passes_current_pr_contract(self) -> None:
        workflow = self._workflow("start-release.yml")
        step = next(
            step for step in workflow["jobs"]["start"]["steps"]
            if "gh pr create" in step.get("run", "")
        )
        release_sha = "0123456789012345678901234567890123456789"
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for name in ("git", "gh"):
                executable = root / name
                executable.write_text("#!/bin/sh\nexit 0\n", encoding="utf-8")
                executable.chmod(0o700)
            result = subprocess.run(
                ["bash", "-c", step["run"]], check=False, capture_output=True, text=True,
                env={
                    **os.environ, "VERSION": "1.2.0", "RUNNER_TEMP": directory,
                    "RELEASE_SHA": release_sha, "BASE_SOURCE": "지정 커밋",
                    "PATH": f"{directory}:{os.environ['PATH']}",
                },
            )
            self.assertEqual(0, result.returncode, result.stderr)
            body = (root / "release-pr.md").read_text(encoding="utf-8")
        self.assertIn(f"지정 커밋 `{release_sha}`", body)
        checks = (
            "가장 최근에 배포된 커밋", "개발 서버에서 동작을 확인",
            "`develop`에서 고쳐", "Merge Commit",
        )
        positions = [body.find(check) for check in checks]
        self.assertNotIn(-1, positions, dict(zip(checks, positions)))
        self.assertEqual(sorted(positions), positions)
        validation = validate_pr({
            "title": "[Release] 1.2.0 운영 반영", "body": body,
            "head": {"ref": "release/1.2.0"}, "base": {"ref": "main"},
        })
        self.assertTrue(validation.is_valid, validation.errors)

    def test_dispatched_release_image_uses_the_dispatched_release_ref_sha(self) -> None:
        workflow = self._workflow("release-image.yml")

        self.assertIn("workflow_dispatch", workflow["on"])
        self.assertNotIn("paths", workflow["on"]["push"])
        build = workflow["jobs"]["build"]
        checkout = next(
            step
            for step in build["steps"]
            if step.get("uses", "").startswith("actions/checkout@")
        )
        image = next(step for step in build["steps"] if step.get("id") == "image")
        self.assertEqual("${{ github.sha }}", checkout["with"]["ref"])
        self.assertIn("${{ github.sha }}", image["with"]["tags"])

    def test_manual_deploys_run_only_on_their_own_branch(self) -> None:
        for filename, branch, first_job in (
            ("deploy-development.yml", "develop", "build"),
            ("deploy-production.yml", "main", "classify"),
        ):
            with self.subTest(filename=filename):
                workflow = self._workflow(filename)
                self.assertIn("workflow_dispatch", workflow["on"])
                self.assertEqual([branch], workflow["on"]["push"]["branches"])
                self.assertEqual(
                    f"github.ref == 'refs/heads/{branch}'",
                    workflow["jobs"][first_job]["if"],
                )

    def test_production_runs_the_expected_steps_for_each_start_and_last_merge(self) -> None:
        jobs = self._workflow("deploy-production.yml")["jobs"]
        steps = jobs["image"]["steps"]
        lookup = next(step for step in steps if step.get("id") == "release")["if"]
        build = next(step for step in steps if step.get("id") == "hotfix")["if"]
        followers = ("release-success", "hotfix-success", "revert-aligned")
        # (시작한 방법, 마지막 병합) -> (배포 여부, 이미지, 배포 뒤의 job)
        expected = {
            ("push", "release"): (True, "lookup", {"release-success"}),
            ("push", "hotfix"): (True, "build", {"hotfix-success"}),
            ("push", "revert"): (False, None, {"revert-aligned"}),
            ("workflow_dispatch", "release"): (True, "lookup", set()),
            ("workflow_dispatch", "hotfix"): (True, "build", set()),
            ("workflow_dispatch", "revert"): (True, "build", set()),
        }
        for (event, kind), (deploys, source, after) in expected.items():
            with self.subTest(event=event, kind=kind):
                for name in ("image", "deploy"):
                    self.assertEqual(
                        deploys,
                        _condition(jobs[name]["if"], event=event, kind=kind),
                        name,
                    )
                if deploys:
                    self.assertEqual(
                        (source == "lookup", source == "build"),
                        (
                            _condition(lookup, event=event, kind=kind),
                            _condition(build, event=event, kind=kind),
                        ),
                    )
                result = "success" if deploys else "skipped"
                self.assertEqual(
                    after,
                    {
                        name for name in followers
                        if _condition(
                            jobs[name]["if"], event=event, kind=kind, result=result
                        )
                    },
                )

    def test_only_a_failed_merge_deploy_opens_a_revert_pr(self) -> None:
        revert = self._workflow("deploy-production.yml")["jobs"]["revert"]["if"]
        for event, kind, expected in (
            ("push", "release", True),
            ("push", "hotfix", True),
            ("push", "revert", False),
            ("workflow_dispatch", "release", False),
            ("workflow_dispatch", "hotfix", False),
            ("workflow_dispatch", "revert", False),
        ):
            with self.subTest(event=event, kind=kind):
                self.assertEqual(
                    expected,
                    _condition(
                        revert, event=event, kind=kind,
                        attempted="true", result="failure",
                    ),
                )

    def test_hotfix_sync_skips_branches_that_already_contain_main(self) -> None:
        cases = (
            ({"develop": "2"}, ["develop"]),
            ({"develop": "0"}, []),
            ({"develop": "0", "release/1.2.0": "1"}, ["release/1.2.0"]),
            ({"develop": "1", "release/1.2.0": "0"}, ["develop"]),
        )
        for ahead, expected in cases:
            with self.subTest(ahead=ahead):
                result, created = self._run_hotfix_sync(ahead)
                self.assertEqual(0, result.returncode, result.stderr)
                self.assertEqual(expected, created)

    def test_hotfix_sync_fails_when_the_difference_cannot_be_read(self) -> None:
        result, created = self._run_hotfix_sync({"develop": "error"})

        self.assertNotEqual(0, result.returncode)
        self.assertEqual([], created)

    def test_production_reuses_release_digest_and_builds_hotfix(self) -> None:
        workflow = self._workflow("deploy-production.yml")

        self.assertEqual(["main"], workflow["on"]["push"]["branches"])
        classify_script = "\n".join(
            step.get("run", "")
            for step in workflow["jobs"]["classify"]["steps"]
        )
        self.assertIn("commits/${GITHUB_SHA}/pulls", classify_script)
        self.assertIn("classify-main-merge.py", classify_script)
        self.assertIn('"$GITHUB_EVENT_PATH" "$pulls" "$GITHUB_SHA"', classify_script)

        image = workflow["jobs"]["image"]
        release = next(step for step in image["steps"] if step.get("id") == "release")
        hotfix = next(step for step in image["steps"] if step.get("id") == "hotfix")
        self.assertIn("needs.classify.outputs.head_sha", release["env"]["IMAGE_TAG"])
        self.assertIn("imagetools inspect", release["run"])
        self.assertEqual("linux/arm64", hotfix["with"]["platforms"])
        self.assertEqual("true", hotfix["with"]["push"])
        self.assertIn("${{ github.sha }}", hotfix["with"]["tags"])

        deploy = workflow["jobs"]["deploy"]
        self.assertEqual(
            ["self-hosted", "linux", "ARM64", "production"], deploy["runs-on"]
        )
        self.assertEqual("production", deploy["environment"])
        self.assertEqual("prod", deploy["env"]["SPRING_PROFILES_ACTIVE"])
        self.assertIn("kind != 'revert'", deploy["if"])
        checkout = next(
            step
            for step in deploy["steps"]
            if step.get("uses", "").startswith("actions/checkout@")
        )
        self.assertEqual("${{ github.sha }}", checkout["with"]["ref"])

    def test_production_failure_creates_draft_revert_pr(self) -> None:
        workflow = self._workflow("deploy-production.yml")
        revert = workflow["jobs"]["revert"]
        script = "\n".join(step.get("run", "") for step in revert["steps"])

        self.assertIn("needs.deploy.outputs.attempted == 'true'", revert["if"])
        self.assertIn("needs.deploy.result == 'failure'", revert["if"])
        self.assertNotIn("needs.image.result == 'failure'", revert["if"])
        self.assertEqual("write", revert["permissions"]["contents"])
        self.assertEqual("write", revert["permissions"]["pull-requests"])
        self.assertIn("revert/${GITHUB_SHA}", script)
        self.assertIn("git revert --no-edit -m 1", script)
        self.assertIn("git revert --no-edit", script)
        self.assertIn("gh pr create", script)
        self.assertIn("--draft", script)
        self.assertIn("--base main", script)
        self.assertIn("kind != 'revert'", revert["if"])

    def test_release_production_deploy_validates_the_merged_source_tree(self) -> None:
        workflow = self._workflow("deploy-production.yml")
        image = workflow["jobs"]["image"]
        script = "\n".join(step.get("run", "") for step in image["steps"])
        gradle_step = next(
            step for step in image["steps"] if "./gradlew" in step.get("run", "")
        )

        self.assertIn("needs.classify.outputs.head_sha", script)
        self.assertIn("git diff --quiet", script)
        self.assertIn("^{tree}", script)
        self.assertIn("clean check bootJar", gradle_step["run"])
        self.assertNotIn("if", gradle_step)

    def test_successful_production_deploy_creates_sync_metadata(self) -> None:
        workflow = self._workflow("deploy-production.yml")
        release = workflow["jobs"]["release-success"]
        hotfix = workflow["jobs"]["hotfix-success"]
        release_script = "\n".join(
            step.get("run", "") for step in release["steps"]
        )
        hotfix_script = "\n".join(
            step.get("run", "") for step in hotfix["steps"]
        )

        self.assertIn("needs.deploy.result == 'success'", release["if"])
        step = next(step for step in release["steps"] if "env" in step)
        self.assertEqual("${{ needs.classify.outputs.head_sha }}", step["env"]["RELEASE_SHA"])
        self.assertEqual("${{ needs.deploy.result }}", step["env"]["DEPLOY_RESULT"])
        self.assertIn("git tag", release_script)
        self.assertIn("--base develop", release_script)
        self.assertIn("--head", release_script)
        self.assertIn("needs.deploy.result == 'success'", hotfix["if"])
        self.assertIn("--head main", hotfix_script)
        self.assertIn('gh pr create --base "$base" --head main', hotfix_script)
        self.assertIn("create_sync_pr develop", hotfix_script)
        self.assertIn('startswith("release/")', hotfix_script)

    def test_release_sync_merge_deletes_release_branch(self) -> None:
        workflow = self._workflow("complete-release-sync.yml")

        self.assertEqual(
            ["closed"], workflow["on"]["pull_request"]["types"]
        )
        self.assertEqual(
            ["develop"], workflow["on"]["pull_request"]["branches"]
        )
        cleanup = workflow["jobs"]["cleanup"]
        script = "\n".join(step.get("run", "") for step in cleanup["steps"])
        self.assertIn("pull_request.merged == true", cleanup["if"])
        self.assertIn("release/", cleanup["if"])
        checkout = next(
            step for step in cleanup["steps"]
            if step.get("uses", "").startswith("actions/checkout@")
        )
        self.assertEqual("${{ github.sha }}", checkout["with"]["ref"])
        self.assertEqual("write", cleanup["permissions"]["contents"])

    def test_merged_work_branch_cleanup_contract(self) -> None:
        workflow = self._workflow("cleanup-merged-branch.yml")

        trigger = workflow["on"]["pull_request"]
        self.assertEqual(["closed"], trigger["types"])
        self.assertEqual(["develop", "main", "release/**"], trigger["branches"])
        self.assertEqual({"contents": "read"}, workflow["permissions"])
        cleanup = workflow["jobs"]["cleanup"]
        self.assertIn("pull_request.merged == true", cleanup["if"])
        self.assertIn(
            "pull_request.head.repo.full_name == github.repository", cleanup["if"]
        )
        for refused in ("'main'", "'develop'", "'release/'"):
            self.assertIn(refused, cleanup["if"])
        self.assertEqual(
            {"contents": "write", "pull-requests": "read"}, cleanup["permissions"]
        )
        checkout = next(
            step for step in cleanup["steps"]
            if step.get("uses", "").startswith("actions/checkout@")
        )
        self.assertEqual("${{ github.sha }}", checkout["with"]["ref"])
        step = next(step for step in cleanup["steps"] if "run" in step)
        self.assertEqual(
            "${{ github.event.pull_request.head.ref }}", step["env"]["HEAD_REF"]
        )
        self.assertNotIn("${{", step["run"])
        self.assertIn("release-sync.py cleanup-work-branch", step["run"])

    def test_new_workflows_pin_external_actions_to_full_commit_sha(self) -> None:
        for filename in (
            "backend-ci.yml",
            "deploy-development.yml",
            "start-release.yml",
            "release-image.yml",
            "deploy-production.yml",
            "complete-release-sync.yml",
            "cleanup-merged-branch.yml",
        ):
            workflow = self._workflow(filename)
            for job in workflow["jobs"].values():
                for step in job.get("steps", []):
                    uses = step.get("uses")
                    if uses:
                        with self.subTest(filename=filename, uses=uses):
                            self.assertRegex(uses, r"^[^@]+@[0-9a-f]{40}$")

    def _run_hotfix_sync(
        self, ahead: dict[str, str]
    ) -> tuple[subprocess.CompletedProcess[str], list[str]]:
        job = self._workflow("deploy-production.yml")["jobs"]["hotfix-success"]
        script = job["steps"][0]["run"]
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            created = root / "created"
            (root / "releases").write_text(
                "".join(f"{name}\n" for name in ahead if name.startswith("release/")),
                encoding="utf-8",
            )
            answers = "\n".join(
                f'  *"/compare/{base}...main"*) '
                + ("exit 1" if count == "error" else f"echo {count}")
                + " ;;"
                for base, count in ahead.items()
            )
            fake = root / "gh"
            fake.write_text(
                "#!/bin/sh\n"
                'if [ "$1 $2" = "pr create" ]; then\n'
                f'  echo "$4" >> "{created}"; exit 0\n'
                "fi\n"
                'if [ "$1 $2" = "pr list" ]; then exit 0; fi\n'
                'case "$*" in\n'
                f"{answers}\n"
                f'  *"/branches?"*) cat "{root / "releases"}" ;;\n'
                "  *) exit 2 ;;\n"
                "esac\n",
                encoding="utf-8",
            )
            fake.chmod(0o700)
            result = subprocess.run(
                ["bash", "-c", MAPFILE_SHIM + script],
                check=False, capture_output=True, text=True,
                env={
                    **os.environ, "RUNNER_TEMP": directory,
                    "GITHUB_REPOSITORY": "example/repository",
                    "PATH": f"{directory}:{os.environ['PATH']}",
                },
            )
            bases = created.read_text(encoding="utf-8").split() if created.exists() else []
            return result, bases

    def _release_repository(self, root: Path) -> Path:
        origin = root / "origin.git"
        repo = root / "repo"
        commands = [
            ["git", "init", "--quiet", "--bare", str(origin)],
            ["git", "init", "--quiet", "-b", "develop", str(repo)],
        ]
        env = _isolated_git_env()
        for command in commands:
            subprocess.run(command, check=True, capture_output=True, env=env)
        git = lambda *args: subprocess.run(
            ["git", "-C", str(repo), "-c", "user.name=test",
             "-c", "user.email=test@example.com", *args],
            check=True, capture_output=True, env=env,
        )
        git("commit", "--quiet", "--allow-empty", "-m", "first")
        git("commit", "--quiet", "--allow-empty", "-m", "second")
        git("switch", "--quiet", "-c", "side", "HEAD~1")
        git("commit", "--quiet", "--allow-empty", "-m", "side")
        git("switch", "--quiet", "develop")
        git("remote", "add", "origin", str(origin))
        git("push", "--quiet", "origin", "develop", "side")
        git("fetch", "--quiet", "origin")
        return repo

    def _workflow(self, filename: str) -> dict[str, object]:
        path = WORKFLOWS / filename
        self.assertTrue(path.is_file(), filename)
        value = yaml.load(path.read_text(encoding="utf-8"), Loader=yaml.BaseLoader)
        self.assertIsInstance(value, dict)
        return value


if __name__ == "__main__":
    unittest.main()
