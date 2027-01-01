import { screen } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  mountSamsungCertificate,
  samsungCertificateProfile,
} from "./samsung.test-fixtures";
import { rows, runSamsung } from "./samsung.test-run";

afterEach(resetHplacePage);

const exams = () => rows("#bl_flpts");
const certificates = () => rows("#etcForm");

it("chooses a grade or writes a score, and fills the certificates", async () => {
  const page = mountSamsungCertificate();
  await runSamsung(samsungCertificateProfile());

  expect(exams()).toEqual([
    ["OPIc", "Intermediate High", "", "", "2025-05-11", "국내", "E-1"],
    ["TOEIC", "해당없음", "850", "", "2025-05-11", "국내", "E-2"],
  ]);
  expect(certificates()).toEqual([
    ["합성관리사", "2급", "2020-08-28", "C-1", "합성협회"],
    ["합성개발자(SYND)", "", "2020-08-28", "C-2", "합성협회"],
  ]);
  expect(screen.getByLabelText("확인 필요 2개")).toBeVisible();
  expect(screen.getByText("어학 만점 (2)")).toBeVisible();
  expect(screen.getByText("자격증 등급 (2)")).toBeVisible();
  expect(page.forbiddenClicks()).toBe(0);
});

it("leaves an exam it cannot tell apart and an issuer that is too long", async () => {
  mountSamsungCertificate();
  const profile = samsungCertificateProfile();
  profile.languages = [profile.languages[1]];
  profile.languages[0].values.testName = "TOEFL";
  profile.certifications = [profile.certifications[0]];
  profile.certifications[0].values.issuer = "여섯글자기관";
  await runSamsung(profile);

  expect(exams()).toEqual([["", "", "", "", "2025-05-11", "국내", "E-2"]]);
  expect(certificates()[0][4]).toBe("");
  expect(screen.getByText("자격증 발급기관 (1)")).toBeVisible();
});

it("adds rows only to the table the applicant left empty", async () => {
  mountSamsungCertificate();
  document.getElementById("addFlptsBtn")!.click();
  await runSamsung(samsungCertificateProfile());

  expect(exams()).toEqual([["", "", "", "", "", "국내", ""]]);
  expect(certificates()).toHaveLength(2);
  expect(screen.getByText(/이미 줄이 있어 추가하지 않았어요/)).toBeVisible();
});
