import type {
  FieldAnalysis,
  FieldsAnalyzeRequest,
  FieldsAnalyzeResponse,
  ValueBinding,
} from "../../api/types";
import { createEmptyProfile, type Profile } from "../../../profile/model";
import { setHplacePage } from "../../workflow/test-utils/hplace.fixture";

export const samsungUrl = "https://www.samsungcareers.com/resume/modify";

export const searchableAddress = {
  address: "합성특별자치도 합성시 합성로 10 (합성동)",
  postalCode: "12345",
};

/** 숨은 select와 보이는 단추, 열면 생기는 목록. */
const selectHtml = (id: string, options: readonly string[], className = "") => `
  <div class="selectBox">
    <select id="${id}" class="${className}" require style="display: none">
      <option class="default" value=""></option>
      ${options.map((label, i) => `<option value="${i + 1}">${label}</option>`).join("")}
    </select>
    <span id="${id}-button" role="combobox" aria-expanded="false" aria-owns="${id}-menu"></span>
    <ul id="${id}-menu" role="listbox"></ul>
  </div>`;

const group = (label: string, body: string, attributes = "") =>
  `<div class="formGroup" ${attributes}><label class="label">${label}<span class="require">*</span></label>${body}</div>`;

/** 실제 화면(2027-01-01 저장본)의 기본인적사항 골격. 값은 합성이다. */
export function mountSamsungBasic(url = samsungUrl, step = "car_basic") {
  setHplacePage(url);
  document.body.innerHTML = `
    <div id="contents">
      ${group("지원자", '<input id="name" disabled value="합성이름">')}
      ${group("국문 (성/명)", '<input id="name2" require><input id="name1" require>')}
      ${group("영문 (성/명)", '<input id="ename2" maxlength="30" require><input id="ename1" maxlength="30" require>')}
      ${group("현재 상태", selectHtml("rsctypecd", ["기업체인력", "학생", "취업예정자"]))}
      ${group("장애 여부", selectHtml("disabilitycd", ["해당없음", "지체장애", "시각장애"]))}
      <div class="disability" style="display: none">${group("장애정도", selectHtml("disabilitygrdcd", ["심하지 않은 장애", "심한 장애"]))}</div>
      ${group("보훈구분", selectHtml("vetcd", ["해당없음", "순국선열"]))}
      <div class="vettgt" style="display: none">${group("보훈번호", '<input id="vetno" maxlength="20" require>')}</div>
      ${group(
        "주소",
        `<input type="radio" name="locale" id="locale1" value="K" checked><input type="radio" name="locale" id="locale2" value="F">
         <div class="inputWrap"><input id="zipcd1" disabled require></div>
         <div id="address"><div class="input"><input id="addr1" require><button id="addrSearchBtn">검색</button>
           <div id="addressWrap" style="display: none"></div></div></div>
         <div class="input"><input id="addr2" maxlength="100" require></div>`,
      )}
      ${group("휴대폰 번호", `${selectHtml("mptelcountry", ["대한민국 +82", "미국 +1"])}<input id="mptel" maxlength="20" require>`)}
      ${group("전화번호", `${selectHtml("telcountry", ["대한민국 +82", "미국 +1"])}<input id="tel" maxlength="20" require>`)}
      <button id="nextBtn" class="forbidden">학력사항</button>
    </div>
    <div id="sideNav">
      <ul id="remoteSideBar"><li class="current" data-target="${step}">기본인적사항</li></ul>
      <button name="saveTempBtn" class="forbidden">임시저장</button>
      <button class="previewForm forbidden">미리보기</button>
      <button class="forbidden">제출 검토하기</button>
    </div>`;
  let forbidden = 0;
  for (const button of document.querySelectorAll(".forbidden"))
    button.addEventListener("click", () => forbidden++);
  const saved = wireSelects();
  const searches = wireAddress();
  wireEnglishNames();
  return { forbiddenClicks: () => forbidden, saved, searches };
}

const byId = <T extends HTMLElement>(id: string) =>
  document.getElementById(id) as T;

