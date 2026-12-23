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
    <div class="form-reset"><button type="button" class="btn" name="addBtn"><span class="text">추가</span><span class="hide-txt">추가</span></button><button type="button" class="btn">삭제</button></div>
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
    <div class="form-reset"><button type="button" class="btn" name="addBtn"><span class="text">추가</span><span class="hide-txt">추가</span></button></div>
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
      <button type="button" class="add-form-btn" name="enableBtn"><span class="text">추가</span><span class="hide-txt">${title} 항목 추가</span></button>
      <button type="button" class="del-form-btn">전체 삭제</button>
      ${row}
    </div>
  </div>`;

const universityRow = `
  <fieldset class="form-field-body" name="univ">
    <div class="form-reset"><button type="button" class="btn" name="addBtn"><span class="text">추가</span><span class="hide-txt">추가</span></button></div>
    <input id="radioButton203" name="univ-region" type="radio" checked><label for="radioButton203">국내</label>
    <input id="radioButton204" name="univ-region" type="radio"><label for="radioButton204">해외</label>
    <div class="ui-radio-tab-container">
      <div class="ui-radio-content" name="univDomastic">
        <input name="schinfoid" type="hidden">
        <input name="schnmfull" type="text" readonly>
        <button type="button" class="bttn type09 style02">학교명 검색하기</button>
        <input name="majorid" type="hidden">
        <input name="majornmfull" type="text" readonly>
        <input name="majornmfull2" type="text" readonly>
      </div>
      <div class="ui-radio-content" name="univOversea">
        <input name="schnmfull" type="text" readonly>
        <button type="button" class="bttn type09 style02">학교명 검색하기</button>
      </div>
    </div>
    <div class="form-group" name="univCommon1">
      <div name="entyyyymm"><input type="text" maxlength="6"></div>
      ${customSelectHtml("univenttypecdsel", [["입학여부", "입학여부"], ["1", "입학"], ["2", "편입"]], undefined, "enttypecd")}
      <div name="gradyyyymm"><input type="text" maxlength="6"></div>
      ${customSelectHtml("univgradtypecdsel", [["졸업여부", "졸업여부"], ["10", "졸업예정"], ["20", "졸업"], ["30", "수료"], ["40", "편입"]], undefined, "gradtypecd")}
    </div>
    <div class="form-group" name="univCommon2">
      <input name="creditavgpoint" type="text" maxlength="5">
      ${customSelectHtml("univfullpointsel", [["", "기준만점"], ["4.0", "4.0 만점"], ["4.5", "4.5 만점"], ["100", "100 만점"]]).replace("</select>", '</select><input name="creditfullpoint" type="text" maxlength="5">')}
    </div>
    <input name="finishpoint" type="text" maxlength="5">
    <input name="gradepoint" type="text" maxlength="5">
  </fieldset>`;

/** 국내·해외 라디오. 사이트는 국내를 처음부터 골라 둔다. */
const regionRadios = (name: string) => `
    <input id="${name}-1" name="${name}" type="radio" checked><label for="${name}-1">국내</label>
    <input id="${name}-2" name="${name}" type="radio"><label for="${name}-2">해외</label>`;

const finalEducationRow = `
  <fieldset class="form-field-body">
    ${customSelectHtml("edulvlcd", [["", "최종학력을 선택해 주세요."], ["30", "학사"], ["40", "석사"], ["50", "박사"]]).replace('<div class="select-custom-group', '<div id="edulvl" class="select-custom-group')}
  </fieldset>`;

const regions = [
  "서울특별시", "부산광역시", "대구광역시", "인천광역시", "광주광역시", "대전광역시", "울산광역시", "강원도", "경기도",
  "경상남도", "경상북도", "전라남도", "전라북도", "제주특별자치도", "충청남도", "충청북도", "세종특별자치시",
];

/** 고등학교 행. 해외 영역에도 학교명·졸업년월 칸이 있어 국내 영역 안에서만 찾아야 한다. */
const highSchoolRow = `
  <fieldset class="form-field-body">
    ${regionRadios("hs-region")}
    <div class="ui-radio-content" name="hsDomastic">
      <input name="schinfoid" type="hidden">
      <input name="schnmfull" type="text" readonly>
      <button type="button" class="bttn type09 style02">학교명 검색하기</button>
      <div name="gradyyyymm"><input type="text" maxlength="6"></div>
      ${customSelectHtml("hslocationsel", [["소재지", "소재지"], ...regions.map((region, i): [string, string] => [`${i + 1}`.padStart(2, "0"), region])], undefined, "location")}
    </div>
    <div class="ui-radio-content" name="hsOversea">
      <input name="schnmfull" type="text">
      <div name="gradyyyymm"><input type="text" maxlength="6"></div>
    </div>
  </fieldset>`;

const domesticSchool = (area: string) => `
    <div class="ui-radio-content" name="${area}">
      <input name="schinfoid" type="hidden">
      <input name="schnmfull" type="text" readonly>
      <button type="button" class="bttn type09 style02">학교명 검색하기</button>
      <input name="majorid" type="hidden">
      <input name="majornmfull" type="text" readonly>
    </div>`;

/** 전문대학·대학원 행의 재학기간·학점 묶음(`<prefix>Common1~3`). */
const degreeGroups = (prefix: string) => `
    <div class="form-group" name="${prefix}Common1">
      <div name="entyyyymm"><input type="text" maxlength="6"></div>
      ${customSelectHtml(`${prefix}enttypecdsel`, [["입학여부", "입학여부"], ["1", "입학"], ["2", "편입"]], undefined, "enttypecd")}
      <div name="gradyyyymm"><input type="text" maxlength="6"></div>
      ${customSelectHtml(`${prefix}gradtypecdsel`, [["졸업여부", "졸업여부"], ["10", "졸업예정"], ["20", "졸업"], ["30", "수료"], ["40", "편입"]], undefined, "gradtypecd")}
    </div>
    <div class="form-group" name="${prefix}Common2">
      <input name="creditavgpoint" type="text" maxlength="5">
      ${customSelectHtml(`${prefix}fullpointsel`, [["", "기준만점"], ["4.0", "4.0 만점"], ["4.3", "4.3 만점"], ["4.5", "4.5 만점"], ["5.0", "5.0 만점"], ["100", "100 만점"], ["etc", "직접입력"]])}
    </div>
    <div class="form-group" name="${prefix}Common3">
      <input name="finishpoint" type="text" maxlength="5">
      <input name="gradepoint" type="text" maxlength="5">
    </div>`;

const collegeRow = `
  <fieldset class="form-field-body">
    <input id="collageEnable" name="collageEnable" type="checkbox"><label for="collageEnable">해당없음</label>
    ${regionRadios("col-region")}
    ${domesticSchool("colDomastic")}
    ${degreeGroups("col")}
  </fieldset>`;

/**
 * 사이트의 전문대학 "해당없음": 켜진 동안 칸과 버튼을 숨기고, 지원서를 열 때 최종학력이
 * 전문학사가 아니면 스스로 켠다(2026-12-23 저장본 확인).
 */
function wireNoCollege(): void {
  const box = document.querySelector<HTMLInputElement>("#collageEnable")!;
  box.addEventListener("click", () => {
    for (const part of box.closest("fieldset")!.querySelectorAll<HTMLElement>("div.form-group, button"))
      part.style.display = box.checked ? "none" : "";
  });
  box.click();
}

const graduateRow = (prefix: "ms" | "dr") => `
  <fieldset class="form-field-body" name="${prefix}">
    ${regionRadios(`${prefix}-region`)}
    ${domesticSchool(`${prefix}Domastic`)}
    ${degreeGroups(prefix)}
    <div class="form-group" name="${prefix}Common4"><input name="thesistitle" type="text" maxlength="100"></div>
    <div class="form-group" name="${prefix}Common5"><textarea name="thesissummary" maxlength="1000"></textarea></div>
  </fieldset>`;

const schoolPopup = (type: string, majors: boolean) => `
  <div class="popup-container large style02 type02 ui-popup-findschool-${type}" style="display: none;">
    <input type="text" title="학교명 검색"><button type="button" class="search-btn">검색하기</button>
    <ul class="result-list" name="resultSchool"></ul>
    ${majors ? '<ul class="result-list" name="resultMajor"></ul>' : ""}
    <div class="bttn-groups"><button type="button">취소</button><button type="button">추가하기</button></div>
  </div>`;

/** 합성 학교·전공 목록. 학교 검색은 글자를 포함하는 학교를 모두 보여 준다. */
const universities: Record<string, string[]> = {
  합성대학교: ["합성학과", "합성공학과"],
  "합성대학교 분교": ["합성학과"],
  다른대학교: ["다른학과"],
};

/** 묶음마다 다른 학교 검색 창(화면 측정): 창 이름, 검색 버튼이 있는 국내 영역, 합성 목록. 고등학교는 전공 목록이 없다. */
const schoolSearches = [
  { type: "typ01", area: "hsDomastic", schools: { 합성고등학교: [] } as Record<string, string[]> },
  { type: "typ02", area: "colDomastic", schools: { 합성전문대학: ["합성기술과"] } as Record<string, string[]> },
  { type: "typ05", area: "univDomastic", schools: universities },
  { type: "typ08", area: "msDomastic", schools: universities },
  { type: "typ11", area: "drDomastic", schools: universities },
];

const listItems = (names: string[]) =>
  names
    .map((name) => `<li class="list"><button class="btn" type="button">${name}<span class="hide-txt"></span></button></li>`)
    .join("");

/** 결과가 없으면 사이트는 목록에 안내 줄 하나를 넣는다. */
const noResult = '<li class="no-result">검색 결과가 없습니다.</li>';

/** 검색 한 번: 검색어, 창을 닫은 버튼, 검색 버튼부터 창이 닫힐 때까지 걸린 시간. */
export interface SchoolSearchLog {
  query: string;
  closedBy?: string;
  ms?: number;
}

/** 사이트의 학교 검색 창 동작: 검색 버튼을 연 행의 국내 영역에 "추가하기"가 고른 학교·전공을 쓴다. */
function wireSchoolSearch(): () => SchoolSearchLog[] {
  const log: SchoolSearchLog[] = [];
  for (const { type, area, schools } of schoolSearches) {
    const popup = document.querySelector<HTMLElement>(`.ui-popup-findschool-${type}`)!;
    const schoolList = popup.querySelector('ul[name="resultSchool"]')!;
    const majorList = popup.querySelector('ul[name="resultMajor"]');
    let target: Element | undefined;
    let school = "";
    let major = "";
    let search: { entry: SchoolSearchLog; at: number } | undefined;
    const close = (by: string) => {
      popup.style.display = "none";
      schoolList.innerHTML = "";
      if (majorList) majorList.innerHTML = "";
      if (search) Object.assign(search.entry, { closedBy: by, ms: performance.now() - search.at });
      search = undefined;
    };
    document.addEventListener("click", (event) => {
      const button = (event.target as Element).closest("button");
      if (!button) return;
      if (button.matches(`[name="${area}"] button.bttn`)) {
        target = button.closest("fieldset")!;
        school = major = "";
        popup.style.display = "block";
      } else if (!popup.contains(button)) return;
      else if (button.matches(".search-btn")) {
        const query = popup.querySelector("input")!.value;
        const entry = { query };
        log.push(entry);
        search = { entry, at: performance.now() };
        const found = Object.keys(schools).filter((name) => name.includes(query));
        schoolList.innerHTML = found.length ? listItems(found) : noResult;
      } else if (schoolList.contains(button)) {
        for (const b of schoolList.querySelectorAll("button")) b.classList.toggle("on", b === button);
        school = button.textContent!;
        major = "";
        if (majorList) majorList.innerHTML = listItems(schools[school]);
      } else if (majorList?.contains(button)) {
        for (const b of majorList.querySelectorAll("button")) b.classList.toggle("on", b === button);
        major = button.textContent!;
      } else if (button.textContent === "추가하기") {
        const domestic = target!.querySelector(`[name="${area}"]`)!;
        domestic.querySelector<HTMLInputElement>('input[name="schnmfull"]')!.value = school;
        const majorInput = domestic.querySelector<HTMLInputElement>('input[name="majornmfull"]');
        if (majorInput) majorInput.value = major;
        close("추가하기");
      } else if (button.textContent === "취소") close("취소");
    });
  }
  return () => log;
}

const languageRow = `
  <fieldset class="form-field-body" name="languageField">
    <div class="form-reset"><button type="button" class="btn ui-refresh">초기화</button><button type="button" class="btn" name="addBtn"><span class="text">추가</span><span class="hide-txt">추가</span></button></div>
    <input name="examcd" type="hidden">
    <input name="langType" type="text" readonly>
    <input name="testNm" type="text" readonly>
    <button type="button" class="bttn type09 style02">공인시험 검색하기</button>
    <input name="scoreVal" type="text" readonly>
    <input name="examDate" type="text" readonly maxlength="8">
  </fieldset>`;

const languagePopup = `
  <div class="popup-container medium02 style02" style="display: none;">
    <div class="columns" id="langColumns">
      ${customSelectHtml("langTypeSel", [["언어선택", "언어선택"], ["10", "영어"], ["30", "독일어"], ["20", "일본어"]])}
      <div id="testSlot">${customSelectHtml("testId2", [["시험명 선택", "시험명 선택"]])}</div>
      <button type="button" id="ybmshow" style="display: none;">성적조회</button>
    </div>
    <input type="hidden" id="langpointidpopup">
    <div id="langscore-group1"><input type="text" id="score1" readonly></div>
    <div id="langscore-group2" style="display: none;"><div id="scoreSlot">${customSelectHtml("score2Sel", [["점수등급", "점수·등급을 선택하세요."]])}</div></div>
    <div id="langdate-group"><input type="text" id="scoreDate" readonly maxlength="8"></div>
    <div class="bttn-groups"><button type="button">취소</button><button type="button">추가하기</button></div>
  </div>`;

/**
 * 합성 언어·시험 목록. 등급 시험은 점수를 선택 칸으로, 외부 시험은 성적조회 버튼을 보인다.
 * "no-list"는 등급 칸은 보이지만 등급 목록이 끝내 오지 않는 시험이다. OPIc과 IELTS의 등급
 * 표기는 사이트 응답과 같다(2026-12-23 저장본).
 */
const languageTests: Record<string, Record<string, "text" | string[] | "external" | "no-list">> = {
  영어: {
    합성시험A: "text",
    합성말하기: ["Lv1", "Lv2"],
    합성외부시험: "external",
    OPIc: [
      "AL(Advanced Low)",
      "IH(Intermediate High)",
      "IM3(Intermediate Mid 3)",
      "IM2(Intermediate Mid 2)",
      "IM1(Intermediate Mid 1)",
      "IL(Intermediate Low)",
    ],
    IELTS: ["Overall 7.5", "Overall 7.0", "Overall 6.5"],
    합성중복등급: ["IH(Intermediate High)", "IH (Intermediate High)", "Intermediate High"],
    합성무응답시험: "no-list",
  },
  독일어: {},
  일본어: { 합성시험A: "text", 합성시험B: "text" },
};

/** 사이트의 어학 검색 창 동작: 언어가 시험명 목록을, 시험이 점수 칸 종류를 정한다. */
function wireLanguageSearch(): void {
  const popup = document.querySelector<HTMLElement>("#langTypeSel")!.closest<HTMLElement>(".popup-container")!;
  const score1 = popup.querySelector<HTMLInputElement>("#score1")!;
  const scoreCode = popup.querySelector<HTMLInputElement>("#langpointidpopup")!;
  // 사이트처럼 점수 변경 처리 뒤 비동기로 점수 코드를 채운다. 0~990만 받는다.
  score1.addEventListener("change", () => {
    scoreCode.value = "";
    const accepted = Number(score1.value) <= 990;
    setTimeout(() => { if (accepted) scoreCode.value = "P1"; }, 30);
  });
  const date = popup.querySelector<HTMLInputElement>("#scoreDate")!;
  const show = (id: string, on: boolean) => {
    popup.querySelector<HTMLElement>(`#${id}`)!.style.display = on ? "" : "none";
  };
  const slot = (id: string, html: string) => {
    const element = popup.querySelector<HTMLElement>(`#${id}`)!;
    element.innerHTML = html;
    wireCustomSelects(element);
  };
  const label = (id: string) => {
    const select = popup.querySelector<HTMLSelectElement>(`#${id}`)!;
    return select.options[select.selectedIndex].textContent!;
  };
  let target: Element | undefined;
  const reset = () => {
    popup.style.display = "none";
    score1.value = date.value = scoreCode.value = "";
    score1.readOnly = date.readOnly = true;
  };
  popup.addEventListener("change", (event) => {
    const id = (event.target as Element).id;
    if (id === "langTypeSel") {
      const tests = Object.keys(languageTests[label(id)] ?? {});
      slot("testSlot", customSelectHtml("testId2", [["시험명 선택", "시험명 선택"], ...tests.map((t, i): [string, string] => [`${i + 1}`, t])]));
      date.readOnly = false;
    } else if (id === "testId2") {
      const kind = languageTests[label("langTypeSel")][label(id)];
      show("ybmshow", kind === "external");
      const graded = Array.isArray(kind) || kind === "no-list";
      show("langscore-group1", !graded);
      show("langscore-group2", graded);
      score1.readOnly = graded;
      // 사이트처럼 등급 칸을 먼저 보이고 목록은 응답이 온 뒤에 바꾼다. 그 전에는 앞 시험의 목록이 남아 있다.
      if (Array.isArray(kind))
        setTimeout(() => slot("scoreSlot", customSelectHtml("score2Sel", kind.map((s, i): [string, string] => [`${i + 1}`, s]))), 30);
    }
  });
  document.addEventListener("click", (event) => {
    const button = (event.target as Element).closest("button");
    if (!button) return;
    if (button.matches('fieldset[name="languageField"] button.bttn')) {
      target = button.closest("fieldset")!;
      popup.style.display = "block";
    } else if (popup.contains(button) && button.textContent === "취소") reset();
    else if (popup.contains(button) && button.textContent === "추가하기") {
      // 사이트(setLangResult)처럼 글자 점수는 점수 코드가 채워져야 받아들인다. 아니면 창이 열린 채로 남는다.
      if (popup.querySelector<HTMLElement>("#langscore-group1")!.style.display !== "none" && !scoreCode.value) return;
      const grade = popup.querySelector<HTMLElement>("#langscore-group2")!.style.display === "none" ? score1.value : label("score2Sel");
      const set = (name: string, value: string) => {
        target!.querySelector<HTMLInputElement>(`input[name="${name}"]`)!.value = value;
      };
      // 사이트는 고른 언어 option의 이름(text)을 행에 넣는다(2026-12-16 실화면 스크립트 확인).
      set("langType", label("langTypeSel"));
      set("testNm", label("testId2"));
      set("scoreVal", grade);
      set("examDate", date.value);
      reset();
    }
  });
}

