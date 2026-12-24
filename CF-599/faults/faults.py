"""CF-599 고장 목록. 번호: (이름, [(frontend 아래 파일, 바꿀 글, 바꾼 글)]). 바꿀 글은 파일에 정확히 한 번 나온다."""

A = "src/autofill/adapters/careerlink"
PERSONAL = f"{A}/personal.ts"
CONTROLS = f"{A}/controls.ts"
SEARCH = f"{A}/search-list.ts"
SECTIONS = f"{A}/sections.ts"
ENTRIES = f"{A}/entries.ts"
DIALOG = f"{A}/entry-dialog.ts"
ADAPTER = "src/autofill/adapters/workflow.ts"
WORKFLOW = "src/autofill/workflow/AutofillWorkflow.tsx"
ROWS = "src/autofill/workflow/use-entry-rows.ts"
STATE = "src/autofill/workflow/result-field-state.ts"
STANDARD = "src/profile/standard-values.ts"
ANALYSIS = "src/autofill/workflow/workflow-analysis.ts"
REGISTRY = "src/autofill/dom/candidate-registry.ts"

FAULTS = {
    "00": ("고장 없음", []),
    "01": (
        "학교 이름이 일부만 같아도 고르기",
        [
            (
                SECTIONS,
                "matches: (option) => sameName(names)(parts(option).name),",
                "matches: (option) =>\n          names.some((name) => parts(option).name.includes(name)),",
            ),
            (SEARCH, "    if (left.length === 1)\n", "    if (left.length >= 1)\n"),
        ],
    ),
    "02": (
        "같은 이름의 학교가 둘이어도 첫째 고르기",
        [(SEARCH, "    if (left.length === 1)\n", "    if (left.length >= 1)\n")],
    ),
    "03": (
        "날짜의 월과 일 바꿔 쓰기",
        [
            (
                CONTROLS,
                'return formatted.status === "resolved" ? formatted.value : undefined;',
                'return formatted.status === "resolved"\n    ? formatted.value.replace(/^(\\d+)(\\D)(\\d+)\\D(\\d+)$/, "$1$2$4$2$3")\n    : undefined;',
            )
        ],
    ),
    "04": (
        "항목 하나가 막히면 뒤 구역을 넣지 않기",
        [
            (
                ENTRIES,
                "    yield* fillSection(run, page, entries);\n",
                "    yield* fillSection(run, page, entries);\n    if (run.deferred.length) break;\n",
            )
        ],
    ),
    "05": (
        "기본정보 한 칸이 실패하면 나머지를 멈추기",
        [(ADAPTER, "continueAfterDriverFailure: () => true,", "continueAfterDriverFailure: () => false,")],
    ),
    "06": (
        "지원자가 이미 적거나 고른 값 덮어쓰기",
        [
            (PERSONAL, '  if (shownValue(control) !== "") return false;\n', ""),
            (
                ADAPTER,
                "  continueAfterDriverFailure: () => true,\n  searchAddress",
                "  continueAfterDriverFailure: () => true,\n  prefersProfileValue: () => true,\n  searchAddress",
            ),
        ],
    ),
    "07": (
        "이미 있는 줄을 세지 않고 추가하기",
        [
            (
                ENTRIES,
                "  if (rows !== memory.rows) return undefined;\n",
                "  if (rows !== memory.rows) return { ...memory, rows };\n",
            )
        ],
    ),
    "08": (
        "전문대학을 대학교 줄에도 넣기",
        [(SECTIONS, 'entries: ofKind("UNIVERSITY") }', 'entries: ofKind("UNIVERSITY", "JUNIOR_COLLEGE") }')],
    ),
    "09": (
        "경력의 근무부서에 직책 쓰기",
        [(SECTIONS, 'text("CARR_DEPT", valueOf(entry, "department"))', 'text("CARR_DEPT", valueOf(entry, "position"))')],
    ),
    "10": (
        "막힌 입력 창을 닫지 않기",
        [(ENTRIES, "      if (await closeWithoutSaving(document, section))\n", "      if (!section)\n")],
    ),
    "11": (
        "빈 필수 칸이 있어도 저장하기",
        [(DIALOG, "  if (missing.length || !saves)\n", "  if (!saves)\n")],
    ),
    "12": (
        "맞는 선택지가 없으면 첫 선택지 고르기",
        [
            (
                CONTROLS,
                "  const matches = (await openSelect(trigger, current)).filter((option) =>\n    accepts(option.textContent!.trim()),\n  );\n",
                "  const options = await openSelect(trigger, current);\n  const accepted = options.filter((option) =>\n    accepts(option.textContent!.trim()),\n  );\n  const matches = accepted.length ? accepted : options.slice(0, 1);\n",
            )
        ],
    ),
    "13": (
        "미룬 항목을 확인 필요에 알리지 않기",
        [
            (
                ENTRIES,
                "...[...(open ? [open] : []), ...deferred].map(deferredIssue),",
                "...(open ? [open] : []).map(deferredIssue),",
            )
        ],
    ),
    "14": (
        "저장한 병역 상태 '만기전역'을 군필로 보지 않기",
        [
            (
                STANDARD,
                '{ value: "military-status:served", label: "군필", aliases: ["만기전역"] }',
                '{ value: "military-status:served", label: "군필" }',
            )
        ],
    ),
    "15": (
        "병과 이름에서 '병'을 떼지 않기",
        [(PERSONAL, ': [...new Set([value, value.replace(/병$/, "")])];', ": [value];")],
    ),
    "16": (
        "화면이 숨긴 병역 칸에도 쓰기",
        [
            (PERSONAL, "  const found = spec.find(document).filter(isDisplayed);\n", "  const found = spec.find(document);\n"),
        ],
    ),
    "17": (
        "범위로 적은 연봉의 숫자를 이어 붙여 쓰기",
        [(PERSONAL, 'const digits = value.replace(separators, "");', 'const digits = value.replace(/\\D/g, "");')],
    ),
    "18": (
        "외국 번호에도 긴급 연락처 국가번호 +82 쓰기",
        [
            (
                PERSONAL,
                "  domesticEmergency.set(document, /^(?:0(?!0)|\\+82)/.test(number));\n",
                "  domesticEmergency.set(document, number.length >= 0);\n",
            )
        ],
    ),
    "19": (
        "비대상인데 장애·보훈 묶음 열기",
        [
            (
                PERSONAL,
                "    return (shown === eligible) === (profileValue === eligible);\n",
                "    return shown === eligible && profileValue !== undefined;\n",
            )
        ],
    ),
    "20": (
        "대상자의 장애·보훈 묶음을 열지 않기",
        [(PERSONAL, "    pointIcon(control.card)!.parentElement!.click();\n", "")],
    ),
    "21": (
        "화면이 대문자로 바꾼 영문 이름을 실패로 보기",
        [
            (
                PERSONAL,
                "    return shown.trim().toLowerCase() === profileValue.trim().toLowerCase();\n",
                "    return shown.trim() === profileValue.trim();\n",
            )
        ],
    ),
    "22": (
        "확장이 시도하지 않은 빈 필수 칸을 알리지 않기",
        [
            (
                PERSONAL,
                "    .filter((block) => !block.querySelector('[id^=\"center-\"]'))\n",
                "    .filter((block) => !block.querySelector('[id^=\"center-\"]'))\n    .filter((block) =>\n      owned.some((control) =>\n        elementsOf(control).some((own) => block.contains(own)),\n      ),\n    )\n",
            )
        ],
    ),
    "23": (
        "지원자가 채운 필수 칸을 확인 필요에서 빼지 않기",
        [(WORKFLOW, "        rereadPage();\n", "")],
    ),
    "24": (
        "띄어쓰기만 다른 버튼을 고르지 않기",
        [
            (
                CONTROLS,
                "      normalizedCatalogLabel(button.textContent!) ===\n      normalizedCatalogLabel(label),\n",
                "      button.textContent!.trim() === label.trim(),\n",
            )
        ],
    ),
    "25": (
        "같은 이름의 버튼이 둘이면 첫째 누르기",
        [(CONTROLS, "return matches.length === 1 ? matches[0] : undefined;", "return matches[0];")],
    ),
    "26": (
        "맞는 버튼이 없으면 첫 버튼 누르기",
        [(CONTROLS, "return matches.length === 1 ? matches[0] : undefined;", "return matches[0] ?? buttons[0];")],
    ),
    "27": (
        "줄 수를 승인받지 않고 입력 창 열기",
        [
            (
                ROWS,
                "  const shownStage: Stage =\n",
                "  useEffect(() => {\n    if (asking) void fill();\n  }, [asking]);\n\n  const shownStage: Stage =\n",
            )
        ],
    ),
    "28": (
        "사용자가 저장한 뒤 다음 막힌 항목을 열지 않기",
        [
            (
                ROWS,
                '      setPhase({ status: "finished", report });\n',
                '      setPhase({ status: "finished", report });\n      if (report.waiting) return;\n',
            )
        ],
    ),
    "29": (
        "패널을 닫아도 계속 입력 창 열기",
        [(ROWS, "  useEffect(() => () => controller.current?.abort(), []);\n", "")],
    ),
    "30": (
        "열린 입력 창 뒤의 기본정보를 숨은 칸으로 보기",
        [(STATE, "    !behindCareerlinkDialog(handle) &&\n", "")],
    ),
    "31": (
        "결과 화면이 사라진 뒤에도 페이지를 계속 읽기",
        [
            (
                WORKFLOW,
                "      observer.disconnect();\n      clearTimeout(timer);\n      events.forEach((name) =>\n        pageDocument.removeEventListener(name, check, true),\n      );\n",
                "      clearTimeout(timer);\n",
            )
        ],
    ),
    "32": (
        "'줄 추가하지 않기'를 눌러도 줄 추가하기",
        [
            (
                ROWS,
                '    decline: () =>\n      setPhase({\n        status: "finished",\n        report: { saved: [], issues: plan?.issues ?? [] },\n      }),\n',
                "    decline: () => void fill(),\n",
            )
        ],
    ),
    "33": (
        "저장된 외국어 활용 줄의 별 그림을 입력 칸으로 보기",
        [(DIALOG, "    .filter((stars) => stars.length > 0)\n", "")],
    ),
    "34": (
        "필수 자격에 넣은 자격을 추가 자격에 또 넣기",
        [
            (
                ENTRIES,
                "  if (section.code !== additionalCertificates || !required) return entries;\n",
                "  if (section.code || !required) return entries;\n",
            )
        ],
    ),
    "35": (
        "어학 등급의 다른 표기(IH)를 못 알아보기",
        [
            (
                SECTIONS,
                '  return unique([grade, standard?.label ?? "", ...(standard?.aliases ?? [])]);\n',
                "  return unique([standard ? grade : grade]);\n",
            )
        ],
    ),
    "36": (
        "긴급 연락처의 하이픈을 빼지 않기",
        [(PERSONAL, "    separators: /[\\s-]/g,\n", "")],
    ),
    "37": (
        "화면이 숨긴 병역 칸에도 쓰기 (공통 숨김 검사까지 통과)",
        [
            (PERSONAL, "  const found = spec.find(document).filter(isDisplayed);\n", "  const found = spec.find(document);\n"),
            (
                REGISTRY,
                "function liveBlockReason(element: Element): CandidateBlockReason | undefined {\n",
                "function liveBlockReason(element: Element): CandidateBlockReason | undefined {\n  if (element.closest(\"#center-MSRV\")) return undefined;\n",
            ),
        ],
    ),
    "38": (
        "기본정보 한 칸이 실패하면 그 뒤로 아무 칸도 쓰지 않기",
        [
            (
                ADAPTER,
                "const careerlinkWorkflowAdapter: WorkflowAdapter = {\n",
                "const stopped = new WeakSet<Document>();\nconst careerlinkWorkflowAdapter: WorkflowAdapter = {\n",
            ),
            (
                ADAPTER,
                "  ) => writeCareerlinkPersonal(handle, item, signal, beforeMutation),\n",
                "  ) =>\n    stopped.has(_document)\n      ? Promise.resolve(false)\n      : writeCareerlinkPersonal(handle, item, signal, beforeMutation).then(\n          (written) => {\n            if (!written) stopped.add(_document);\n            return written;\n          },\n        ),\n",
            ),
        ],
    ),
    "39": (
        "기본정보 한 칸이 실패하면 새로 나타난 칸을 다시 읽지 않기",
        [
            (
                ANALYSIS,
                "        if (await deferFailedGroups(successful, true)) return;\n",
                "        if (companyId === \"careerlink\") {\n          setResults(stateSelectionResults);\n          setStage(\"result\");\n          return;\n        }\n        if (await deferFailedGroups(successful, true)) return;\n",
            )
        ],
    ),
}