/** 사이트는 목록의 항목을 마우스로 누를 때만 코드를 기억한다(`saved`). */
function wireSelects(
  root: ParentNode = document,
  saved: Record<string, string> = {},
): Record<string, string> {
  for (const native of root.querySelectorAll("select")) {
    const button = byId(`${native.id}-button`);
    const menu = byId(`${native.id}-menu`);
    const expand = (open: boolean) =>
      button.setAttribute("aria-expanded", String(open));
    button.addEventListener("click", () => {
      expand(button.getAttribute("aria-expanded") !== "true");
      menu.replaceChildren(
        ...[...native.options].map((option) => {
          const item = document.createElement("div");
          item.setAttribute("role", "option");
          item.textContent = option.textContent;
          let over = false;
          item.addEventListener("mouseover", () => (over = true));
          item.addEventListener("click", () => {
            if (!over) return;
            native.value = option.value;
            saved[native.id] = option.value;
            button.textContent = option.textContent!.replace(/^.*(?=\+)/, "");
            expand(false);
            native.dispatchEvent(new Event("selectmenuchange"));
            const extra = { disabilitycd: "disability", vetcd: "vettgt" }[
              native.id
            ];
            if (extra)
              document.querySelector<HTMLElement>(`.${extra}`)!.style.display =
                option.textContent === "해당없음" ? "none" : "";
          });
          return item;
        }),
      );
    });
  }
  return saved;
}

/**
 * 주소 칸이 바뀌면 검색하고, 고르지 않고 벗어나면 검색어를 지운다. 사이트의 jQuery는 focusout을
 * 직접 듣지 않고 blur를 받아 흉내 낸다.
 */
function wireAddress(): string[] {
  const searches: string[] = [];
  const address = byId<HTMLInputElement>("addr1");
  const results = byId("addressWrap");
  const { address: road, postalCode } = searchableAddress;
  let chosen = "";
  address.addEventListener("change", () => {
    searches.push(address.value);
    const found = road.startsWith(address.value);
    results.innerHTML = found
      ? [postalCode, "99999"]
          .map(
            (zip) =>
              `<button data-value="${road}" data-zip="${zip}">${zip} ${road}</button>`,
          )
          .join("")
      : "<div>존재하지 않는 주소입니다.</div>";
    results.style.display = "";
  });
  results.addEventListener("click", (event) => {
    const { zip, value } = (event.target as HTMLElement).dataset;
    byId<HTMLInputElement>("zipcd1").value = zip!;
    address.value = chosen = value!;
    address.disabled = true;
    results.style.display = "none";
  });
  results.addEventListener(
    "blur",
    () => {
      if (address.value !== chosen) address.value = "";
    },
    true,
  );
  return searches;
}

function wireEnglishNames(): void {
  for (const id of ["ename1", "ename2"])
    byId<HTMLInputElement>(id).addEventListener("change", (event) => {
      const input = event.target as HTMLInputElement;
      input.value =
        input.value.charAt(0).toUpperCase() +
        input.value.slice(1).toLowerCase();
    });
}

export function samsungProfile(): Profile {
  const profile = createEmptyProfile();
  Object.assign(profile.personal, {
    koreanFamilyName: "합",
    koreanGivenName: "성이름",
    englishFamilyName: "TESTER",
    englishGivenName: "Syn-th",
  });
  Object.assign(profile.contact, {
    phoneNumber: "01000000000",
    postalCode: searchableAddress.postalCode,
    addressLine1: searchableAddress.address,
    addressLine2: "101호",
  });
  profile.disability.disabilityStatus = "disability-status:not-eligible";
  profile.veteran.veteranStatus = "veteran-status:not-eligible";
  profile.careers = [
    {
      id: "career-1",
      sectionId: "career",
      values: { employmentStatus: "재직중" },
    },
  ];
  return profile;
}

const direct = (profileFieldKey: string): ValueBinding => ({
  type: "DIRECT",
  profileFieldKey,
});

