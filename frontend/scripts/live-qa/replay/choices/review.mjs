// 시험 화면 하나를 확장의 수집, 서버의 규칙, 확장의 검토 단계에 넣고 고른 선택지를 돌려준다.
import eligible from "../../../../fixtures/profile-full.eligible.example.json";
import ineligible from "../../../../fixtures/profile-full.ineligible.example.json";
import { careerlinkPersonalSameValue } from "../../../../src/autofill/adapters/careerlink/personal";
import { careerlinkSection } from "../../../../src/autofill/adapters/careerlink/sections";
import { basicTarget } from "../../../../src/autofill/adapters/hplace/basic-write";
import { hplaceUnverifiedRows } from "../../../../src/autofill/adapters/hplace/unverified-structure";
import { v1Target } from "../../../../src/autofill/adapters/hplace/v1-basic-write";
import { v1HistoryProfileCount } from "../../../../src/autofill/adapters/hplace/v1-history-collection";
import { ownedV1HistoryControl } from "../../../../src/autofill/adapters/hplace/v1-history-controls";
import { v1HistoryTarget } from "../../../../src/autofill/adapters/hplace/v1-history-write";
import { ownedLotteHistoryControl } from "../../../../src/autofill/adapters/lotte/history-controls";
import { lotteHistoryTarget } from "../../../../src/autofill/adapters/lotte/history-write";
import { lottePersonalTarget } from "../../../../src/autofill/adapters/lotte/personal-write";
import { getWorkflowAdapter } from "../../../../src/autofill/adapters/workflow";
import { validateFieldsResponse } from "../../../../src/autofill/api/validate-response";
import { collectFieldsSnapshot } from "../../../../src/autofill/dom/collect";
import { nativeTarget } from "../../../../src/autofill/policy/native-form-write";
import { buildReviewPlan } from "../../../../src/autofill/review/review-plan";
import { installExecutionPolicy } from "../../../../src/autofill/workflow/execution-policy";
import { buildResultModel } from "../../../../src/autofill/workflow/result-model";
import { adapterProfileValue } from "../../../../src/autofill/workflow/workflow-model";
import { approvedReviewExecution } from "../../../../src/autofill/workflow/workflow-write-items";
import { PROFILE_CATEGORIES } from "../../../../src/profile/field-definitions";

/** 묶음마다 항목이 하나인 가짜 프로필에서 적은 칸만 바꾼다. 값은 프로필 화면의 선택지 이름이다. */
export function profileWith(choices) {
  const { profile } = structuredClone(ineligible);
  const { disability, veteran } = structuredClone(eligible.profile);
  Object.assign(profile, { disability, veteran });
  profile.education = ["highSchool", "university", "graduateSchool"].map(
    (section) =>
      profile.education.findLast(({ sectionId }) => sectionId === section),
  );
  Object.assign(profile.education[1].values, {
    doubleMajorStatus: "없음",
    additionalMajorName: "",
    additionalMajorField: "",
  });
  profile.careers = profile.careers.slice(0, 1);
  for (const [key, label] of Object.entries(choices)) {
    const [category, section, id] = key.split(".");
    const { sections, topLevelFields = [] } = PROFILE_CATEGORIES.find(
      (found) => found.id === category,
    );
    const field = [
      ...(sections.find((found) => found.id === section)?.fields ?? []),
      ...topLevelFields,
    ].find((found) => found.id === id);
    const value =
      field.options?.find((option) => option.label === label)?.value ?? label;
    // 최종학력은 대학교 항목에 저장한다.
    const values = Array.isArray(profile[category])
      ? profile[category].find(
          ({ sectionId }) =>
            sectionId === (section === category ? "university" : section),
        ).values
      : profile[category];
    values[id] = value;
  }
  return profile;
}

