#!/usr/bin/env python3
"""CF-600 고장 시험. 고장 하나를 넣고 에이치닷 단위 테스트와 1단계 저장본 검사를 돌린 뒤 되돌린다.
사용: faults.py <번호...> (없으면 전부). 이미 기록이 있는 번호는 건너뛴다."""
import json, os, re, subprocess, sys, time
W = "<작업 폴더>"; RUN = f"{W}/run-1224"; MUT = f"{W}/CF-600-mut"
OUT = f"{RUN}/evidence/CF-600/faults"
H = "src/autofill/adapters/hplace/"
C, WR, A = H + "v1-basic-controls.ts", H + "v1-basic-write.ts", H + "v1-address.ts"
V = "src/autofill/profile/value-binding.ts"
FAULTS = {
 "00": ("고장 없음", []),
 "01": ("입대일과 제대일을 바꿔 쓰기", [(C, 'placeholder: "입대일",', 'placeholder: "@@",'), (C, 'placeholder: "제대일",', 'placeholder: "입대일",'), (C, 'placeholder: "@@",', 'placeholder: "제대일",')]),
 "02": ("펼침 목록에서 첫 선택지 고르기", [(WR, ').filter((b) => b.textContent?.trim() === target);', ').slice(0, 1);'), (WR, '    (code !== undefined && matches[0].value !== code)', '    false')]),
 "03": ("영문이름을 이름, 성 순서로 쓰기", [(V, '? `${englishFamily} ${englishGiven}`', '? `${englishGiven}  ${englishFamily}`'.replace("  ", " "))]),
 "04": ("성별을 감싼 글자 대신 라디오로 직접 누르기", [(WR, '    label.click();', '    radio.click();')]),
 "05": ("성별, 국적, 비상연락처를 쓰지 않기", [(WR, 'const conditionalKeys: readonly V1Key[] = [\n  "gender",\n  "nationality",\n  "emergencyPhone",\n', 'const conditionalKeys: readonly V1Key[] = [\n')]),
 "06": ("처음 상태인 비대상을 바꾸지 않기", [(WR, 'function defaultToggle(control: V1Control): boolean {\n', 'function defaultToggle(control: V1Control): boolean {\n  if (control) return false;\n')]),
 "07": ("상태를 고른 뒤 딸린 칸이 열리기를 기다리지 않기", [(WR, '    if (!unlocking) return true;', '    if (unlocking || !unlocking) return true;')]),
 "08": ("병과 칸의 이름이 틀림 (두 회사에 없는 칸)", [(C, 'name: "militaryGroupAnswers.militaryItemAnswer.militaryRole"', 'name: "militaryGroupAnswers.militaryItemAnswer.role"')]),
 "09": ("군별 목록의 자리가 틀림 (두 회사에 없는 칸)", [(C, '    index: 2,\n    placeholder: "군별을 선택해주세요."', '    index: 3,\n    placeholder: "군별을 선택해주세요."')]),
 "10": ("장애등록번호 칸의 이름이 틀림", [(C, 'handicapAnswer.handicapRegistrationNumber', 'handicapAnswer.registrationNumber')]),
 "11": ("보훈번호 칸의 이름이 틀림", [(C, 'patriotAnswer.patriotNumber', 'patriotAnswer.number')]),
 "12": ("장애 정도와 장애 유형 목록의 자리를 바꾸기", [(C, '    index: 0,\n    placeholder: "장애 정도"', '    index: 9,\n    placeholder: "장애 정도"'), (C, '    index: 1,\n    placeholder: "장애 유형"', '    index: 0,\n    placeholder: "장애 유형"'), (C, '    index: 9,\n    placeholder: "장애 정도"', '    index: 1,\n    placeholder: "장애 정도"')]),
 "13": ("같은 도로명 둘 가운데 첫째 고르기", [(A, '  if (matches.length !== 1)', '  if (matches.length < 1)')]),
 "14": ("도로명이 다른 결과 쓰기", [(A, 'shown.filter((li) => sameV1Road(roadOf(li)!, roadValue))', 'shown.slice(0, shown.length === 1 ? 1 : 0)'), (A, '    sameV1Road(page[1].value, roadValue)\n', '    page[1].value !== ""\n')]),
 "15": ("검색에 실패한 뒤 주소 창을 닫지 않기", [(A, '    if (button && document.URL === url) button.click();', '    if (!button) return fail(V1_ADDRESS_OPEN_REASON, "cleanup-failed", step);\n    if (document.URL === url) return fail(reason, "staging-mismatch", step);')]),
 "16": ("쓰지 못한 주소를 썼다고 알리기", [(A, 'results.set(m.item.candidateId, { result: "failed", reason });', 'results.set(m.item.candidateId, { result: reason ? "written" : "failed" });')]),
 "17": ("상세주소를 빼고 쓰기", [(A, '  const detailValue = detail?.item.profileValue ?? "";', '  const detailValue = "";')]),
 "18": ("상세주소가 없으면 주소를 쓰지 않기", [(A, '    !zip?.approved ||\n', '    !detail?.item.profileValue?.trim() ||\n    !zip?.approved ||\n')]),
 "19": ("주소 창에서 확인 대신 취소 누르기", [(A, '  confirm.click();\n', '  dialogButton(box, "취소")!.click();\n')]),
 # 첫 회차를 본 뒤 더한 고장: 지울 후보만 확인하는 것이 남는지 본다.
 "20": ("취미 칸에도 영문이름 쓰기", [(WR, '    input.blur();\n', '    input.blur();\n    if (key === "birthday") {\n      const hobby = document.querySelector<HTMLInputElement>(\'[name="etcGroupResumeItemAnswers.hobby"]\')!;\n      setValue(hobby, target);\n      hobby.dispatchEvent(new Event("input", { bubbles: true }));\n    }\n')]),
 "21": ("보훈비율에서도 첫 선택지 고르기", [(WR, '  matches[0].click();\n', '  matches[0].click();\n  if (diagnosticName === "hplace.v1.veteranRelation") {\n    const rate = Array.from(document.querySelectorAll<HTMLButtonElement>("#root button")).find((b) => b.textContent?.trim() === "보훈비율을 선택해주세요.")!;\n    rate.click();\n    await waitFor(() => !!dropdownBody(rate), () => true);\n    dropdownBody(rate)?.querySelector<HTMLButtonElement>("ul > li > button")?.click();\n  }\n')]),
 "22": ("장애 여부를 먼저 쓰는 칸에서 빼기", [(C, 'export const v1Drivers: readonly V1Driver[] = [\n  "militaryStatus",\n  "disabilityStatus",\n', 'export const v1Drivers: readonly V1Driver[] = [\n  "militaryStatus",\n')]),
 "23": ("주소를 넣은 뒤의 줄 모양을 인정하지 않기", [(C, '    (empty || confirmed) &&', '    (empty || (confirmed && false)) &&')]),
 "24": ("쓰지 못한 주소를 썼다고 알리기 (결과 화면의 재확인까지 통과)", [(A, 'results.set(m.item.candidateId, { result: "failed", reason });', 'results.set(m.item.candidateId, { result: reason ? "written" : "failed" });'), ("src/autofill/workflow/result-value-match.ts", '  if (!left || !right) return false;', '  if (!left && right && handle?.candidate.domName?.match(/^hplace\\.v1\\.(postalCode|addressLine[12])$/)) return true;\n  if (!left || !right) return false;')]),
 "25": ("칸을 쓰지 않고도 썼다고 읽기", [(WR, 'export function v1Shows(key: V1Key, shown: string, target: string): boolean {\n  return (\n', 'export function v1Shows(key: V1Key, shown: string, target: string): boolean {\n  return (\n    key !== "addressLine1" ||\n')]),
}
def sh(cmd, log=None):
    p = subprocess.run(["bash", "-c", cmd], stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    text = re.sub(r"\x1b\[[0-9;]*m", "", p.stdout.decode("utf-8", "replace"))
    if log: open(log, "w").write(text + f"\nEXIT={p.returncode}\n")
    return p.returncode, text
def restore():
    sh(f"git -C {MUT} checkout -q -- frontend")
def apply(edits):
    for path, old, new in edits:
        f = f"{MUT}/frontend/{path}"; t = open(f, encoding="utf-8").read()
        n = t.count(old)
        if n != 1: raise SystemExit(f"{path}: {n}곳 일치: {old[:70]!r}")
        open(f, "w", encoding="utf-8").write(t.replace(old, new))
if __name__ == "__main__":
    ids = sys.argv[1:] or list(FAULTS)
    if "--check" in ids:
        for k, (name, edits) in FAULTS.items():
            restore(); apply(edits); print(k, name, sh(f"git -C {MUT} diff --shortstat")[1].strip()); 
        restore(); sys.exit()
    for k in ids:
        name, edits = FAULTS[k]; d = f"{OUT}/{k}"; os.makedirs(d, exist_ok=True)
        if os.path.exists(f"{d}/done"): continue
        restore(); apply(edits); t0 = time.time()
        open(f"{d}/patch.diff", "w").write(f"# {k} {name}\n" + sh(f"git -C {MUT} diff")[1])
        sh(f"cd {MUT}/frontend && {RUN}/bin/light.sh npx vitest run --project unit --maxWorkers=2 --reporter=default --reporter=json --outputFile.json={d}/unit.json {H}", f"{d}/unit.log")
        code, _ = sh(f"{RUN}/bin/replay.sh {MUT} {RUN}/shots/600/faults/{k} --suite hplace-v1-basic --suite hplace-v1-glovis-basic", f"{d}/replay.log")
        restore(); open(f"{d}/done", "w").write("ok\n")
        print(k, name, "replay", code, f"{time.time()-t0:.0f}s", flush=True)