/** 서버의 삼성 규칙(`SamsungCompanyFormPolicyFactory`)과 같은 연결. */
const bindings: Readonly<Record<string, ValueBinding>> = {
  familyName: direct("personal.personal.koreanFamilyName"),
  givenName: direct("personal.personal.koreanGivenName"),
  englishFamilyName: direct("personal.personal.englishFamilyName"),
  englishGivenName: direct("personal.personal.englishGivenName"),
  occupation: {
    type: "DERIVED",
    recipe: "CURRENT_OCCUPATION_STATUS",
    trueLabel: "기업체인력",
    falseLabel: "학생",
  },
  disability: {
    type: "LOOKUP",
    profileFieldKey: "disability.disability.disabilityType",
    optionMap: {
      비대상: "해당없음",
      지체장애: "지체장애",
      시각장애: "시각장애",
    },
  },
  disabilityGrade: {
    type: "LOOKUP",
    profileFieldKey: "disability.disability.disabilityGrade",
    optionMap: { 중증: "심한 장애", 경증: "심하지 않은 장애" },
  },
  veteran: {
    type: "LOOKUP",
    profileFieldKey: "veteran.veteran.veteranType",
    optionMap: { 비대상: "해당없음", 순국선열: "순국선열" },
  },
  veteranNumber: direct("veteran.veteran.veteranNumber"),
  postalCode: direct("contact.contact.postalCode"),
  address: direct("contact.contact.addressLine1"),
  addressDetail: direct("contact.contact.addressLine2"),
  phoneCountry: direct("contact.contact.phoneNumber"),
  phone: direct("contact.contact.phoneNumber"),
  finalEducation: {
    type: "LOOKUP",
    profileFieldKey: "education.university.latestEducationType",
    optionMap: { "대학(학사)": "학사", "대학원(석사)": "석사" },
  },
  highSchool: direct("education.highSchool.schoolName"),
  highSchoolGraduation: {
    type: "LOOKUP",
    profileFieldKey: "education.highSchool.completionStatus",
    optionMap: { 졸업: "졸업", "대입 검정고시": "검정고시" },
  },
  highSchoolStart: {
    type: "DERIVED",
    recipe: "YEAR_MONTH",
    profileFieldKey: "education.highSchool.startDate",
  },
  highSchoolEnd: {
    type: "DERIVED",
    recipe: "YEAR_MONTH",
    profileFieldKey: "education.highSchool.endDate",
  },
  detailMajor: direct("education.graduateSchool.researchField"),
  thesisTitle: direct("education.graduateSchool.thesisTitle"),
  militaryStatus: {
    type: "LOOKUP",
    profileFieldKey: "military.military.militaryStatus",
    optionMap: {
      군필: "복무완료/복무중",
      복무중: "복무완료/복무중",
      면제: "면제",
    },
  },
  dischargeType: {
    type: "LOOKUP",
    profileFieldKey: "military.military.dischargeType",
    optionMap: { 만기제대: "만기제대", 복무중: "군복무중" },
  },
  militaryBranch: {
    type: "LOOKUP",
    profileFieldKey: "military.military.militaryBranch",
    optionMap: { 육군: "육군", 해병대: "해병" },
  },
  militaryRank: {
    type: "LOOKUP",
    profileFieldKey: "military.military.militaryRank",
    optionMap: { 병장: "병장" },
  },
  serviceStart: direct("military.military.serviceStartDate"),
  serviceEnd: direct("military.military.serviceEndDate"),
  exemptionReason: direct("military.military.exemptionReason"),
};

export function samsungAnalysis(
  request: FieldsAnalyzeRequest,
): FieldsAnalyzeResponse {
  return {
    snapshotId: request.snapshotId,
    mode: "ADAPTER",
    analysisStatus: "COMPLETE",
    fields: request.sections
      .flatMap((section) => section.fields)
      .map(({ candidateId, domName }): FieldAnalysis => ({
        candidateId,
        matchType: "MATCH",
        valueBinding: bindings[domName!.replace(/^samsung\.\w+\./, "")],
        // 실제 서버는 주소와 우편번호, 장애와 보훈을 CONDITIONAL로 답한다.
        autofillPolicy: /address$|postalCode|disability|veteran/.test(domName!)
          ? "CONDITIONAL"
          : "ALLOWED",
        mappingStatus: "ADAPTER_VERIFIED",
        interactionStatus: "READY",
        writePlan: { command: "SET_TEXT" },
      })),
  };
}