const certificateRow = `
  <fieldset class="form-field-body" name="licenseField">
    <input name="licensecd" type="hidden">
    <div class="form-reset"><button type="button" class="btn ui-refresh">초기화</button><button type="button" class="btn" name="addBtn"><span class="text">추가</span><span class="hide-txt">추가</span></button></div>
    <input name="licensename" type="text" readonly>
    <button type="button" class="bttn type09 style02">자격증명 검색하기</button>
    <input name="licenseorgid" type="hidden">
    <input name="licenseorgnm" type="text" readonly>
    <input name="licensedate" type="text" maxlength="8">
    <input name="input_licenseno" type="text" maxlength="20">
  </fieldset>`;

const certificatePopup = `
  <div class="popup-container large style02 type02 ui-popup-find-certificate" style="display: none;">
    <input type="text" name="licensenm"><button type="button" class="search-btn">검색하기</button>
    <ul class="result-list"></ul>
    <ul class="result-list"></ul>
    <div class="bttn-groups"><button type="button">취소</button><button type="button">추가하기</button></div>
  </div>`;

/** 합성 자격·발행기관 목록. 둘째 자격은 발행기관이 둘이다. */
const certificates: Record<string, string[]> = {
  합성기사: ["합성공단"],
  합성산업기사: ["합성공단", "다른공단"],
  // 사이트 목록은 자격을 "이름(약어)", 발행기관을 "현재 이름(옛 이름, 옛 이름)"으로 적는다.
  "합성개발자(SYND)": ["합성진흥원(옛합성원, 구합성원)"],
};

