import unittest
from dataclasses import replace

from harness.lib.design_stages import LEGACY_CONTRACT_MAX_ISSUE_NUMBER
from harness.lib.project_issue import (
    PLANNING_ACTIONS,
    ProjectIssueSnapshot,
    next_planning_action,
)


class ProjectIssuePlanningTest(unittest.TestCase):
    def test_awaits_human_draft_when_none_matches(self) -> None:
        action = next_planning_action(ProjectIssueSnapshot(draft_matches=0))

        self.assertEqual("await_draft", action.code)

    def test_missing_draft_reason_covers_both_branches(self) -> None:
        action = next_planning_action(ProjectIssueSnapshot(draft_matches=0))

        self.assertIn("사람이 대화에서 생성을 요청했으면", action.reason)
        self.assertIn("요청이 없으면", action.reason)

    def test_selects_draft_when_multiple_match(self) -> None:
        action = next_planning_action(ProjectIssueSnapshot(draft_matches=2))

        self.assertEqual("select_draft", action.code)

    def test_promotes_exactly_one_draft(self) -> None:
        action = next_planning_action(ProjectIssueSnapshot(draft_matches=1))

        self.assertEqual("promote_draft", action.code)

    def test_fixes_nonconforming_draft_title_before_promotion(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(draft_matches=1, title_valid=False)
        )

        self.assertEqual("fix_title", action.code)

    def test_fixes_nonconforming_existing_issue_title(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(
                draft_matches=0,
                issue_number=21,
                title_valid=False,
            )
        )

        self.assertEqual("fix_title", action.code)

    def test_existing_issue_is_not_promoted_again(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(draft_matches=0, issue_number=21)
        )

        self.assertEqual("set_planning", action.code)

    def test_sets_project_in_progress_after_planning_label(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(
                draft_matches=0,
                issue_number=21,
                issue_status_label="status:planning",
            )
        )

        self.assertEqual("set_in_progress", action.code)

    def test_retries_in_progress_transition_until_observed(self) -> None:
        snapshot = ProjectIssueSnapshot(
            draft_matches=0,
            issue_number=21,
            issue_status_label="status:planning",
            project_status="Todo",
        )

        first = next_planning_action(snapshot)
        retried = next_planning_action(snapshot)

        self.assertEqual("set_in_progress", first.code)
        self.assertEqual(first, retried)

    def test_drafts_contract_after_status_transition(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(
                draft_matches=0,
                issue_number=21,
                issue_status_label="status:planning",
                project_status="In Progress",
            )
        )

        self.assertEqual("draft_contract", action.code)

    def test_writes_plan_after_contract(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(
                draft_matches=0,
                issue_number=21,
                issue_status_label="status:planning",
                project_status="In Progress",
                contract_drafted=True,
            )
        )

        self.assertEqual("write_plan", action.code)

    def test_publishes_contract_after_plan(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(
                draft_matches=0,
                issue_number=21,
                issue_status_label="status:planning",
                project_status="In Progress",
                contract_drafted=True,
                plan_exists=True,
            )
        )

        self.assertEqual("publish_planning_contract", action.code)

    def test_awaits_human_approval_after_contract_is_published(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(
                draft_matches=0,
                issue_number=21,
                issue_status_label="status:planning",
                project_status="In Progress",
                contract_drafted=True,
                plan_exists=True,
                contract_published=True,
            )
        )

        self.assertEqual("await_approval", action.code)

    def test_restores_planning_label_during_remote_issue_edit(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(
                draft_matches=0,
                issue_number=21,
                issue_status_label=None,
                project_status="In Progress",
                contract_drafted=True,
                plan_exists=True,
                contract_published=True,
            )
        )

        self.assertEqual("set_planning", action.code)

    def test_validates_remote_contract_after_human_approval(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(
                draft_matches=0,
                issue_number=21,
                issue_status_label="status:planning",
                project_status="In Progress",
                contract_drafted=True,
                plan_exists=True,
                approved=True,
                contract_published=True,
            )
        )

        self.assertEqual("validate_latest_contract", action.code)

    def test_reawaits_approval_when_remote_contract_changes(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(
                draft_matches=0,
                issue_number=34,
                issue_status_label="status:planning",
                project_status="In Progress",
                contract_drafted=True,
                plan_exists=True,
                contract_published=True,
                approved=True,
                approved_contract_digest="approved",
                latest_contract_digest="changed",
            )
        )

        self.assertEqual("await_approval", action.code)

    def test_completes_planning_after_contract_is_published(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(
                draft_matches=0,
                issue_number=1,
                issue_status_label="status:ready",
                project_status="In Progress",
                contract_drafted=True,
                plan_exists=True,
                approved=True,
                contract_published=True,
                contract_valid=True,
            )
        )

        self.assertEqual("complete", action.code)

    def test_sets_ready_after_contract_is_published(self) -> None:
        action = next_planning_action(
            ProjectIssueSnapshot(
                draft_matches=0,
                issue_number=1,
                issue_status_label="status:planning",
                project_status="In Progress",
                contract_drafted=True,
                plan_exists=True,
                approved=True,
                contract_published=True,
                contract_valid=True,
            )
        )

        self.assertEqual("set_ready", action.code)

    def test_preserves_human_block_during_planning(self) -> None:
        for contract_published in (False, True):
            for title_valid in (False, True):
                with self.subTest(
                    contract_published=contract_published,
                    title_valid=title_valid,
                ):
                    action = next_planning_action(
                        ProjectIssueSnapshot(
                            draft_matches=0,
                            issue_number=1,
                            title_valid=title_valid,
                            issue_status_label="status:blocked",
                            project_status="In Progress",
                            contract_drafted=True,
                            plan_exists=True,
                            approved=True,
                            contract_published=contract_published,
                        )
                    )

                    self.assertEqual("await_unblock", action.code)

    def test_never_exposes_sub_issue_action(self) -> None:
        self.assertNotIn("create_sub_issue", PLANNING_ACTIONS)
        self.assertNotIn("create_draft", PLANNING_ACTIONS)