const searchHtml = (name: string, attributes: string) => `
  <div class="full">
    <div class="input search"><input type="text" name="${name}" ${attributes} require><button class="searchHandlerOn">검색</button></div>
    <div class="dropSearchWrap" style="display: none"><button class="searchHandlerOff"></button>
      <input type="text" class="searchHandlerText"><div class="resultWrap2"></div><button class="searchEtc">기타검색</button></div>
  </div>`;

const schools = [
  "합성대",
  "합성대병설전문대",
  "서울합성고(서울)",
  "합성고(서울)",
  "합성고(부산)",
];
const searchable: Readonly<Record<string, readonly string[]>> = {
  schlcd: schools,
  majCd: ["경영학", "경영학(협상)", "컴퓨터공학", "없는계열학"],
  wpcd: ["(주)합성전자", "합성전자판매", "겹침상사", "겹침상사(주)"],
  flexamcd: ["OPIc", "OPIc(중국어)", "TOEIC", "TOEFL(IBT)", "TOEFL(PBT)"],
  qlfcd: ["합성관리사", "합성관리사 1급", "합성개발자(SYND)"],
  qlfgrdcd: ["2급", "기사2급"],
};

/** 사이트처럼 엔터를 쳐야 찾고, 결과를 눌러야 코드를 기억한다. 기타는 이름을 묻는 창을 연다. */
function wireSearches(root: ParentNode): void {
  for (const cell of root.querySelectorAll<HTMLElement>(
    ".full:has(.dropSearchWrap)",
  )) {
    const input = cell.querySelector<HTMLInputElement>("input")!;
    const panel = cell.querySelector<HTMLElement>(".dropSearchWrap")!;
    const box = cell.querySelector<HTMLInputElement>(".searchHandlerText")!;
    const results = cell.querySelector<HTMLElement>(".resultWrap2")!;
    const on = (selector: string, run: () => void) =>
      cell.querySelector(selector)!.addEventListener("click", run);
    const open = (shown: boolean) =>
      (panel.style.display = shown ? "" : "none");
    const list = (names: readonly string[], code: string) => {
      results.innerHTML = names.length
        ? `<ul>${names.map((name) => `<li><button data-value="${code}">${name}</button></li>`).join("")}</ul>`
        : '<p class="noData"></p>';
    };
    const choose = (name: string, code: string) => {
      input.value = name;
      input.dataset.value = code;
      input.dispatchEvent(new Event("change", { bubbles: true }));
      open(false);
    };
    on(".searchHandlerOn", () => open(true));
    on(".searchHandlerOff", () => open(false));
    on(".searchEtc", () => list(["도매무역업기타", "기타"], "other"));
    box.addEventListener("keyup", (event) => {
      if ((event as KeyboardEvent).key === "Enter")
        list(
          searchable[input.name].filter((name) => name.includes(box.value)),
          "c",
        );
    });
    results.addEventListener("click", (event) => {
      const { textContent, dataset } = event.target as HTMLElement;
      if (dataset.value !== "other") return choose(textContent!, "c");
      const dialog = document.createElement("div");
      dialog.className = "modalWrap";
      dialog.innerHTML =
        '<input type="text"><button class="btnSearch">확인</button>';
      document.body.append(dialog);
      dialog.querySelector("button")!.addEventListener("click", () => {
        choose(`[기타]${dialog.querySelector("input")!.value}`, "other");
        dialog.remove();
      });
    });
  }
}