/** 사이트의 자격 검색 창 동작: 자격과 발행기관을 모두 골라야 "추가하기"가 행을 채운다. */
function wireCertificateSearch(): void {
  const popup = document.querySelector<HTMLElement>(".ui-popup-find-certificate")!;
  const [names, issuers] = popup.querySelectorAll("ul");
  let target: Element | undefined;
  let name = "";
  let issuer = "";
  const close = () => {
    popup.style.display = "none";
    names.innerHTML = issuers.innerHTML = "";
  };
  document.addEventListener("click", (event) => {
    const button = (event.target as Element).closest("button");
    if (!button) return;
    if (button.matches('fieldset[name="licenseField"] button.bttn')) {
      target = button.closest("fieldset")!;
      name = issuer = "";
      popup.style.display = "block";
    } else if (!popup.contains(button)) return;
    else if (button.matches(".search-btn")) {
      const query = popup.querySelector("input")!.value;
      names.innerHTML = listItems(Object.keys(certificates).filter((n) => n.includes(query)));
    } else if (names.contains(button)) {
      for (const b of names.querySelectorAll("button")) b.classList.toggle("on", b === button);
      name = button.textContent!;
      issuer = "";
      issuers.innerHTML = listItems(certificates[name]);
    } else if (issuers.contains(button)) {
      for (const b of issuers.querySelectorAll("button")) b.classList.toggle("on", b === button);
      issuer = button.textContent!;
    } else if (button.textContent === "추가하기" && name && issuer) {
      target!.querySelector<HTMLInputElement>('input[name="licensename"]')!.value = name;
      target!.querySelector<HTMLInputElement>('input[name="licenseorgnm"]')!.value = issuer;
      // 사이트는 자격을 넣으며 그 행의 취득일자와 등록번호를 지운다(2026-12-23 저장본 확인).
      for (const field of ["licensedate", "input_licenseno"])
        target!.querySelector<HTMLInputElement>(`input[name="${field}"]`)!.value = "";
      close();
    } else if (button.textContent === "취소") close();
  });
}

