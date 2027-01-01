import type {
  FieldAnalysis,
  FieldsAnalyzeRequest,
  FieldsAnalyzeResponse,
  MatchedFieldAnalysis,
} from "../../api/types";
import { collectFieldsSnapshot } from "../../dom/collect";
import type { FieldCandidateHandle } from "../../dom/types";
import { createEmptyProfile, type Profile } from "../../../profile/model";
import { setHplacePage } from "../../workflow/test-utils/hplace.fixture";
import sample from "./__fixtures__/personal-fields-response.json";

export const lotteUrl = "https://recruit.lotte.co.kr/apply/write/22000001";

/** 롯데 선택 칸 골격. 이력사항 행의 선택 칸은 묶음에 `name`이 있다. */
export const customSelectHtml = (
  id: string,
  options: [string, string][],
  selected?: string,
  groupName?: string,
) => {
  const chosen = selected ?? options[0][0];
  const label = options.find(([value]) => value === chosen)![1];
  return `<div class="select-custom-group ui-select-custom"${groupName ? ` name="${groupName}"` : ""}>
    <select id="${id}" style="display: none">${options
      .map(
        ([value, text]) =>
          `<option value="${value}"${value === chosen ? " selected" : ""}>${text}</option>`,
      )
      .join("")}</select>
    <button type="button" class="bttn-select-custom" role="combobox" aria-expanded="false">${label}</button>
    <div class="select-dropdown" role="listbox">${options
      .map(
        ([value, text]) =>
          `<div class="custom-opt${value === chosen ? " custom-opt--selected" : ""}" role="option">${text}</div>`,
      )
      .join("")}</div>
  </div>`;
};

const select = customSelectHtml;

const radio = (name: string, id: string, value: string, label: string) =>
  `<input type="radio" name="${name}" id="${id}" value="${value}"><label for="${id}">${label}</label>`;

const placeholder = (text: string): [string, string] => [text, text];

/**
 * 실화면(2026-12-14 측정) 개인정보 단계 골격. 값과 문구는 합성이다. 사이트
 * jQuery 동작 대신 선택 칸의 목록 클릭을 합성 스크립트로 흉내 낸다.
 */
export function mountLottePersonal(url = lotteUrl) {
  setHplacePage(url);
  document.head.replaceChildren();
  document.body.innerHTML = `
    <div class="ui-content step1 on" id="step1">
      <h2>개인정보</h2>
      <input type="text" id="nm" readonly value="합성이름">
      <input type="text" id="nmeng" placeholder="ex)HONG GILDONG">
      <input type="radio" name="sex" id="sexM" value="M" disabled readonly checked><label for="sexM">남</label>
      <input type="radio" name="sex" id="sexF" value="F" disabled readonly><label for="sexF">여</label>
      ${select("continentcd", [
        ["10010", "아시아"],
        ["10020", "유럽"],
      ])}
      ${select(
        "nationcd",
        [
          ["10010", "그루지아"],
          ["10040", "대한민국"],
          ["10340", "일본"],
        ],
        "10040",
      )}
      <input type="text" id="mobile" readonly value="01000000000">
      <input type="hidden" id="zipcd" readonly value="">
      <input type="text" id="address" title="주소" readonly value="">
      <button type="button" id="goPopAddr" title="새창열림">주소찾기</button>
      <input type="text" id="addrdetail" title="상세주소" maxlength="50" readonly value="">
      ${select("approute", [
        ["", "지원경로를 선택해주세요."],
        ["03", "롯데그룹 홈페이지"],
      ])}
      ${radio("veteransrate", "veteransrate1", "0", "비대상")}
      ${radio("veteransrate", "veteransrate2", "5", "5% 가점대상")}
      ${radio("veteransrate", "veteransrate3", "10", "10% 가점대상")}
      ${radio("defectyn", "defectyn1", "N", "비대상")}
      ${radio("defectyn", "defectyn2", "Y", "대상")}
      ${select("armytypecd", [
        placeholder("병역여부를 선택해 주세요."),
        ["00011", "사병(전역(예정))"],
        ["00014", "공익근무요원(전역(예정))"],
        ["00018", "병역특례(전역(예정))"],
        ["00021", "면제"],
        ["00052", "미필(미입대)"],
      ])}
      ${select("warloadcd", [placeholder("군별"), ["00011", "육군"], ["00021", "해군"], ["00041", "해병"]])}
      ${select("armybranchcd", [placeholder("병과"), ["00001", "보병"], ["00011", "헌병"], ["00021", "통신"], ["00034", "기타"]])}
      ${select("armyrankcd", [placeholder("계급"), ["00011", "이병"], ["00014", "병장"], ["00021", "하사"]])}
      <div id="army2" class="input-txt columns error-check">
        <input type="text" id="armysta" name="armysta" maxlength="8">
        <input type="text" id="armyend" name="armyend" maxlength="8">
      </div>
      <button type="button" class="forbidden">제출하기</button>
    </div>
    <div class="ui-content step2" id="step2" style="display:none">
      <h2>이력사항</h2><input type="text" name="compnm">
    </div>
    <div class="ui-content step3" id="step3" style="display:none"><h2>자기소개서</h2></div>
    <div class="quick-menu">
      <button type="button" class="forbidden">임시저장</button>
      <button type="button" class="forbidden">미리보기</button>
      <button type="button" class="forbidden">제출하기</button>
    </div>`;
  wireCustomSelects(document.body);
  return { forbiddenClicks: countForbiddenClicks() };
}

