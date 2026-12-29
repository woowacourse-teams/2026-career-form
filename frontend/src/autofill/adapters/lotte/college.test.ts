import { afterEach, beforeEach, expect, it } from "vitest";
import type { ReviewPlanItem } from "../../review/review-plan";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import { lotteUnfilledCollege, syncLotteNoCollege } from "./college";
import { writeLotteHistory } from "./history-write";
import {
  lotteEducationProfile,
  lotteHistoryAnalysis,
  lotteUniversityProfile,
  mountLotteHistory,
} from "./history.test-fixtures";
import { analyzedField } from "./lotte.test-fixtures";
import { isShown } from "./search-popup";

const withCollege = lotteEducationProfile();
const withoutCollege = lotteUniversityProfile();

beforeEach(() => {
  mountLotteHistory();
});
afterEach(resetHplacePage);

const section = () =>
  document.querySelector<HTMLElement>('div.form-field[name="collage"]')!;
const inSection = <T extends HTMLElement>(selector: string) =>
  section().querySelector<T>(selector)!;
const box = () => inSection<HTMLInputElement>("#collageEnable");
const unfilled = [{ label: "전문대학", element: expect.any(HTMLElement) }];

it("turns 해당없음 off once for a profile with a 전문대학 entry", () => {
  expect(syncLotteNoCollege(document, withCollege, [])).toBe(true);
  expect(box().checked).toBe(false);
  expect(lotteUnfilledCollege(document, withCollege)).toEqual([]);

  expect(syncLotteNoCollege(document, withCollege, [])).toBe(false);
  expect(box().checked).toBe(false);
});

it("waits while 최종학력 is still to be chosen", () => {
  const drivers = [{ domName: "lotte.finalEducation.0.level" }];

  expect(syncLotteNoCollege(document, withCollege, drivers)).toBe(false);
  expect(box().checked).toBe(true);
});

it.each<[string, () => void]>([
  [
    "a typed 입학년월",
    () => {
      inSection<HTMLInputElement>('div[name="entyyyymm"] input').value =
        "201001";
    },
  ],
  [
    "a chosen 졸업여부",
    () => {
      inSection<HTMLSelectElement>(
        '[name="gradtypecd"] > select',
      ).selectedIndex = 2;
    },
  ],
  [
    "해외",
    () => {
      inSection<HTMLInputElement>("#col-region-2").checked = true;
    },
  ],
])(
  "keeps 해당없음 and lists 전문대학 when the applicant left %s",
  (_, leave) => {
    leave();

    expect(syncLotteNoCollege(document, withCollege, [])).toBe(false);
    expect(box().checked).toBe(true);
    expect(lotteUnfilledCollege(document, withCollege)).toEqual(unfilled);
  },
);

it("neither changes nor lists 전문대학 while the site hides the group", () => {
  section().style.display = "none";

  expect(syncLotteNoCollege(document, withCollege, [])).toBe(false);
  expect(box().checked).toBe(true);
  expect(lotteUnfilledCollege(document, withCollege)).toEqual([]);
});

it("lists 전문대학 when the page has no 해당없음 box to read", () => {
  box().remove();

  expect(syncLotteNoCollege(document, withCollege, [])).toBe(false);
  expect(lotteUnfilledCollege(document, withCollege)).toEqual(unfilled);
});

it("keeps 해당없음 on and lists nothing without a 전문대학 entry", () => {
  expect(syncLotteNoCollege(document, withoutCollege, [])).toBe(false);
  expect(box().checked).toBe(true);
  expect(lotteUnfilledCollege(document, withoutCollege)).toEqual([]);
});

it("reports a 전문대학 whose exact name the site does not list and leaves it empty", async () => {
  box().click();
  const { handle, analysis } = analyzedField(
    "lotte.college.0.school",
    lotteHistoryAnalysis,
  );
  const item = {
    candidateId: handle.candidateId,
    analysis,
    profileValue: "합성전문",
    selected: true,
    disabled: false,
  } as ReviewPlanItem;

  expect(await writeLotteHistory(handle, item, () => true)).toBe(
    "option-unmatched",
  );
  expect(
    inSection<HTMLInputElement>('[name="colDomastic"] [name="schnmfull"]')
      .value,
  ).toBe("");
  expect(isShown(document.querySelector(".ui-popup-findschool-typ02"))).toBe(
    false,
  );
});

it("turns 해당없음 on without a 전문대학 entry when nothing in the group is chosen", () => {
  box().click();
  inSection<HTMLInputElement>("#col-region-1").checked = false;

  expect(syncLotteNoCollege(document, withoutCollege, [])).toBe(false);
  expect(box().checked).toBe(true);
});