/**
 * 사이트가 행을 더할 때(`addCont`, 2026-12-23 저장본) 바꾸는 것: 어학 칸과 자격명·발행기관만 읽기 전용으로
 * 두고 나머지 글자 칸은 읽기 전용을 푼다. 국내·해외 라디오에는 행마다 새 이름과 id를 준다.
 */
function asAddedRow(row: Element, suffix: string): void {
  for (const input of row.querySelectorAll<HTMLInputElement | HTMLTextAreaElement>('input[type="text"], textarea'))
    input.readOnly =
      row.getAttribute("name") === "languageField" ||
      ["licensename", "licenseorgnm"].includes(input.name);
  for (const radio of row.querySelectorAll<HTMLInputElement>('input[type="radio"]')) {
    row.querySelector(`label[for="${radio.id}"]`)!.setAttribute("for", radio.id + suffix);
    radio.id += suffix;
    radio.name += suffix;
  }
}

/**
 * 실화면(2026-12-14·15 측정) 이력사항 단계의 학력·어학·자격·경력·프로젝트 골격. 값과 문구는 합성이다.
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
      <div class="ui-form-section eduInfo">
        <div class="form-field none-bd"><h3 class="form-tit">최종학력</h3>${finalEducationRow}</div>
        <div class="form-field ancestor"><h3 class="form-tit">고등학교</h3>${highSchoolRow}</div>
        <div class="form-field" name="collage"><h3 class="form-tit">전문대학</h3>${collegeRow}</div>
        <div class="form-field" name="univ"><h3 class="form-tit">대학교</h3>${universityRow}</div>
        <div class="form-field" name="ms-group"><h3 class="form-tit">대학원(석사)</h3>${graduateRow("ms")}</div>
        <div class="form-field" name="dr-group"><h3 class="form-tit">대학원(박사)</h3>${graduateRow("dr")}</div>
      </div>
      <div class="ui-form-section langInfo">
        <div class="form-field" name="lang"><h3 class="form-tit">어학(외국어)</h3>${languageRow}</div>
      </div>
      <div class="ui-form-section qualInfo">
        <div class="form-field" name="license"><h3 class="form-tit">자격사항</h3>${certificateRow}</div>
      </div>
      ${rowSection("careerInfo", "경력사항", careerRow)}
      ${rowSection("projectInfo", "프로젝트", projectRow)}
    </div>
    <div class="ui-content step3" id="step3" style="display:none"></div>
    <div class="quick-menu">
      <button type="button" class="forbidden">임시저장</button>
      <button type="button" class="forbidden">제출하기</button>
    </div>
    ${schoolSearches.map(({ type }) => schoolPopup(type, type !== "typ01")).join("")}
    ${certificatePopup}
    ${languagePopup}`;
  const template = new Map(
    [...document.querySelectorAll("fieldset.form-field-body[name]")].map((row) => [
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
      const holder = document.createElement("div");
      holder.innerHTML = template.get(name)!;
      const added = holder.firstElementChild as HTMLElement;
      asAddedRow(added, `i${rows.length}1`);
      rows[rows.length - 1].after(added);
      added.style.display = "block";
      wireCustomSelects(added);
      wireAdd(added);
    });
  for (const row of document.querySelectorAll("fieldset.form-field-body"))
    if (row.querySelector('button[name="addBtn"]')) wireAdd(row);
  for (const section of document.querySelectorAll(".ui-form-section")) {
    const enable = section.querySelector<HTMLButtonElement>(
      'button[name="enableBtn"]',
    );
    const row = section.querySelector<HTMLElement>("fieldset.form-field-body")!;
    enable?.addEventListener("click", () => {
      addClicks.push(`${row.getAttribute("name")}.enable`);
      enable.style.display = "none";
      row.style.display = "block";
    });
  }
  wireCustomSelects(document.body);
  wireNoCollege();
  const schoolSearchLog = wireSchoolSearch();
  wireCertificateSearch();
  wireLanguageSearch();
  return {
    addClicks: () => addClicks,
    schoolQueries: () => schoolSearchLog().map((search) => search.query),
    schoolSearches: schoolSearchLog,
    forbiddenClicks: countForbiddenClicks(),
  };
}

/** 대학교 두 개: 첫째는 학교·전공이 목록에 있고, 둘째는 전공이 목록에 없다. */
export function lotteUniversityProfile(): Profile {
  const profile = createEmptyProfile();
  profile.education = [
    {
      id: "university-1",
      sectionId: "university",
      values: {
        schoolType: "대학교",
        schoolName: "합성대학교",
        majorName: "합성학과",
        startDate: "2015-03-02",
        endDate: "2019-02-20",
        transferStatus: "비해당",
        completionStatus: "졸업",
        gpaScore: "3.8",
        gpaScale: "4.50",
        totalCredits: "130",
      },
    },
    {
      id: "university-2",
      sectionId: "university",
      values: {
        schoolType: "대학교",
        schoolName: "다른대학교",
        majorName: "목록에없는학과",
        startDate: "2019-03",
        transferStatus: "해당",
        completionStatus: "졸업예정",
      },
    },
  ];
  return profile;
}

