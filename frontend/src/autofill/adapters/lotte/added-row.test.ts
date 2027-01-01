import { afterEach, expect, it, vi } from "vitest";
import { createEmptyProfile, type Profile } from "../../../profile/model";
import type { ReviewPlanItem } from "../../review/review-plan";
import { buildResultModel } from "../../workflow/result-model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import { getWorkflowAdapter } from "../workflow";
import { lotteHistoryControls } from "./history-controls";
import { writeLotteHistory } from "./history-write";
import {
  lotteHistoryAnalysis,
  lotteUniversityProfile,
  mountLotteHistory,
} from "./history.test-fixtures";
import { analyzedField } from "./lotte.test-fixtures";

afterEach(resetHplacePage);

/** 사이트의 추가 버튼을 한 번 누르고 새로 생긴 둘째 행을 돌려준다. */
function addRow(name: string): HTMLFieldSetElement {
  const rows = () =>
    document.querySelectorAll<HTMLFieldSetElement>(`fieldset[name="${name}"]`);
  rows()[0].querySelector<HTMLButtonElement>('button[name="addBtn"]')!.click();
  return rows()[1];
}

const schoolInput = (row: Element) =>
  row.querySelector<HTMLInputElement>(
    '[name="univDomastic"] [name="schnmfull"]',
  )!;
const majorInput = (row: Element) =>
  row.querySelector<HTMLInputElement>(
    '[name="univDomastic"] [name="majornmfull"]',
  )!;

function write(domName: string, profileValue: string) {
  const { handle, analysis } = analyzedField(domName, lotteHistoryAnalysis);
  const item = {
    candidateId: handle.candidateId,
    analysis,
    profileValue,
    selected: true,
    disabled: false,
  } as ReviewPlanItem;
  return writeLotteHistory(handle, item, () => true);
}

it.each([
  ["univ", ["school", "major", "secondMajor", "minor"]],
  ["languageField", ["language", "testName", "score", "acquisitionDate"]],
  ["licenseField", ["name", "issuer"]],
])(
  "recognizes every search field of a row the site adds to %s",
  (name, keys) => {
    mountLotteHistory();
    addRow(name);

    expect(
      lotteHistoryControls(document)
        .filter((control) => control.row === 1 && control.spec.opener)
        .map((control) => control.key),
    ).toEqual(keys);
  },
);

it("picks the school and major of an added row in the search window and types nothing into them", async () => {
  const page = mountLotteHistory();
  const row = addRow("univ");
  const typed: string[] = [];
  row.addEventListener("input", (event) =>
    typed.push((event.target as HTMLInputElement).name),
  );
  expect(schoolInput(row).readOnly).toBe(false);

  expect(await write("lotte.university.1.school", "다른대학교")).toBe(
    "written",
  );
  expect(await write("lotte.university.1.major", "다른학과")).toBe("written");

  expect(schoolInput(row).value).toBe("다른대학교");
  expect(majorInput(row).value).toBe("다른학과");
  expect(page.schoolSearches()).toMatchObject([
    { query: "다른대학교", closedBy: "추가하기" },
    { query: "다른대학교", closedBy: "추가하기" },
  ]);
  expect(typed).toEqual([]);
});

it("keeps the school the applicant typed into an added row", async () => {
  const page = mountLotteHistory();
  const row = addRow("univ");
  schoolInput(row).value = "직접적은대학교";

  expect(await write("lotte.university.1.school", "다른대학교")).toBe("failed");

  expect(schoolInput(row).value).toBe("직접적은대학교");
  expect(page.schoolQueries()).toEqual([]);
});

it("selects the scale of an added row whose button the site left without a handler", async () => {
  mountLotteHistory();
  const group = addRow("univ").querySelector(
    'div[name="univCommon2"] .select-custom-group',
  )!;
  // 복사본에는 사이트가 붙인 동작이 없다.
  for (const part of group.querySelectorAll(
    '[role="combobox"], [role="listbox"]',
  ))
    part.replaceWith(part.cloneNode(true));
  const native = group.querySelector("select")!;
  const changed = vi.fn();
  native.addEventListener("change", changed);

  expect(await write("lotte.university.1.gpaScale", "4.5 만점")).toBe(
    "written",
  );

  expect(native.selectedOptions[0].textContent).toBe("4.5 만점");
  expect(group.querySelector('[role="combobox"]')!.textContent).toBe(
    "4.5 만점",
  );
  expect(changed).toHaveBeenCalledOnce();
});

/** 결과 화면의 확인 필요에 나오는 항목 이름. */
const pendingLabels = (profile: Profile) =>
  buildResultModel({
    reviewItems: [],
    results: [],
    emptyRequired: getWorkflowAdapter(document).emptyRequiredFields?.(
      document,
      profile,
    ),
  }).pending.map(({ item }) => item?.fieldLabel);

it("lists the search fields it cannot recognize as pending until the applicant fills them", () => {
  mountLotteHistory();
  const row = addRow("univ");
  expect(pendingLabels(lotteUniversityProfile())).toEqual([]);

  row.querySelector('[name="univDomastic"] button.bttn')!.remove();

  expect(pendingLabels(lotteUniversityProfile())).toEqual([
    "대학교 / 학교명 (2)",
    "대학교 / 주전공명 (2)",
  ]);
  // 프로필에 넣을 값이 없는 칸은 알리지 않는다.
  expect(pendingLabels(createEmptyProfile())).toEqual([]);

  schoolInput(row).value = "다른대학교";
  expect(pendingLabels(lotteUniversityProfile())).toEqual([
    "대학교 / 주전공명 (2)",
  ]);
});