/** 줄의 목록은 나중에 오고, 졸업구분은 목록이 온 뒤에 학력을 골라야 온다. */
function addEducationRow(saved: Record<string, string>, id: number): void {
  const row = document.createElement("tr");
  row.className = "formBox";
  const date = (name: string, months: string) =>
    `<div class="input"><input type="text" name="${name}" data-month="${months}" require></div>`;
  row.innerHTML = [
    `${id}`,
    selectHtml(
      `r${id}-degree`,
      ["박사", "석사", "학사", "전문학사"],
      "schlcarr",
    ),
    selectHtml(`r${id}-country`, [], "schllocctry"),
    searchHtml("schlcd", "disabled"),
    selectHtml(`r${id}-grad`, [], "grad"),
    selectHtml(`r${id}-group`, [], "majgrp"),
    searchHtml("majCd", "disabled"),
    date("term_start", "3 9"),
    date("term_end", "2 8"),
    selectHtml(`r${id}-type`, [], "adtype"),
  ]
    .map((cell) => `<td>${cell}</td>`)
    .join("");
  document.querySelector("#educationForm tbody")!.append(row);
  wireSelects(row, saved);
  wireSearches(row);
  const load = (name: string, labels: readonly string[]) =>
    row
      .querySelector(`.${name}`)!
      .append(...labels.map((label, i) => new Option(label, `${i + 1}`)));
  setTimeout(() => {
    load("schllocctry", ["대한민국(서울)", "대한민국(전남광주)"]);
    load("majgrp", ["상경", "전산/컴퓨터"]);
    load("adtype", ["주전공", "부전공", "복수전공"]);
    row
      .querySelector(".schlcarr")!
      .addEventListener("selectmenuchange", () =>
        load("grad", ["졸업 예정", "졸업", "수료", "중퇴"]),
      );
  }, 50);
}

/** 검정고시를 고르면 사이트가 재학기간을 잠그고 자격취득월을 묻는 창을 연다. */
function askPassMonth(): void {
  const graduation = byId<HTMLSelectElement>("grad");
  const dialog = byId("modalConfirmTemplate");
  const [start, end] = ["entym", "gradym"].map((id) =>
    byId<HTMLInputElement>(id),
  );
  graduation.addEventListener("selectmenuchange", () =>
    setTimeout(() => {
      if (graduation.selectedOptions[0].textContent !== "검정고시") return;
      start.disabled = end.disabled = true;
      end.style.display = "none";
      document.querySelector(".dateTermLabel")!.textContent = "자격취득월";
      byId("js-cofirm").innerHTML = '<input type="text" name="bDate">';
      dialog.style.display = "flex";
    }, 100),
  );
  byId("btnOK").addEventListener("click", () => {
    start.value = end.value =
      document.querySelector<HTMLInputElement>('[name="bDate"]')!.value;
    byId("js-cofirm").innerHTML = "";
    dialog.style.display = "none";
  });
}

