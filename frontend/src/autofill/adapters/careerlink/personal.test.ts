import { afterEach, describe, expect, it } from "vitest";
import { resolveDocumentCompany } from "../company";
import {
  collectFieldsSnapshot,
  collectPreparationSnapshot,
} from "../../dom/collect";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import { mountPersonal } from "./careerlink.test-fixtures";

afterEach(resetHplacePage);

const collectedNames = () =>
  collectFieldsSnapshot(document)
    .request.sections.flatMap((section) => section.fields)
    .map((field) => field.domName?.replace("careerlink.personal.", ""));

describe("커리어링크 지원서 판별", () => {
  it("recognizes the application form by host, path and its section cards", () => {
    mountPersonal();
    expect(resolveDocumentCompany(document)).toBe("careerlink");
  });

  it.each([
    "https://careerlink.kr/jobs/apply",
    "https://samplecareerlink.kr/jobs/apply",
    "https://sample.careerlink.kr.example.com/jobs/apply",
    "https://sample.careerlink.kr/jobs/list",
  ])("leaves %s to the other routes", (url) => {
    mountPersonal(undefined, url);
    expect(resolveDocumentCompany(document)).toBe("generic");
  });

  it.each(["center-PSN_INFO", "center-LANG_USE_INFO"])(
    "is not the adapter without #%s",
    (id) => {
      mountPersonal();
      document.getElementById(id)!.remove();
      expect(resolveDocumentCompany(document)).toBe("generic");
    },
  );
});

describe("커리어링크 기본정보 수집", () => {
  it("collects only the unlocked fields the policy knows, in one section", () => {
    mountPersonal();

    expect(
      collectFieldsSnapshot(document).request.sections.map((s) => s.sectionId),
    ).toEqual(["careerlink-personal"]);
    expect(collectedNames()).toEqual([
      "englishName",
      "hanjaName",
      "birthDate",
      "postalCode",
      "address",
      "addressDetail",
      "gender",
      "militaryStatus",
    ]);
  });

  it("reads HOB as the hanja name only when its label says so", () => {
    mountPersonal(["hanjaNameAsHob"]);
    expect(collectedNames()).toEqual(["hanjaName"]);

    mountPersonal(["hobby"]);
    expect(collectedNames()).toEqual([]);
  });

  it("prepares with the personal section and no action", () => {
    mountPersonal();
    expect(collectPreparationSnapshot(document).request.sections).toEqual([
      { sectionId: "careerlink-personal", actionCandidates: [] },
    ]);
  });
});
