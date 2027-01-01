// 양식별 정답표와 빠짐 검사
import { ABSENT, TYPED, WRITTEN_FIELDS } from "./decision.mjs";
import { careerlink } from "./careerlink.mjs";
import { hplaceMrs2 } from "./hplace-mrs2.mjs";
import { hplaceV1 } from "./hplace-v1.mjs";
import { lotte } from "./lotte.mjs";
import { samsung } from "./samsung.mjs";

export const forms = { hplaceMrs2, hplaceV1, lotte, careerlink, samsung };

/** 회사마다 다른 정답을 합친다. */
export const answersOf = (field, company) => ({
  ...field.answers,
  ...field.except?.[company],
});

/** 프로필에서 고르는 칸: `칸 -> 선택지 이름` */
export function profileChoices(categories) {
  const choices = {};
  for (const { id, sections, topLevelFields = [] } of categories) {
    const add = (section, field) => {
      if (field.inputType === "select")
        choices[`${id}.${section}.${field.id}`] = (field.options ?? []).map(
          (option) => option.label ?? option,
        );
    };
    for (const section of sections)
      for (const field of section.fields) add(section.id, field);
    for (const field of topLevelFields) add(id, field);
  }
  return choices;
}

/** 정답이 없는 프로필 선택지와, 프로필에 없는 선택지의 정답 */
export function gaps(form, choices) {
  const found = [];
  for (const [key, labels] of Object.entries(choices)) {
    const field = form.fields[key];
    if (!field) found.push(`${form.title}: ${key}의 정답이 없음`);
    if (!field || field === ABSENT || field === TYPED) continue;
    for (const label of labels)
      if (!(label in field.answers))
        found.push(`${form.title}: ${key} ${label}의 정답이 없음`);
    for (const label of Object.keys(field.answers))
      if (!labels.includes(label))
        found.push(`${form.title}: ${key} ${label}은 프로필에 없음`);
  }
  for (const key of WRITTEN_FIELDS)
    if (!form.fields[key]) found.push(`${form.title}: ${key}의 정답이 없음`);
  for (const key of Object.keys(form.fields))
    if (!(key in choices) && !WRITTEN_FIELDS.includes(key))
      found.push(`${form.title}: ${key}는 프로필에서 고르는 칸이 아님`);
  return found;
}

const listsOf = (field) => [field.site, ...(field.also ?? [])];

/** 이 칸의 선택지. 같은 뜻의 목록이 여럿이면 합친다. */
export const optionsOf = (field, site) => [
  ...new Set(listsOf(field).flatMap((name) => site[name] ?? [])),
];

/** 알려진 버그를 뺀 나머지. 더는 어긋나지 않는 버그는 고쳐진 것이니 정답표에서 지우게 한다. */
export function unexpected(form, wrong) {
  const known = Object.entries(form.known ?? {}).flatMap(([issue, names]) =>
    names.map((name) => ({ issue, name })),
  );
  const covers = ({ name }, { key, label }) =>
    name === key || name === `${key} ${label}`;
  return [
    ...wrong
      .filter((row) => !known.some((bug) => covers(bug, row)))
      .map(({ text }) => text),
    ...known
      .filter((bug) => !wrong.some((row) => covers(bug, row)))
      .map(
        ({ issue, name }) =>
          `고쳐짐 ${issue} ${name}: 정답표의 known에서 지운다`,
      ),
  ];
}

/** 정답표와 저장본의 어긋남. `sites`는 `회사 -> 목록 이름 -> 선택지`다. 회사에 없는 칸은 넘어간다. */
export function mismatches(form, sites) {
  const found = [];
  const fields = Object.entries(form.fields).filter(([, field]) => field.site);
  const claimed = new Set([
    ...Object.values(form.others).flat(),
    ...fields.flatMap(([, field]) => listsOf(field)),
  ]);
  for (const [company, site] of sites) {
    for (const [key, field] of fields)
      for (const name of listsOf(field))
        for (const answer of Object.values(answersOf(field, company)))
          if (
            typeof answer === "string" &&
            site[name] &&
            !site[name].includes(answer)
          )
            found.push(`${company} ${key}: ${name}에 ${answer}이 없음`);
    for (const name of Object.keys(site))
      if (!claimed.has(name))
        found.push(
          `${company} ${name}: 정답표에 없는 목록 (${site[name].slice(0, 5).join(", ")})`,
        );
  }
  for (const name of claimed)
    if (![...sites.values()].some((site) => site[name]))
      found.push(`${name}: 저장본 어디에도 없는 목록`);
  return found;
}