/** 학력사항의 골격. 최종학력을 골라야 나머지 묶음이 보인다. */
export function mountSamsungEducation() {
  setHplacePage(samsungUrl);
  const graduation = ["졸업 예정", "졸업", "수료", "중퇴", "검정고시"];
  document.body.innerHTML = `
    <div id="contents">
      ${group("학력", selectHtml("education", ["박사", "석사", "학사", "고등학교"]))}
      <div class="degree" style="display: none">
        ${group("학교", searchHtml("schlcd", 'id="schl" readonly'))}
        ${group("졸업구분", selectHtml("grad", graduation))}
        ${group('<span class="dateTermLabel">재학기간</span>', '<input type="text" id="entym" require><input type="text" id="gradym" require>')}
        <div id="educationForm"><table><thead><tr>${["NO.", "학력", "학교소재국가", "학교명", "졸업구분", "전공계열", "전공명", "입학년월", "졸업년월", "학위구분"].map((name) => `<th>${name}</th>`).join("")}</tr></thead><tbody></tbody></table></div>
        <button id="addEducationBtn">학력 추가</button>
      </div>
      <div class="master" style="display: none">
        ${group("세부전공", '<input type="text" name="masconstnm" require>')}
        ${group("논문제목", '<input type="text" name="masthesis" require>')}
        ${group("전공 소개서", '<div class="full"><div class="fileWrap"><input type="file" id="attachedFile2" style="display: none" require><input type="text"></div></div>')}
      </div>
      <button id="nextBtn" class="forbidden">경력사항</button>
    </div>
    <ul id="remoteSideBar"><li class="current" data-target="car_schl">학력사항</li></ul>
    <div id="modalConfirmTemplate" style="display: none"><div id="js-cofirm"></div><button id="btnCancel" class="forbidden">취소</button><button id="btnOK">확인</button></div>`;
  let forbidden = 0;
  for (const button of document.querySelectorAll(".forbidden"))
    button.addEventListener("click", () => forbidden++);
  const saved = wireSelects();
  wireSearches(document);
  askPassMonth();
  const final = byId<HTMLSelectElement>("education");
  final.addEventListener("selectmenuchange", () => {
    const label = final.selectedOptions[0].textContent!;
    for (const [name, labels] of [
      ["degree", ["박사", "석사", "학사"]],
      ["master", ["박사", "석사"]],
    ] as const)
      document.querySelector<HTMLElement>(`.${name}`)!.style.display = (
        labels as readonly string[]
      ).includes(label)
        ? ""
        : "none";
  });
  let rows = 0;
  byId("addEducationBtn").addEventListener("click", () =>
    addEducationRow(saved, ++rows),
  );
  return { saved, forbiddenClicks: () => forbidden };
}

export function samsungEducationProfile(): Profile {
  const profile = createEmptyProfile();
  const period = { completionStatus: "졸업", schoolRegion: "region:seoul" };
  profile.education = [
    {
      id: "h",
      sectionId: "highSchool",
      values: {
        ...period,
        schoolName: "합성고등학교",
        startDate: "2012-03-02",
        endDate: "2015-02-10",
      },
    },
    {
      id: "u",
      sectionId: "university",
      values: {
        ...period,
        latestEducationType: "대학원(석사)",
        schoolType: "대학교",
        schoolName: "합성대학교",
        majorName: "경영학부",
        doubleMajorStatus: "있음",
        additionalMajorName: "컴퓨터공학과",
        minorStatus: "없음",
        startDate: "2015-03-02",
        endDate: "2019-02-20",
      },
    },
    {
      id: "g",
      sectionId: "graduateSchool",
      values: {
        ...period,
        degreeLevel: "석사",
        schoolName: "목록에없는대학원",
        majorName: "없는계열학과",
        researchField: "합성 연구",
        thesisTitle: "합성 논문",
        startDate: "2019-04-01",
        endDate: "2021-02-20",
      },
    },
  ];
  return profile;
}

/** 재직중을 고르면 사이트가 퇴사일에 이번 달을 넣고 잠그고, 아니면 비운다. */
function addCareerRow(saved: Record<string, string>, id: number): void {
  const row = document.createElement("tr");
  row.className = "formBox";
  const text = (name: string) =>
    `<input type="text" name="${name}" maxlength="40" require>`;
  row.innerHTML = [
    `${id}`,
    searchHtml("wpcd", "disabled"),
    selectHtml(`c${id}-inoffice`, ["예", "아니요"], "inoffice"),
    text("carrym1"),
    text("carrym2"),
    text("workareanm"),
    text("deptnm"),
    text("jobnm"),
    '<textarea name="carrdescs" maxlength="20" require></textarea>',
  ]
    .map((cell) => `<td>${cell}</td>`)
    .join("");
  document.querySelector("#careersForm tbody")!.append(row);
  wireSelects(row, saved);
  // 사이트는 선택 칸을 만든 뒤에 검색 창을 연결한다.
  setTimeout(() => wireSearches(row), 150);
  const status = row.querySelector<HTMLSelectElement>(".inoffice")!;
  const end = row.querySelector<HTMLInputElement>('[name="carrym2"]')!;
  status.addEventListener("selectmenuchange", () => {
    end.disabled = status.selectedOptions[0].textContent === "예";
    end.value = end.disabled ? "2027-01" : "";
  });
}

