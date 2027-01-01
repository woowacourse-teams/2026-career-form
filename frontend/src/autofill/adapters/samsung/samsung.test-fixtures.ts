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
const selectHtml = (id: string, options: readonly string[]) => `
  <div class="selectBox">
    <select id="${id}" require style="display: none">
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
function wireSelects(): Record<string, string> {
  const saved: Record<string, string> = {};
  for (const native of document.querySelectorAll("select")) {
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
        valueBinding: bindings[domName!.replace("samsung.basic.", "")],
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
