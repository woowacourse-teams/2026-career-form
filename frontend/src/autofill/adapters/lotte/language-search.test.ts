import { afterEach, expect, it, vi } from "vitest";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import { mountLotteHistory } from "./history.test-fixtures";
import { writeLotteLanguage } from "./language-search";
import { isShown, resultWaitMs } from "./search-popup";

afterEach(() => {
  vi.useRealTimers();
  resetHplacePage();
});

const rows = () => [
  ...document.querySelectorAll<HTMLFieldSetElement>(
    'fieldset[name="languageField"]',
  ),
];
const input = (row: Element, name: string) =>
  row.querySelector<HTMLInputElement>(`input[name="${name}"]`)!;
const values = (row: Element) =>
  ["langType", "testNm", "scoreVal", "examDate"].map(
    (name) => input(row, name).value,
  );
const empty = ["", "", "", ""];
const popupShown = () =>
  isShown(document.querySelector("#langTypeSel")!.closest(".popup-container"));
const write = (row: HTMLFieldSetElement, testName: string, grade: string) =>
  writeLotteLanguage(
    {
      row,
      language: input(row, "langType"),
      test: input(row, "testNm"),
      score: input(row, "scoreVal"),
      date: input(row, "examDate"),
    },
    "영어",
    testName,
    grade,
    "20240102",
    () => true,
  );

it("waits for the grade list that arrives after the grade field is shown", async () => {
  mountLotteHistory();
  const [row] = rows();

  expect(await write(row, "IELTS", "Overall 7.0")).toBe("written");
  expect(values(row)).toEqual(["영어", "IELTS", "Overall 7.0", "20240102"]);
});

it("closes the window when the grade list never arrives instead of using the previous exam's list", async () => {
  mountLotteHistory();
  const [first] = rows();
  expect(await write(first, "합성말하기", "Lv2")).toBe("written");
  first.querySelector<HTMLButtonElement>('button[name="addBtn"]')!.click();
  const second = rows()[1];

  vi.useFakeTimers();
  const result = write(second, "합성무응답시험", "Lv2");
  await vi.advanceTimersByTimeAsync(resultWaitMs + 1_000);

  expect(await result).toBe("failed");
  expect(values(second)).toEqual(empty);
  expect(popupShown()).toBe(false);
});

it.each([
  ["IH", "IH(Intermediate High)"],
  ["Intermediate High", "IH(Intermediate High)"],
  ["AL", "AL(Advanced Low)"],
  ["IM1", "IM1(Intermediate Mid 1)"],
  ["IM2", "IM2(Intermediate Mid 2)"],
  ["IM3", "IM3(Intermediate Mid 3)"],
])("picks the one OPIc grade that means %s", async (grade, label) => {
  mountLotteHistory();
  const [row] = rows();

  expect(await write(row, "OPIc", grade)).toBe("written");
  expect(values(row)).toEqual(["영어", "OPIc", label, "20240102"]);
});

it.each([
  ["OPIc", "IM", "option-unmatched"],
  ["OPIc", "NH", "option-unmatched"],
  ["합성중복등급", "IH", "failed"],
])("picks no %s grade for %s", async (testName, grade, result) => {
  mountLotteHistory();
  const [row] = rows();

  expect(await write(row, testName, grade)).toBe(result);
  expect(values(row)).toEqual(empty);
  expect(popupShown()).toBe(false);
});

it("prefers the option with exactly the profile text over one that only means the same", async () => {
  mountLotteHistory();
  const [row] = rows();

  expect(await write(row, "합성중복등급", "Intermediate High")).toBe("written");
  expect(values(row)[2]).toBe("Intermediate High");
});
