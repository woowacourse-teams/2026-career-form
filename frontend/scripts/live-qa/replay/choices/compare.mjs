// 프로필의 모든 선택지를 저장본의 선택지에 넣어 보고 사람이 적은 정답과 비교한다.
// 저장본(SITE_SNAPSHOTS)과 8080 포트의 서버가 있어야 돈다.
import { snapshotReader } from "../snapshot.mjs";
import {
  answersOf,
  forms,
  mismatches,
  optionsOf,
  unexpected,
} from "./decisions.mjs";
import {
  mountCareerlink,
  mountLotte,
  mountMrs2,
  mountSamsung,
  mountV1,
} from "./pages.mjs";
import {
  analyzePage,
  profileWith,
  reviewDialog,
  reviewSamsungRow,
} from "./review.mjs";
import { careerlinkRequired, siteOptions } from "./site-options.mjs";

const root = process.env.SITE_SNAPSHOTS;
const snapshots = snapshotReader(root);

const eachCompany = (id, screens, mount) =>
  forms[id].companies.flatMap((company) =>
    screens.map((screen) => ({
      companies: [company],
      mount: () => mount(root, company, ...screen),
    })),
  );
const shared = (id, screens, mount) =>
  screens.map((screen) => ({
    companies: forms[id].companies,
    mount: () => mount(...screen),
  }));
const screens = {
  hplaceMrs2: eachCompany("hplaceMrs2", [["1"], ["1", true], ["2"]], mountMrs2),
  hplaceV1: shared("hplaceV1", [["1"], ["1", true], ["2"]], mountV1),
  lotte: eachCompany("lotte", [["1"], ["2"]], mountLotte),
  careerlink: shared("careerlink", [[], [true]], mountCareerlink),
  samsung: shared(
    "samsung",
    [["basic"], ["education"], ["career"]],
    mountSamsung,
  ),
};

const UNIVERSITY = "education.university.";
const GRADUATE = "education.graduateSchool.";
const doubleMajor = (school) => ({
  [`${school}doubleMajorStatus`]: "있음",
  [`${school}additionalMajorName`]: "경제금융학부",
});
const minor = (school) => ({
  [`${school}minorStatus`]: "있음",
  [`${school}minorName`]: "경제금융학부",
});
const juniorCollege = {
  [`${UNIVERSITY}schoolType`]: "전문대학",
  [`${UNIVERSITY}degreeLevel`]: "전문학사",
};

/** 그 선택지가 뜻을 가지려면 함께 있어야 하는 프로필 값 */
const context = Object.fromEntries(
  [UNIVERSITY, GRADUATE].flatMap((school) => [
    [`${school}doubleMajorStatus`, doubleMajor(school)],
    [`${school}additionalMajorField`, doubleMajor(school)],
    [`${school}minorStatus`, minor(school)],
    [`${school}minorField`, minor(school)],
  ]),
);
context["military.military.militaryStatus"] = {
  "military.military.militaryType": "",
};
const samsungContext = {
  ...context,
  // 학교 구분이 있으면 그것으로 학력을 정한다.
  [`${UNIVERSITY}degreeLevel`]: { [`${UNIVERSITY}schoolType`]: "" },
  // 종류가 있으면 해당 여부보다 먼저다.
  "disability.disability.disabilityStatus": {
    "disability.disability.disabilityType": "",
  },
};

/** 서버가 다른 항목과 이어 둔 칸에서 함께 정해지는 프로필 항목 */
const secondMajors = Object.entries({
  college: UNIVERSITY,
  graduateSchool: GRADUATE,
}).flatMap(([row, school]) => [
  [
    `hplace.mrs2.${row}.major1.majorTypeCode`,
    ["doubleMajorStatus", "minorStatus"].map((id) => school + id),
  ],
  [
    `hplace.mrs2.${row}.major1.majorCategoryCode`,
    ["additionalMajorField", "minorField"].map((id) => school + id),
  ],
]);
const v1SecondMajors = [
  ["college", UNIVERSITY],
  ["graduateSchool", GRADUATE],
].flatMap(([row, school]) => [
  [
    `hplace.v1.${row}.0.major1.majorTypeCode`,
    ["doubleMajorStatus", "minorStatus"].map((id) => school + id),
  ],
  [
    `hplace.v1.${row}.0.major1.majorCategoryCode`,
    ["additionalMajorField", "minorField"].map((id) => school + id),
  ],
]);
const decidedBy = new Map([
  ...secondMajors,
  ...v1SecondMajors,
  [
    "hplace.mrs2.highschool.graduationTypeCode",
    [
      "education.highSchool.completionStatus",
      "education.highSchool.academicProcess",
    ],
  ],
  [
    "hplace.v1.highschool.0.graduationTypeCode",
    [
      "education.highSchool.completionStatus",
      "education.highSchool.academicProcess",
    ],
  ],
  [
    "lotte.personal.militaryType",
    ["military.military.militaryType", "military.military.militaryStatus"],
  ],
  ["lotte.finalEducation.0.level", ["education.education.latestEducationType"]],
  [
    "samsung.education.finalEducation",
    ["education.education.latestEducationType"],
  ],
  [
    "samsung.education.highSchoolGraduation",
    [
      "education.highSchool.completionStatus",
      "education.highSchool.academicProcess",
    ],
  ],
  [
    "samsung.basic.disability",
    [
      "disability.disability.disabilityType",
      "disability.disability.disabilityStatus",
    ],
  ],
  ["samsung.basic.veteran", ["veteran.veteran.veteranStatus"]],
]);