/** 경력사항의 골격. 병역사항을 골라야 나머지 병역 칸이 보인다. */
export function mountSamsungCareer() {
  setHplacePage(samsungUrl);
  const dates = ["milstartdt", "milenddt"]
    .map((id) => `<input type="text" id="${id}" require>`)
    .join("");
  document.body.innerHTML = `
    <div id="contents">
      ${group("병역사항", selectHtml("militaryDropdown", ["복무완료/복무중", "미필", "비대상", "면제"]))}
      <div class="served" style="display: none">
        ${group("병역구분", selectHtml("etscdDeropdown", ["군복무중", "만기제대"]))}
        ${group("군별구분", selectHtml("milcdDropdown", ["육군", "해병"]))}
        ${group("제대계급", selectHtml("rankcdDropdown", ["병장"]))}
        ${group("병역기간", dates)}
        ${group("주요활동사항", '<textarea id="milrmkArea" require></textarea>')}
      </div>
      <div class="exempt" style="display: none">
        ${group("면제사유", '<input type="text" id="milreason" require>')}
      </div>
      <div id="careersForm"><table><thead><tr>${["NO.", "근무처", "현재 근무여부", "입사일", "퇴사일", "소재지", "부서명", "직무", "경력 상세설명"].map((name) => `<th>${name}</th>`).join("")}</tr></thead><tbody></tbody></table></div>
      <button id="addCareersBtn">경력 추가</button>
      <button id="nextBtn" class="forbidden">외국어/자격사항</button>
    </div>
    <ul id="remoteSideBar"><li class="current" data-target="car_carr">경력사항</li></ul>`;
  let forbidden = 0;
  document
    .querySelector(".forbidden")!
    .addEventListener("click", () => forbidden++);
  const saved = wireSelects();
  const status = byId<HTMLSelectElement>("militaryDropdown");
  status.addEventListener("selectmenuchange", () => {
    const label = status.selectedOptions[0].textContent;
    for (const [name, shown] of [
      ["served", "복무완료/복무중"],
      ["exempt", "면제"],
    ])
      document.querySelector<HTMLElement>(`.${name}`)!.style.display =
        label === shown ? "" : "none";
  });
  let rows = 0;
  byId("addCareersBtn").addEventListener("click", () =>
    addCareerRow(saved, ++rows),
  );
  return { saved, forbiddenClicks: () => forbidden };
}

export function samsungCareerProfile(): Profile {
  const profile = createEmptyProfile();
  Object.assign(profile.military, {
    militaryStatus: "military-status:served",
    militaryBranch: "military-branch:marine-corps",
    militaryRank: "military-rank:byeongjang",
    serviceStartDate: "2018-03-05",
    serviceEndDate: "2019-10-04",
    dischargeType: "만기전역",
  });
  profile.careers = [
    {
      id: "c1",
      sectionId: "career",
      values: {
        companyName: "주식회사 합성전자",
        employmentStatus: "퇴직",
        startDate: "2020-01-02",
        endDate: "2021-02-03",
        department: "합성팀",
        position: "사원",
        responsibilities: "합성 업무",
      },
    },
  ];
  return profile;
}

const textInput = (name: string, attributes = "") =>
  `<input type="text" name="${name}" ${attributes} require>`;

function appendRow(form: string, cells: readonly string[]): HTMLElement {
  const row = document.createElement("tr");
  row.className = "formBox";
  row.innerHTML = cells.map((cell) => `<td>${cell}</td>`).join("");
  document.querySelector(`${form} tbody`)!.append(row);
  return row;
}