async function post(path, body) {
  const response = await fetch(`http://localhost:8080${path}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`${path} ${response.status}`);
  return response.json();
}

/** 옛 방식의 만점기준은 평점을 쓴 뒤에 고른다. */
function afterScore(name, profile, read) {
  if (name !== "hplace.mrs2.college.perfectScore") return read();
  const score = document.querySelector('[name="college[0].score"]');
  const { gpaScore } = profile.education.find(
    ({ sectionId }) => sectionId === "university",
  ).values;
  score.value = String(Number(gpaScore));
  const target = read();
  score.value = "";
  return target;
}

/** 확장이 쓰기 직전에 정한 이름과 같은 선택지 */
function matching(handle, item, options, profile) {
  const name = handle.candidate.domName;
  const key = name.split(".").at(-1);
  const value = item.profileValue ?? "";
  if (name.startsWith("careerlink."))
    return options.filter((label) =>
      careerlinkPersonalSameValue(handle, item, label, value),
    );
  const target = () => {
    const card = ownedV1HistoryControl(handle);
    if (card) return v1HistoryTarget(card, value);
    if (name.startsWith("hplace.v1.")) return v1Target(key, value);
    if (name.startsWith("hplace.detail."))
      return basicTarget(key, value, document);
    if (name.startsWith("hplace.mrs2."))
      return afterScore(name, profile, () => nativeTarget(handle, value));
    if (name.startsWith("lotte.personal."))
      return lottePersonalTarget(key, value);
    return lotteHistoryTarget(ownedLotteHistoryControl(handle), value);
  };
  const wanted = target();
  return options.filter((label) => label === wanted);
}

/** 패널이 쓰기 전에 하는 선택(workflow-analysis.ts): 확인이 필요한 칸도 값이 정해졌으면 고른다. */
function selectAutomatically(adapter, handle, item) {
  const automatic =
    item.status === "needs-review" && !item.disabled
      ? { ...item, selected: true }
      : item;
  return adapter.canWriteProfileOption?.(handle, automatic) === false
    ? { ...automatic, selected: false }
    : automatic;
}

/** 새 방식은 프로필 항목 수만큼 줄을 더한다. 더하지 않은 줄의 칸은 화면에 없다. */
function hasRow(name, profile) {
  const group =
    /^hplace\.v1\.(highschool|college|graduateSchool|career)\./.exec(name)?.[1];
  return (
    !group || v1HistoryProfileCount(`hplace.v1.${group}.add`, profile) !== 0
  );
}

/** 지금 화면을 수집하고 서버에 한 번 묻는다. 그 뒤로는 프로필만 바꿔 가며 검토한다. */
export async function analyzePage() {
  const { host, pathPattern } = collectFieldsSnapshot(document).request.site;
  const { executionPolicy } = await post("/api/v1/execution-policy", {
    host,
    pathPattern,
  });
  installExecutionPolicy(document, executionPolicy ?? undefined);
  const { request, registry } = collectFieldsSnapshot(document);
  const analysis = validateFieldsResponse(
    request,
    await post("/api/v1/fields/analyze", request),
  );
  const adapter = getWorkflowAdapter(document);
  const controls = request.sections
    .flatMap(({ fields, items = [] }) => [
      ...fields,
      ...items.flatMap((item) => item.fields),
    ])
    .map(({ domName, candidateId }) => ({
      name: domName,
      field: analysis.fields.find((found) => found.candidateId === candidateId),
    }));

  const review = ({ name, field }, profile) => {
    const { handle } = registry.lookupField(field.candidateId);
    const preferred =
      adapter.isFreshRowDefault(name) ||
      adapter.prefersProfileValue?.(handle, field);
    const { items } = buildReviewPlan({
      // 규칙으로 분석한 화면은 칸마다 따로 항목을 만든다. 보려는 칸만 넘긴다.
      analysis: { ...analysis, fields: hasRow(name, profile) ? [field] : [] },
      profile,
      registry,
      ignoreCurrentValueCandidateIds: new Set(
        preferred ? [field.candidateId] : [],
      ),
      normalizeDirectValue: (key, value) =>
        adapterProfileValue(adapter, key, value),
    });
    const found = items.find(
      ({ candidateId }) => candidateId === field.candidateId,
    );
    const item = found && selectAutomatically(adapter, handle, found);
    // 더하지 않은 줄은 칸이 없다. 패널처럼 확장이 따로 만드는 안내를 본다.
    const reviewItems = item
      ? [item]
      : hplaceUnverifiedRows(document, request, profile).filter(
          ({ profileFieldKey }) =>
            profileFieldKey === "education.highSchool.academicProcess",
        );
    const approved =
      approvedReviewExecution(reviewItems, new Set()).approvedCandidateIds
        .size > 0;
    return {
      choose: (options) =>
        approved ? matching(handle, item, options, profile) : [],
      reported:
        buildResultModel({ reviewItems, results: [], profile }).pending.length >
        0,
      why: item
        ? `${name} ${item.profileValue ?? ""} ${item.reason}`
        : `${name} 줄이 없음`,
    };
  };
  return {
    controls: controls
      .filter(({ field }) => field?.matchType === "MATCH")
      .map((control) => ({
        name: control.name,
        profileKey: control.field.valueBinding.profileFieldKey,
        review: (profile) => review(control, profile),
      })),
    /** 검토하는 동안 화면은 그대로다. 보이는지를 한 번만 계산한다. */
    read: (run) => registry.withReadCache(run),
  };
}

/**
 * 커리어링크의 학력과 경력은 입력 창에서 채운다. 확장이 창에 넣으려는 값을 본다. 넣으려던 값이
 * 선택지에 없거나 필수 칸이 비면 결과 화면에 칸 이름이 나온다(entry-dialog.ts의 `addEntry`).
 */
export function reviewDialog(list, options, required, profile) {
  const [code, control] = list.split(".");
  const section = careerlinkSection(code);
  const field = section
    .fields(section.entries(profile)[0])
    .find(
      (found) =>
        (found.kind === "select" && found.name === control.toLowerCase()) ||
        (found.kind === "toggle" && options.includes(found.group)) ||
        (found.kind === "check" && options.includes(found.label)),
    );
  const accepts = (label) =>
    field?.kind === "select"
      ? field.accepts(label)
      : label === (field?.choice ?? field?.label);
  const chosen = options.filter(accepts);
  return {
    choose: () => chosen,
    reported: chosen.length === 0 && (required || field !== undefined),
    why: list,
  };
}
