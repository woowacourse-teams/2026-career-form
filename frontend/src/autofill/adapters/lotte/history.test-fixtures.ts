import type {
  FieldAnalysis,
  FieldsAnalyzeRequest,
  FieldsAnalyzeResponse,
  PreparationAnalyzeRequest,
  PreparationAnalyzeResponse,
} from "../../api/types";
import { createEmptyProfile, type Profile } from "../../../profile/model";
import { setHplacePage } from "../../workflow/test-utils/hplace.fixture";
import sample from "./__fixtures__/history-fields-response.json";
import {
  countForbiddenClicks,
  customSelectHtml,
  lotteUrl,
  wireCustomSelects,
} from "./lotte.test-fixtures";

const select = (name: string, options: [string, string][]) =>
  customSelectHtml(`${name}_sel`, [[name, name], ...options], name, name);

const careerRow = `
  <fieldset class="form-field-body" name="career">
    <div class="form-reset"><button type="button" class="btn" name="addBtn">추가</button><button type="button" class="btn">삭제</button></div>
    <input name="careerid" type="hidden">
    <input name="compnm" type="text" maxlength="50" title="회사명">
    ${select("inofficecd", [["1", "재직"], ["2", "퇴직"]])}
    <input name="yearsalary" type="text" maxlength="7" title="연봉">
    ${select("comptypecd", [["1", "일반기업"]])}
    <input name="buscontent" type="text" maxlength="20">
    <input name="workstayyyymm" type="text" maxlength="6">
    <input name="workendyyyymm" type="text" maxlength="6">
    <input name="changereason" type="text" maxlength="20">
    ${select("hiretypecd", [["1", "정규직"], ["2", "계약직"], ["4", "인턴"], ["7", "임시직"]])}
    <input name="deptnm" type="text" maxlength="20">
    <input name="jobgreadnm" type="text" maxlength="20">
    <input name="jobrespnm" type="text" maxlength="20">
    <input name="jobnm" type="text" maxlength="50">
    <textarea name="detaildesc" maxlength="150"></textarea>
  </fieldset>`;

const projectRow = `
  <fieldset class="form-field-body" name="project">
    <div class="form-reset"><button type="button" class="btn" name="addBtn">추가</button></div>
    <input name="appprojectid" type="hidden" readonly>
    <input name="projectnm" type="text" maxlength="50">
    <textarea name="performdesc" maxlength="400"></textarea>
    <input name="projectorgnm" type="text" maxlength="50">
    <input name="workstayyyymm" type="text" maxlength="6">
    <input name="workendyyyymm" type="text" maxlength="6">
    <input name="role" type="text" maxlength="50">
  </fieldset>`;

const rowSection = (cls: string, title: string, row: string) => `
  <div class="ui-form-section ${cls}">
    <div class="form-field">
      <h3 class="form-tit">${title}</h3>
      <button type="button" class="add-form-btn" name="enableBtn">추가</button>
      <button type="button" class="del-form-btn">전체 삭제</button>
      ${row}
    </div>
  </div>`;

/**
 * 실화면(2026-12-14 측정) 이력사항 단계의 경력·프로젝트 골격. 값과 문구는 합성이다.
 * 사이트 동작을 흉내 낸다: 항목 켜기는 버튼에 `display: none`, 행에 `display: block`을
 * 달고, 행의 추가 버튼은 빈 행을 마지막 행 뒤에 붙인다.
 */
