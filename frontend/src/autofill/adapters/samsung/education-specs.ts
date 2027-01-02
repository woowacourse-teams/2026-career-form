import { sameHighSchool, schoolQueries, schoolRegion } from "./names";
import type { SamsungSpec } from "./spec";

const highSchool = "education.highSchool.";

/** 학력사항에서 표의 줄이 아닌 칸. 줄은 `entries.ts`가 더하고 채운다. */
export const educationSpecs: readonly SamsungSpec[] = [
  {
    key: "finalEducation",
    selector: "#education",
    kind: "select",
    label: "최종학력",
    binding: { profile: "education.university.latestEducationType" },
  },
  {
    key: "highSchool",
    selector: "#schl",
    kind: "search",
    label: "고등학교",
    binding: { profile: `${highSchool}schoolName` },
    queries: schoolQueries,
    same: (shown, target, profile) =>
      sameHighSchool(
        shown,
        target,
        schoolRegion(
          profile?.education.find(({ sectionId }) => sectionId === "highSchool")
            ?.values.schoolRegion,
        ),
      ),
  },
  {
    key: "highSchoolGraduation",
    selector: "#grad",
    kind: "select",
    label: "고등학교 졸업구분",
    // 검정고시는 재학 상태가 아니라 학업과정에 적는다.
    binding: {
      profile: `${highSchool}completionStatus`,
      instead: {
        profile: `${highSchool}academicProcess`,
        value: "대입 검정고시",
      },
    },
  },
  {
    key: "highSchoolStart",
    selector: "#entym",
    kind: "text",
    label: "고등학교 입학년월",
    binding: { recipe: "YEAR_MONTH", profile: `${highSchool}startDate` },
  },
  {
    key: "highSchoolEnd",
    selector: "#gradym",
    kind: "text",
    label: "고등학교 졸업년월",
    binding: { recipe: "YEAR_MONTH", profile: `${highSchool}endDate` },
  },
  {
    key: "detailMajor",
    selector: 'input[name="masconstnm"]',
    kind: "text",
    label: "세부전공",
    binding: { profile: "education.graduateSchool.researchField" },
  },
  {
    key: "thesisTitle",
    selector: 'input[name="masthesis"]',
    kind: "text",
    label: "논문제목",
    binding: { profile: "education.graduateSchool.thesisTitle" },
  },
];