NEW_ISSUE = LEGACY_CONTRACT_MAX_ISSUE_NUMBER + 1
PLANNING = ProjectIssueSnapshot(
    draft_matches=0,
    issue_number=NEW_ISSUE,
    issue_status_label="status:planning",
    project_status="In Progress",
)
DESIGN_APPROVED = replace(
    PLANNING,
    work_type="서버·데이터",
    design_published=True,
    design_approved=True,
    approved_design_digest="design-1",
    latest_design_digest="design-1",
    design_approval_recorded=True,
)


class WorkTypePlanningTest(unittest.TestCase):
    def test_selects_work_type_before_drafting_new_issue(self) -> None:
        self.assertEqual("select_work_type", next_planning_action(PLANNING).code)

    def test_selects_work_type_again_when_value_is_unknown(self) -> None:
        action = next_planning_action(replace(PLANNING, work_type="모바일"))

        self.assertEqual("select_work_type", action.code)

    def test_legacy_issue_without_work_type_keeps_the_old_order(self) -> None:
        action = next_planning_action(
            replace(PLANNING, issue_number=LEGACY_CONTRACT_MAX_ISSUE_NUMBER)
        )

        self.assertEqual("draft_contract", action.code)

    def test_two_confirmation_type_publishes_design_first(self) -> None:
        for work_type in ("서버·데이터", "제품 기능", "하네스·워크플로"):
            action = next_planning_action(replace(PLANNING, work_type=work_type))

            self.assertEqual("publish_design", action.code, work_type)

    def test_waits_for_design_approval_after_publishing(self) -> None:
        action = next_planning_action(
            replace(PLANNING, work_type="서버·데이터", design_published=True)
        )

        self.assertEqual("await_design_approval", action.code)

    def test_design_approval_needs_a_matching_digest(self) -> None:
        approved = replace(
            PLANNING,
            work_type="서버·데이터",
            design_published=True,
            design_approved=True,
        )

        self.assertEqual("await_design_approval", next_planning_action(approved).code)
        self.assertEqual(
            "await_design_approval",
            next_planning_action(
                replace(
                    approved,
                    approved_design_digest="design-1",
                    latest_design_digest="design-2",
                )
            ).code,
        )

    def test_records_design_approval_before_drafting_lld(self) -> None:
        action = next_planning_action(
            replace(DESIGN_APPROVED, design_approval_recorded=False)
        )

        self.assertEqual("record_design_approval", action.code)

    def test_drafts_contract_after_design_approval_is_recorded(self) -> None:
        self.assertEqual("draft_contract", next_planning_action(DESIGN_APPROVED).code)

    def test_returns_to_design_approval_when_design_changes_later(self) -> None:
        action = next_planning_action(
            replace(
                DESIGN_APPROVED,
                contract_drafted=True,
                plan_exists=True,
                contract_published=True,
                approved=True,
                contract_valid=True,
                latest_design_digest="design-2",
            )
        )

        self.assertEqual("await_design_approval", action.code)

    def test_two_confirmation_type_reaches_ready_after_both_approvals(self) -> None:
        contract = replace(
            DESIGN_APPROVED,
            contract_drafted=True,
            plan_exists=True,
            contract_published=True,
        )

        self.assertEqual("await_approval", next_planning_action(contract).code)
        approved = replace(contract, approved=True, contract_valid=True)
        self.assertEqual("set_ready", next_planning_action(approved).code)
        self.assertEqual(
            "complete",
            next_planning_action(
                replace(approved, issue_status_label="status:ready")
            ).code,
        )

    def test_one_confirmation_type_skips_design_approval(self) -> None:
        for work_type in ("버그 수정", "문서·조사"):
            snapshot = replace(PLANNING, work_type=work_type)

            self.assertEqual("draft_contract", next_planning_action(snapshot).code, work_type)
            published = replace(
                snapshot,
                contract_drafted=True,
                plan_exists=True,
                contract_published=True,
            )
            self.assertEqual("await_approval", next_planning_action(published).code, work_type)

    def test_design_actions_come_before_contract_actions(self) -> None:
        order = [
            "select_work_type",
            "publish_design",
            "await_design_approval",
            "record_design_approval",
            "draft_contract",
        ]

        self.assertEqual(
            order,
            [code for code in PLANNING_ACTIONS if code in order],
        )


if __name__ == "__main__":
    unittest.main()