/** 시험을 고르면 등급 목록이 바뀌고, 등급이 있는 시험은 점수를 받지 않는다. */
function addExamRow(saved: Record<string, string>, id: number): void {
  const row = appendRow("#bl_flpts", [
    `${id}`,
    searchHtml("flexamcd", "disabled"),
    selectHtml(`e${id}-grade`, [], "flexgrdcd"),
    textInput("flexampt1") + textInput("flexampt2"),
    textInput("flexamdt", 'class="hasDatepicker"'),
    selectHtml(`e${id}-area`, ["국내", "해외"], "flexareacd"),
    textInput("flexid"),
  ]);
  row.querySelector<HTMLSelectElement>(".flexareacd")!.value = "1";
  wireSelects(row, saved);
  wireSearches(row);
  const exam = row.querySelector<HTMLInputElement>('[name="flexamcd"]')!;
  const grade = row.querySelector<HTMLSelectElement>(".flexgrdcd")!;
  exam.addEventListener("change", () => {
    const labels = exam.value.startsWith("OPIc")
      ? ["Intermediate High", "Intermediate Mid"]
      : ["해당없음"];
    grade.replaceChildren(
      ...["", ...labels].map((label, i) => new Option(label, i ? `${i}` : "")),
    );
  });
  grade.addEventListener("selectmenuchange", () => {
    const scored = grade.selectedOptions[0].textContent === "해당없음";
    for (const score of row.querySelectorAll<HTMLInputElement>(
      '[name^="flexampt"]',
    )) {
      score.disabled = !scored;
      score.toggleAttribute("require", scored);
    }
  });
}

function addCertificateRow(id: number): void {
  const row = appendRow("#etcForm", [
    `${id}`,
    searchHtml("qlfcd", "disabled"),
    searchHtml("qlfgrdcd", "disabled"),
    textInput("flexamdt", 'class="hasDatepicker"'),
    textInput("qlfid"),
    textInput("issueorg", 'maxlength="5"'),
  ]);
  wireSearches(row);
}

/** 외국어와 자격사항의 골격. 표 두 개뿐이다. */
export function mountSamsungCertificate() {
  setHplacePage(samsungUrl);
  const table = (id: string, heads: readonly string[]) =>
    `<div id="${id}"><table><thead><tr>${heads.map((name) => `<th>${name}</th>`).join("")}</tr></thead><tbody></tbody></table></div>`;
  document.body.innerHTML = `
    <div id="contents">
      ${table("bl_flpts", ["NO.", "어학종류", "등급", "점수/만점", "응시일자", "응시장소", "자격번호"])}
      <button id="addFlptsBtn">자격 추가</button>
      ${table("etcForm", ["NO.", "자격종류", "등급", "취득일자", "자격번호", "발급기관"])}
      <button id="addEtcBtn">자격 추가</button>
      <button id="nextBtn" class="forbidden">Essay</button>
    </div>
    <ul id="remoteSideBar"><li class="current" data-target="car_cert">외국어/자격사항</li></ul>`;
  let forbidden = 0;
  document
    .querySelector(".forbidden")!
    .addEventListener("click", () => forbidden++);
  const saved: Record<string, string> = {};
  let rows = 0;
  byId("addFlptsBtn").addEventListener("click", () =>
    addExamRow(saved, ++rows),
  );
  byId("addEtcBtn").addEventListener("click", () => addCertificateRow(++rows));
  return { saved, forbiddenClicks: () => forbidden };
}

export function samsungCertificateProfile(): Profile {
  const profile = createEmptyProfile();
  const exam = (id: string, testName: string, grade: string) => ({
    id,
    sectionId: "languageTest",
    values: {
      language: "영어",
      testName,
      grade,
      acquisitionDate: "2025-05-11",
      registrationNo: id,
    },
  });
  const certificate = (id: string, name: string, grade: string) => ({
    id,
    sectionId: "certificate",
    values: {
      name,
      grade,
      issuer: "합성협회",
      acquisitionDate: "2020-08-28",
      registrationNo: id,
    },
  });
  profile.languages = [exam("E-1", "OPIc", "IH"), exam("E-2", "TOEIC", "850")];
  profile.certifications = [
    certificate("C-1", "합성관리사2급", "2급"),
    certificate("C-2", "SYND(합성개발자)", "개발자"),
  ];
  return profile;
}
