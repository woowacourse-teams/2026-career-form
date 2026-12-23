import { afterEach, expect, it } from "vitest";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import { writeLotteCertificate } from "./certificate-search";
import { mountLotteHistory } from "./history.test-fixtures";
import { isShown } from "./search-popup";

afterEach(resetHplacePage);

const row = () =>
  document.querySelector<HTMLFieldSetElement>('fieldset[name="licenseField"]')!;
const input = (name: string) =>
  row().querySelector<HTMLInputElement>(`input[name="${name}"]`)!;
const write = (name: string, issuer: string) =>
  writeLotteCertificate(
    {
      row: row(),
      name: input("licensename"),
      issuer: input("licenseorgnm"),
      details: [input("licensedate"), input("input_licenseno")],
    },
    name,
    issuer,
    () => true,
  );
const values = () =>
  ["licensename", "licenseorgnm", "licensedate", "input_licenseno"].map(
    (name) => input(name).value,
  );
const popupShown = () =>
  isShown(document.querySelector(".ui-popup-find-certificate"));

it("picks the profile issuer among the issuers of the certificate and closes the window", async () => {
  mountLotteHistory();

  expect(await write("합성산업기사", "다른공단")).toBe("written");
  expect(values()).toEqual(["합성산업기사", "다른공단", "", ""]);
  expect(popupShown()).toBe(false);
});

it("picks a name that only swaps the part in parentheses and an issuer listed with its old names", async () => {
  mountLotteHistory();

  expect(await write("SYND(합성개발자)", "옛합성원")).toBe("written");
  expect(values()).toEqual([
    "합성개발자(SYND)",
    "합성진흥원(옛합성원, 구합성원)",
    "",
    "",
  ]);
});

it("picks nothing when the profile issuer is not listed", async () => {
  mountLotteHistory();

  expect(await write("합성기사", "없는공단")).toBe("option-unmatched");
  expect(values()).toEqual(["", "", "", ""]);
  expect(popupShown()).toBe(false);
});

it("keeps the date and number the applicant typed before the site clears them", async () => {
  mountLotteHistory();
  input("licensedate").value = "20100101";
  input("input_licenseno").value = "기존-번호";

  expect(await write("합성기사", "합성공단")).toBe("written");
  expect(values()).toEqual(["합성기사", "합성공단", "20100101", "기존-번호"]);
});
