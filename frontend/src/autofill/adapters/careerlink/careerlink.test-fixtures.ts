import type {
  FieldAnalysis,
  FieldsAnalyzeRequest,
  FieldsAnalyzeResponse,
} from "../../api/types";
import { createEmptyProfile, type Profile } from "../../../profile/model";
import { setHplacePage } from "../../workflow/test-utils/hplace.fixture";
import sample from "./__fixtures__/personal-fields-response.json";

export const careerlinkUrl = "https://sample.careerlink.kr/jobs/apply?no=1";

const field = (code: string, content: string) =>
  `<div class="CareerGrid-root"><div class="CareerStack-root" id="center-${code}">${content}</div></div>`;

export const textField = (
  code: string,
  name: string,
  label: string,
  attributes = "",
) =>
  field(
    code,
    `<div class="CareerFormControl-root">
      <label class="CareerInputLabel-root">${label}<span aria-hidden="true"> *</span></label>
      <div class="CareerInputBase-root"><input name="${name}" type="text" value="" ${attributes}></div>
      <p class="CareerFormHelperText-root">${label}을 입력해 주세요.</p>
    </div>`,
  );

export const toggleGroup = (labels: readonly string[]) =>
  `<div role="group" class="CareerToggleButtonGroup-root">${labels
    .map(
      (label, index) =>
        `<button class="CareerToggleButton-root" type="button" value="0${index + 1}" aria-pressed="false">${label}</button>`,
    )
    .join("")}</div>`;

export const toggleField = (code: string, labels: readonly string[]) =>
  field(
    code,
    `<div class="CareerFormControl-root"><div class="CareerStack-root">${toggleGroup(labels)}</div>
      <p class="CareerFormHelperText-root">필수 - 선택해 주세요.</p></div>`,
  );

const birthDate = field(
  "BYMD",
  `<div class="CareerFormControl-root CareerTextField-root">
    <label class="CareerInputLabel-root" for=":r2:">생년월일<span aria-hidden="true"> *</span></label>
    <div class="CareerInputBase-root"><input id=":r2:" placeholder="YYYY.MM.DD" required type="text" value=""></div>
  </div>`,
);

const militaryLabels = ["해당없음", "군필", "미필", "면제", "전역 예정"];

export const personalFields = {
  koreanName: textField("APLT_NM", "APLT_NM", "이름", "disabled"),
  englishName: textField("APLT_ENM", "APLT_ENM", "영문 이름", 'maxlength="30"'),
  hanjaName: textField("APLT_CNM", "APLT_CNM", "한문 이름"),
  hanjaNameAsHob: textField("HOB", "HOB", "이름(한문)"),
  hobby: textField("HOB", "HOB", "취미"),
  birthDate,
  gender: toggleField("SEX_GBCD", ["남", "여"]),
  military: toggleField("MSRV", militaryLabels),
  address: field(
    "ADR",
    `<label>우편번호</label><input name="zip_no" type="text" disabled value=""><button type="button">찾기</button>
      <label>주소</label><input name="adr" type="text" disabled value="">
      <label>상세주소</label><input name="adr_ptc" type="text" maxlength="100" value="">`,
  ),
};
type PersonalField = keyof typeof personalFields;

export const personalCard = (content: string) =>
  `<div class="CareerCard-root center-PSN_INFO" id="center-PSN_INFO">
    <div class="CareerCardHeader-root"><div><p>인적정보</p></div></div>
    <div class="CareerCardContent-root"><div class="CareerGrid-root">${content}</div></div>
  </div>`;

/** 줄이 없는 구역 카드: 제목, 그림 추가 버튼, 빈 안내 문구. */
export const emptySectionCard = (code: string, title: string) =>
  `<div class="CareerCard-root center-${code}" id="center-${code}">
    <div class="CareerCardHeader-root"><div><p>${title}</p></div>
      <div><button class="CareerIconButton-root" type="button"><svg></svg></button></div></div>
    <div class="CareerStack-root"><p class="resume-card-empty-text">작성한 내역이 없습니다.</p></div>
  </div>`;