/**
 * 학력 전체: 고등학교, 전문대학 하나(대학교 섹션, 최종학력도 이 첫 항목에 있다), 대학교 하나,
 * 대학원 석사·박사 하나씩.
 */
export function lotteEducationProfile(): Profile {
  const profile = createEmptyProfile();
  const graduate = (degreeLevel: string, values: Record<string, string>) => ({
    degreeLevel,
    admissionType: "입학",
    completionStatus: "졸업",
    gpaScale: "4.5",
    ...values,
  });
  profile.education = [
    {
      id: "high-school-1",
      sectionId: "highSchool",
      values: { schoolName: "합성고등학교", endDate: "2015-02-10", schoolRegion: "region:seoul" },
    },
    {
      id: "university-1",
      sectionId: "university",
      values: {
        latestEducationType: "대학원(박사)",
        schoolType: "전문대학",
        schoolName: "합성전문대학",
        majorName: "합성기술과",
        startDate: "2015-03-02",
        endDate: "2017-02-20",
        transferStatus: "비해당",
        completionStatus: "졸업",
        gpaScore: "3.5",
        gpaScale: "4.50",
        totalCredits: "80",
      },
    },
    {
      id: "university-2",
      sectionId: "university",
      values: {
        schoolType: "대학교",
        schoolName: "합성대학교",
        majorName: "합성학과",
        startDate: "2017-03-02",
        endDate: "2019-02-20",
        transferStatus: "해당",
        completionStatus: "졸업",
        gpaScore: "3.8",
        gpaScale: "4.50",
        totalCredits: "130",
      },
    },
    {
      id: "graduate-1",
      sectionId: "graduateSchool",
      values: graduate("석사", {
        schoolName: "합성대학교",
        majorName: "합성공학과",
        startDate: "2019-03-02",
        endDate: "2021-02-20",
        gpaScore: "4.1",
        thesisTitle: "합성 석사 논문",
        thesisSummary: "합성 석사 논문 내용",
      }),
    },
    {
      id: "graduate-2",
      sectionId: "graduateSchool",
      values: graduate("박사", {
        schoolName: "다른대학교",
        majorName: "다른학과",
        startDate: "2021-03-02",
        endDate: "2025-08-20",
        gpaScore: "4.3",
        thesisTitle: "합성 박사 논문",
        thesisSummary: "합성 박사 논문 내용",
      }),
    },
  ];
  return profile;
}