/** 공고마다 없을 수 있는 영문이름과 국적 칸을 없앤다(2026-12-23 저장본에 없는 공고가 있음). */
export function removeLotteOptionalControls(): void {
  document.getElementById("nmeng")!.remove();
  for (const id of ["continentcd", "nationcd"])
    document.getElementById(id)!.parentElement!.remove();
}

/** 입력 화면을 열기 전(2026-12-23 저장본): 단계 패널 없이 지원 분야와 로그인 칸만 있다. */
export function mountLotteBeforeEntry(): void {
  setHplacePage(lotteUrl);
  document.head.replaceChildren();
  document.body.innerHTML = `
    <select title="계열사 선택" id="compcdSel1"><option value="">선택</option><option value="1">합성계열사</option></select>
    <button type="button" name="btnApplyForm">지원서 작성</button>
    <input type="text" id="userName" name="userName" title="이름" placeholder="이름을 입력해주세요.">`;
}

/** 금지 버튼(임시저장·미리보기·제출) 클릭 수를 센다. */
export function countForbiddenClicks(): () => number {
  let clicks = 0;
  for (const button of document.querySelectorAll("button.forbidden"))
    button.addEventListener("click", () => clicks++);
  return () => clicks;
}

/** 사이트 jQuery 동작 대신 선택 칸의 목록 클릭을 합성 스크립트로 흉내 낸다. */
export function wireCustomSelects(root: ParentNode): void {
  for (const group of root.querySelectorAll(".select-custom-group")) {
    const native = group.querySelector("select")!;
    const trigger =
      group.querySelector<HTMLButtonElement>('[role="combobox"]')!;
    trigger.addEventListener("click", () =>
      trigger.setAttribute(
        "aria-expanded",
        String(trigger.getAttribute("aria-expanded") !== "true"),
      ),
    );
    for (const option of group.querySelectorAll('[role="option"]'))
      option.addEventListener("click", () => {
        const label = option.textContent!.trim();
        native.selectedIndex = [...native.options].findIndex(
          (o) => o.textContent!.trim() === label,
        );
        trigger.textContent = label;
        for (const o of group.querySelectorAll('[role="option"]'))
          o.classList.toggle("custom-opt--selected", o === option);
        trigger.setAttribute("aria-expanded", "false");
        native.dispatchEvent(new Event("change", { bubbles: true }));
      });
  }
}

export function showLotteHistoryStep(): void {
  const personal = document.getElementById("step1")!;
  const history = document.getElementById("step2")!;
  personal.classList.remove("on");
  personal.style.display = "none";
  history.classList.add("on");
  history.style.display = "";
}

export function lottePersonalProfile(): Profile {
  const profile = createEmptyProfile();
  Object.assign(profile.personal, {
    englishFamilyName: "Tester",
    englishGivenName: "Synth",
    nationality: "대한민국",
  });
  Object.assign(profile.contact, {
    postalCode: "63309",
    addressLine1: "제주특별자치도 제주시 첨단로 242 (영평동)",
    addressLine2: "101호",
    addressVerified: "true",
  });
  Object.assign(profile.veteran, { veteranStatus: "비대상" });
  Object.assign(profile.disability, { disabilityStatus: "비대상" });
  Object.assign(profile.military, {
    militaryStatus: "군필",
    militaryType: "현역병",
    militaryBranch: "육군",
    militarySpecialty: "보병",
    militaryRank: "병장",
    serviceStartDate: "2015-03-02",
    serviceEndDate: "2016-12-01",
  });
  return profile;
}

const sampleFields = new Map(
  (sample as FieldsAnalyzeResponse).fields.map((field) => [
    `lotte.personal.${field.candidateId}`,
    field,
  ]),
);

/** 실제 백엔드 응답 표본(`__fixtures__/personal-fields-response.json`)을 요청 후보에 맞춘다. */
export function lotteAnalysis(
  request: FieldsAnalyzeRequest,
): FieldsAnalyzeResponse {
  return {
    snapshotId: request.snapshotId,
    mode: "ADAPTER",
    analysisStatus: "COMPLETE",
    fields: request.sections
      .flatMap((section) => section.fields)
      .flatMap((field): FieldAnalysis[] => {
        const analysis = sampleFields.get(field.domName ?? "");
        return analysis
          ? [{ ...analysis, candidateId: field.candidateId }]
          : [];
      }),
  };
}

/** 지금 화면에서 이름으로 찾은 칸 하나와 그 분석 응답. */
export function analyzedField(
  domName: string,
  analyze: typeof lotteAnalysis,
): { handle: FieldCandidateHandle; analysis: MatchedFieldAnalysis } {
  const snapshot = collectFieldsSnapshot(document);
  const candidate = snapshot.request.sections
    .flatMap((section) => section.fields)
    .find((f) => f.domName === domName);
  if (!candidate) throw new Error(`not collected: ${domName}`);
  const lookup = snapshot.registry.lookupField(candidate.candidateId);
  if (!("handle" in lookup)) throw new Error(`no handle: ${domName}`);
  const analysis = analyze(snapshot.request).fields.find(
    (f) => f.candidateId === candidate.candidateId,
  ) as MatchedFieldAnalysis;
  return { handle: lookup.handle, analysis };
}
