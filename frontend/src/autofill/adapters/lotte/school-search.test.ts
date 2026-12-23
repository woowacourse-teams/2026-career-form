import { afterEach, expect, it } from "vitest";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import { mountLotteHistory } from "./history.test-fixtures";
import { writeLotteSchool } from "./school-search";
import { isShown, resultWaitMs } from "./search-popup";

afterEach(resetHplacePage);

const search = {
  popup: "ui-popup-findschool-typ05",
  region: "univ-region",
  area: "univDomastic",
};
const row = () =>
  document.querySelector<HTMLFieldSetElement>('fieldset[name="univ"]')!;
const input = (name: string) =>
  row().querySelector<HTMLInputElement>(
    `[name="${search.area}"] input[name="${name}"]`,
  )!;
const write = (school: string, major?: string) =>
  writeLotteSchool(
    {
      row: row(),
      school: input("schnmfull"),
      major: input("majornmfull"),
    },
    search,
    school,
    major,
    () => true,
  );
const values = () => [input("schnmfull").value, input("majornmfull").value];
const popupShown = () => isShown(document.querySelector(`.${search.popup}`));

it("picks the exact school and major and closes the window", async () => {
  mountLotteHistory();

  expect(await write("합성대학교", "합성공학과")).toBe("written");
  expect(values()).toEqual(["합성대학교", "합성공학과"]);
  expect(popupShown()).toBe(false);
});

it("picks no school when the listed names only contain the profile name", async () => {
  mountLotteHistory();

  expect(await write("합성")).toBe("option-unmatched");
  expect(values()).toEqual(["", ""]);
  expect(popupShown()).toBe(false);
});

it("cancels a search the site answers with no result without waiting out the result time", async () => {
  const page = mountLotteHistory();

  expect(await write("없는대학교", "합성학과")).toBe("option-unmatched");
  const searches = page.schoolSearches();
  expect(searches).toEqual([
    { query: "없는대학교", closedBy: "취소", ms: expect.any(Number) },
  ]);
  expect(searches[0].ms).toBeLessThan(resultWaitMs);
  expect(values()).toEqual(["", ""]);
});