export function mountLotteHistory(url = lotteUrl) {
  setHplacePage(url);
  document.head.replaceChildren();
  document.body.innerHTML = `
    <div class="ui-content step1" id="step1" style="display:none">
      <input type="text" id="nmeng">
    </div>
    <div class="ui-content step2 on" id="step2">
      ${rowSection("careerInfo", "경력사항", careerRow)}
      ${rowSection("projectInfo", "프로젝트", projectRow)}
    </div>
    <div class="ui-content step3" id="step3" style="display:none"></div>
    <div class="quick-menu">
      <button type="button" class="forbidden">임시저장</button>
      <button type="button" class="forbidden">제출하기</button>
    </div>`;
  const template = new Map(
    [...document.querySelectorAll("fieldset.form-field-body")].map((row) => [
      row.getAttribute("name")!,
      row.outerHTML,
    ]),
  );
  const addClicks: string[] = [];
  const wireAdd = (row: Element) =>
    row.querySelector('button[name="addBtn"]')!.addEventListener("click", () => {
      const name = row.getAttribute("name")!;
      addClicks.push(`${name}.add`);
      const rows = row.parentElement!.querySelectorAll(
        `fieldset.form-field-body[name="${name}"]`,
      );
      rows[rows.length - 1].insertAdjacentHTML("afterend", template.get(name)!);
      const added = row.parentElement!.querySelectorAll(
        `fieldset.form-field-body[name="${name}"]`,
      )[rows.length] as HTMLElement;
      added.style.display = "block";
      wireCustomSelects(added);
      wireAdd(added);
    });
  for (const section of document.querySelectorAll(".ui-form-section")) {
    const enable = section.querySelector<HTMLButtonElement>(
      'button[name="enableBtn"]',
    )!;
    const row = section.querySelector<HTMLElement>("fieldset.form-field-body")!;
    enable.addEventListener("click", () => {
      addClicks.push(`${row.getAttribute("name")}.enable`);
      enable.style.display = "none";
      row.style.display = "block";
    });
    wireAdd(row);
  }
  wireCustomSelects(document.body);
  return { addClicks: () => addClicks, forbiddenClicks: countForbiddenClicks() };
}

export function lotteHistoryProfile(): Profile {
  const profile = createEmptyProfile();
  profile.careers = [
    {
      id: "career-1",
      sectionId: "career",
      values: {
        companyName: "합성상사",
        employmentStatus: "퇴직",
        startDate: "2019-03",
        endDate: "2021-02-28",
        terminationReason: "합성 이직",
        employmentType: "정규",
        department: "합성팀",
        position: "합성직위",
        responsibilities: "합성 업무 내용",
      },
    },
    {
      id: "career-2",
      sectionId: "career",
      values: {
        companyName: "합성기업",
        employmentStatus: "재직중",
        startDate: "2021-03",
        employmentType: "계약",
        department: "합성부",
      },
    },
  ];
  profile.projects = [
    {
      id: "project-1",
      sectionId: "project",
      values: {
        projectName: "합성 프로젝트",
        activityDetails: "합성 활동",
        organization: "합성기관",
        startDate: "2020-01",
        endDate: "2020-06",
        role: "합성역할",
      },
    },
  ];
  return profile;
}

const sampleFields = new Map(
  (sample as FieldsAnalyzeResponse).fields.map((field) => [
    field.candidateId,
    field,
  ]),
);

/** 실제 백엔드 응답 표본(`__fixtures__/history-fields-response.json`)을 행마다 같은 규칙으로 맞춘다. */
export function lotteHistoryAnalysis(
  request: FieldsAnalyzeRequest,
): FieldsAnalyzeResponse {
  return {
    snapshotId: request.snapshotId,
    mode: "ADAPTER",
    analysisStatus: "COMPLETE",
    fields: request.sections
      .flatMap((section) => section.fields)
      .flatMap((field): FieldAnalysis[] => {
        const key = /^lotte\.(\w+)\.\d+\.(\w+)$/.exec(field.domName ?? "");
        const analysis = key && sampleFields.get(`${key[1]}.${key[2]}`);
        return analysis
          ? [{ ...analysis, candidateId: field.candidateId }]
          : [];
      }),
  };
}

/** 백엔드처럼 롯데 행 추가마다 ADD_REPEATABLE_GROUP 계획을 낸다. */
export function lotteHistoryPreparation(
  request: PreparationAnalyzeRequest,
): PreparationAnalyzeResponse {
  return {
    snapshotId: request.snapshotId,
    mode: "ADAPTER",
    analysisStatus: "COMPLETE",
    preparationPlans: request.sections
      .flatMap((section) => section.actionCandidates)
      .map((action) => ({
        actionCandidateId: action.candidateId,
        command: "ADD_REPEATABLE_GROUP",
        expectedEffect: "GROUP_COUNT_INCREMENT",
      })),
  };
}