/** 지원서 본문 바깥 동작과 동의 칸. 확장은 한 번도 누르지 않는다. */
export const pageActions = `<div class="page-actions">
  <label><input class="forbidden" type="checkbox">개인정보 수집에 동의합니다</label>
  <button type="button" class="forbidden">저장하기</button>
  <button type="button" class="forbidden">임시저장</button>
  <button type="button" class="forbidden">미리보기</button>
  <button type="button" class="forbidden">최종제출</button>
</div>`;

/** 저장본에서 확인한 본문 골격. 값과 문구는 합성이다. */
export function mountPersonal(
  fields: readonly PersonalField[] = [
    "koreanName",
    "englishName",
    "hanjaName",
    "birthDate",
    "gender",
    "military",
    "address",
  ],
  url = careerlinkUrl,
) {
  setHplacePage(url);
  document.head.replaceChildren();
  document.body.innerHTML = `<div id="root">
    ${personalCard(fields.map((key) => personalFields[key]).join(""))}
    ${emptySectionCard("LANG_USE_INFO", "외국어 활용")}
    ${pageActions}</div>`;
  wireToggles(document.body);
  wireDates(document.body);
  return { forbiddenClicks: countForbiddenClicks() };
}

export function countForbiddenClicks(): () => number {
  let clicks = 0;
  for (const element of document.querySelectorAll(".forbidden"))
    element.addEventListener("click", () => clicks++);
  return () => clicks;
}

/** 토글 버튼: 누른 것을 켜고 같은 묶음의 나머지를 끈다. 켜진 것을 다시 누르면 꺼진다. */
export function wireToggles(root: ParentNode): void {
  for (const group of root.querySelectorAll('[role="group"]')) {
    const buttons = [...group.querySelectorAll("button")];
    for (const button of buttons)
      button.addEventListener("click", () => {
        const pressed = button.getAttribute("aria-pressed") !== "true";
        for (const peer of buttons)
          peer.setAttribute("aria-pressed", String(peer === button && pressed));
      });
  }
}

/** 날짜 칸은 입력 이벤트의 data가 전체 날짜일 때만 값을 받아들인다(실제 부품에서 확인). */
export function wireDates(root: ParentNode): void {
  for (const input of root.querySelectorAll<HTMLInputElement>(
    'input[placeholder^="YYYY"]',
  ))
    input.addEventListener("input", (event) => {
      const { data } = event as InputEvent;
      if (!data || !/^\d{4}([./])\d{2}\1\d{2}$/.test(data)) input.value = "";
    });
}

export function careerlinkProfile(): Profile {
  const profile = createEmptyProfile();
  Object.assign(profile.personal, {
    englishFamilyName: "Tester",
    englishGivenName: "Synth",
    hanjaFamilyName: "假",
    hanjaGivenName: "名",
    birthDate: "1999-01-02",
    gender: "여성",
  });
  Object.assign(profile.contact, { addressLine2: "합성동 101호" });
  Object.assign(profile.military, { militaryStatus: "비대상" });
  return profile;
}

const sampleFields = new Map(
  (sample as FieldsAnalyzeResponse).fields.map((analysis) => [
    `careerlink.personal.${analysis.candidateId}`,
    analysis,
  ]),
);

/** 실제 백엔드 응답 표본(`__fixtures__/personal-fields-response.json`)을 요청 후보에 맞춘다. */
export function careerlinkAnalysis(
  request: FieldsAnalyzeRequest,
): FieldsAnalyzeResponse {
  return {
    snapshotId: request.snapshotId,
    mode: "ADAPTER",
    analysisStatus: "COMPLETE",
    fields: request.sections
      .flatMap((section) => section.fields)
      .flatMap((candidate): FieldAnalysis[] => {
        const analysis = sampleFields.get(candidate.domName ?? "");
        return analysis
          ? [{ ...analysis, candidateId: candidate.candidateId }]
          : [];
      }),
  };
}