/** 정답과 어긋난 선택지. 화면에 있는데 넣어 보지 못한 칸과, 고쳐졌는데 남은 known도 담는다. */
export async function compare(id) {
  const form = forms[id];
  const sites = new Map(
    form.companies.map((company) => [
      company,
      siteOptions[id](snapshots, company),
    ]),
  );
  const wrong = [];
  const checked = new Set();
  /** 한 칸에 프로필 선택지를 하나씩 넣어 본다. 화면이 같은 회사는 한 번에 비교한다. */
  const given = (key, label) => ({
    ...(id === "samsung" ? samsungContext : context)[key],
    [key]: label,
  });
  const check = (key, targets, review) => {
    for (const label of Object.keys(form.fields[key].answers))
      judge(key, label, targets, review(given(key, label)));
  };
  /** 고른 선택지가 정답과 다르면 적어 둔다. */
  const judge = (key, label, targets, { choose, reported, why }) => {
    const field = form.fields[key];
    for (const [company, options] of targets) {
      checked.add(`${company} ${key}`);
      const chosen = choose(options).join(", ");
      const answer = answersOf(field, company)[label];
      const right =
        typeof answer === "string"
          ? chosen === answer
          : answer.none
            ? !chosen && reported
            : !Object.values(field.answers).includes(chosen);
      if (!right)
        wrong.push({
          key,
          label,
          text: `${company} ${key} ${label}: 정답 ${JSON.stringify(answer)}, 고름 "${chosen}", 알림 ${reported} (${why})`,
        });
    }
  };

  const seen = new Set();
  for (const { companies, mount } of screens[id]) {
    await mount();
    const page = await analyzePage();
    page.read(() => {
      for (const { name, profileKey, review } of page.controls)
        for (const key of decidedBy.get(name) ?? [profileKey]) {
          const field = form.fields[key];
          if (!field?.site) continue;
          const targets = companies
            .map((company) => [company, optionsOf(field, sites.get(company))])
            .filter(
              ([company, options]) =>
                options.length && !seen.has(`${company} ${name} ${key}`),
            );
          for (const [company] of targets)
            seen.add(`${company} ${name} ${key}`);
          const row = name.startsWith("lotte.college.") ? juniorCollege : {};
          if (targets.length)
            check(key, targets, (choices) =>
              review(profileWith({ ...row, ...choices })),
            );
        }
    });
  }
  if (id === "careerlink")
    for (const [company, site] of sites) {
      const required = careerlinkRequired(snapshots, company);
      for (const [key, field] of Object.entries(form.fields))
        for (const list of [field.site, ...(field.also ?? [])].filter(
          (name) => site[name] && !/^(PSN|ADD_PNT)_INFO/.test(name),
        )) {
          const row = list.startsWith("COLLEGE_INFO") ? juniorCollege : {};
          check(key, [[company, site[list]]], (choices) =>
            reviewDialog(
              list,
              site[list],
              required.has(list),
              profileWith({ ...row, ...choices }),
            ),
          );
        }
    }

  if (id === "samsung")
    for (const [company, site] of sites)
      for (const [key, field] of Object.entries(form.fields)) {
        if (!/^(학력|경력) /.test(field.site)) continue;
        const options = site[field.site];
        for (const label of Object.keys(field.answers))
          judge(
            key,
            label,
            [[company, options]],
            await reviewSamsungRow(
              field.site,
              key.split(".")[1],
              options,
              mountSamsung,
              profileWith(given(key, label)),
            ),
          );
      }

  for (const [company, site] of sites)
    for (const [key, field] of Object.entries(form.fields))
      if (
        field.site &&
        optionsOf(field, site).length &&
        !checked.has(`${company} ${key}`)
      )
        wrong.push({
          key,
          text: `${company} ${key}: 화면에 있는데 확장이 수집하지 않음`,
        });
  return [...mismatches(form, sites), ...unexpected(form, wrong)];
}