/** 어학 세 개: 글자 점수 시험, 선택 점수 시험(일자 없는 취득일), 성적조회가 필요한 시험. */
export function lotteLanguageProfile(): Profile {
  const profile = createEmptyProfile();
  const entry = (n: number, values: Record<string, string>) => ({
    id: `language-${n}`,
    sectionId: "languageTest",
    values,
  });
  profile.languages = [
    entry(1, { language: "영어", testName: "합성시험A", grade: "900", acquisitionDate: "2024-01-02" }),
    entry(2, { language: "영어", testName: "합성말하기", grade: "Lv2", acquisitionDate: "2024-03" }),
    entry(3, { language: "영어", testName: "합성외부시험", grade: "700", acquisitionDate: "2024-05-06" }),
  ];
  return profile;
}

/** 자격 세 개: 발행기관이 하나, 발행기관이 둘(프로필은 그중 하나), 프로필 발행기관이 목록에 없음. */
export function lotteCertificateProfile(): Profile {
  const profile = createEmptyProfile();
  const entry = (n: number, values: Record<string, string>) => ({
    id: `certificate-${n}`,
    sectionId: "certificate",
    values,
  });
  profile.certifications = [
    entry(1, { name: "합성기사", issuer: "합성공단", acquisitionDate: "2020-05-01", registrationNo: "SYN-0001" }),
    entry(2, { name: "합성산업기사", issuer: "다른공단", acquisitionDate: "2021-06" }),
    entry(3, { name: "합성기사", issuer: "없는공단" }),
  ];
  return profile;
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
