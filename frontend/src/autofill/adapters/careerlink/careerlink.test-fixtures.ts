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

/** 라벨이 있는 칸 하나. 필수 표시는 실제 화면처럼 라벨 뒤에 붙는다. */
const labelled = (label: string, control: string) =>
  `<div class="CareerFormControl-root"><label class="CareerInputLabel-root">${label}<span aria-hidden="true"> *</span></label>
    <div class="CareerInputBase-root">${control}</div></div>`;
const selectControl = (name: string) =>
  `<div tabindex="0" role="button" aria-haspopup="listbox">\u200b</div><input name="${name}" aria-hidden="true" tabindex="-1" required value="">`;
const searchControl = '<input type="text" role="combobox" required value="">';
const textControl = (name: string, attributes = "") =>
  `<input name="${name}" type="text" required value="" ${attributes}>`;
const dateControl =
  '<input placeholder="YYYY/MM/DD" type="text" inputmode="text" value="">';

/** 하위 칸은 늘 문서에 있고, 누른 버튼에 따라 감싼 요소의 display만 바뀐다. */
const militaryDetails = (
  [
    ["군필", labelled("군별", selectControl("amft_gbcd"))],
    ["군필", labelled("계급", selectControl("mlh_gbcd"))],
    ["군필", labelled("병과", searchControl)],
    ["면제", labelled("전역사유", textControl("exmt_rsn", 'maxlength="100"'))],
    ["군필", labelled("입대날짜", dateControl)],
    ["군필", labelled("전역날짜", dateControl)],
    ["군필", labelled("전역사유", selectControl("dcms_rsn_gbcd"))],
  ] as const
)
  .map(
    ([choice, content]) =>
      `<div class="CareerGrid-root" data-choice="${choice}" style="display: none">${content}</div>`,
  )
  .join("");

/** 누르기 전에는 입력 칸이 없는 가산점 카드. */
const pointCard = (code: string, label: string) =>
  field(
    code,
    `<div class="CareerStack-root point-hover-target"><svg data-testid="RadioButtonUncheckedIcon"></svg><p>${label}</p></div>`,
  );
const pointDetails: Readonly<Record<string, string>> = {
  DSB_GBCD:
    labelled("장애정도", selectControl("dsb_gbcd")) +
    labelled("장애내용", selectControl("dsb_ptc_gbcd")) +
    labelled("등록번호", textControl("dsb_reg_no", 'maxlength="25"')),
  VTRN_GBCD:
    labelled("구분", selectControl("vtrn_gbcd")) +
    labelled("관계", textControl("vtrn_rel_gbcd", 'maxlength="25"')) +
    labelled("보훈번호", textControl("vtrn_reg_no", 'maxlength="25"')),
};

const selectOptions: Readonly<Record<string, readonly string[]>> = {
  amft_gbcd: ["육군", "해군", "공군", "해병", "전경", "의경", "해경"],
  mlh_gbcd: ["이병", "일병", "상병", "병장"],
  dcms_rsn_gbcd: ["만기제대", "의가사제대", "의병제대", "소집해제", "기타"],
  dsb_gbcd: ["중증", "경증"],
  dsb_ptc_gbcd: ["지체장애", "시각장애"],
  vtrn_gbcd: ["가점없음", "5%", "10%"],
  afe_path_gbcd: ["신입", "경력"],
};

const militaryLabels = ["해당없음", "군필", "미필", "면제", "전역 예정"];

/** 실제 화면에서 확인한 병역 확인 문구. 문서에서 옮긴 글머리 기호와 탭으로 시작한다. */
export const militaryStatement =
  "\uf0e8\t남성 지원자는 병역필 또는 면제자만 지원 가능합니다. 이에 해당하거나, 여성 지원자인 경우 체크해 주세요.";
export const confirmation = (...statements: readonly string[]) =>
  field(
    "QITM",
    `<p>병역사항<span> *</span></p><div class="CareerFormControl-root">${statements
      .map(
        (statement) =>
          `<label><span><input type="checkbox" style="opacity: 0"></span><p> ${statement}</p></label>`,
      )
      .join("")}</div>`,
  );

export const personalFields = {
  koreanName: textField("APLT_NM", "APLT_NM", "이름", "disabled").replace(
    'value=""',
    'value="합성"',
  ),
  englishName: textField("APLT_ENM", "APLT_ENM", "영문 이름", 'maxlength="30"'),
  hanjaName: textField("APLT_CNM", "APLT_CNM", "한문 이름"),
  hanjaNameAsHob: textField("HOB", "HOB", "이름(한문)"),
  hobby: textField("HOB", "HOB", "취미"),
  birthDate,
  gender: toggleField("SEX_GBCD", ["남", "여"]),
  military: toggleField("MSRV", militaryLabels),
  militaryDetails: field(
    "MSRV",
    `<div class="CareerFormControl-root">${toggleGroup(militaryLabels)}</div>${militaryDetails}`,
  ),
  /** 회사 양식을 올리는 칸. 사진 칸과 구조가 같다. */
  companyForm: field(
    "QITM",
    '<p>입사지원서 양식<span> *</span></p><div><h6>첨부 파일</h6></div><span style="display: none"><input name="fnm" accept=".DOCX,.PDF" type="file"></span>',
  ),
  /** 확장이 시도하지 않는 필수 칸. 별표가 칸 묶음 밖에 있는 것도 있다. */
  job: textField("JOB_NO", "", "지원 직무", "disabled"),
  entryPath: field(
    "AFE_PATH_GBCD",
    labelled("신입/경력", selectControl("afe_path_gbcd")),
  ),
  photo: field(
    "PHOTO",
    '<div class="CareerBox-root"><div><button type="button"></button><div><h6>사진</h6><h6>*</h6></div></div><p>사진을 등록해 주세요.</p></div><span style="display: none"><input name="PHOTO" accept=".GIF,.JPG,.JPEG,.PNG" type="file"></span>',
  ),
  confirmation: field(
    "QITM",
    '<p>병역사항<span> *</span></p><div class="CareerFormControl-root"><label><input class="forbidden" type="checkbox"><span>지원 자격을 확인했습니다</span></label></div>',
  ),
  militaryConfirmation: confirmation(militaryStatement),
  question: field(
    "QITM",
    `<p>추가 질문<span> *</span></p><div class="CareerFormControl-root">${searchControl.replace("required ", "")}</div>`,
  ),
  optional: field(
    "JNC_POSS_DT",
    `<div class="CareerFormControl-root"><label>입사가능일자</label>${dateControl}</div>`,
  ),
  nationality: field("NTNL", labelled("국적", searchControl)),
  emergency: field(
    "EMGY_HP_NO",
    labelled("긴급 연락처", searchControl) +
      labelled("긴급 연락처", textControl("emgy_hp_no", 'inputmode="numeric"')),
  ),
  desiredSalary: field(
    "HOPE_ANIC",
    labelled("희망 연봉", textControl("HOPE_ANIC", 'maxlength="6"')),
  ),
  previousSalary: field(
    "BEF_ANIC",
    labelled("직전 연봉", textControl("BEF_ANIC", 'maxlength="6"')),
  ),
  disability: pointCard("DSB_GBCD", "장애 여부"),
  veteran: pointCard("VTRN_GBCD", "보훈 대상 여부"),
  address: field(
    "ADR",
    `${labelled("우편번호", textControl("zip_no", "disabled"))}<button type="button">찾기</button>
      ${labelled("주소", textControl("adr", "disabled"))}
      ${labelled("상세주소", textControl("adr_ptc", 'maxlength="100"'))}`,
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
  wirePersonal(document.body);
  return { forbiddenClicks: countForbiddenClicks() };
}

/** 기본정보 칸의 화면 동작. */
export function wirePersonal(root: ParentNode): void {
  wireToggles(root);
  wireDates(root);
  wireSelects(root);
  const military = root.querySelector("#center-MSRV");
  military?.querySelector('[role="group"]')?.addEventListener("click", () => {
    const pressed = military.querySelector('[aria-pressed="true"]');
    for (const detail of military.querySelectorAll<HTMLElement>(
      "[data-choice]",
    ))
      detail.style.display =
        detail.dataset.choice === pressed?.textContent ? "" : "none";
  });
  for (const [code, list, direct] of [
    ["MSRV", [{ text: "보병" }, { text: "통신" }, { text: "헌병" }], true],
    ["NTNL", [{ text: "대한민국" }, { text: "가나" }], false],
    [
      "EMGY_HP_NO",
      [
        { text: "대한민국 +82", label: "+82" },
        { text: "가나 +233", label: "+233" },
      ],
      false,
    ],
  ] as [string, ListItem[], boolean][]) {
    const input = root.querySelector<HTMLInputElement>(
      `#center-${code} [role="combobox"]`,
    );
    let chosen = "";
    if (input)
      wireSearch(input, list, {
        direct,
        unmarkedDirect: false,
        asksForQuery: false,
        loaded: () => true,
        load: () => undefined,
        current: () => chosen,
        choose: (item) => (chosen = item ? (item.label ?? item.text) : ""),
      });
  }
  root.querySelector("#center-ADR button")?.addEventListener("click", () => {
    // 창이 열려 있는 동안 본문을 보조 기술에서 숨기고, 닫힌 뒤 조금 늦게 되돌린다.
    const page = document.getElementById("root")!;
    page.setAttribute("aria-hidden", "true");
    const dialog = document.createElement("div");
    dialog.setAttribute("role", "dialog");
    dialog.innerHTML =
      '<h2>우편번호 검색<button type="button" aria-label="닫기"></button></h2><iframe src="https://postcode.map.kakao.com/search"></iframe>';
    dialog.querySelector("button")!.addEventListener("click", () => {
      dialog.remove();
      setTimeout(() => page.removeAttribute("aria-hidden"), 1500);
    });
    document.body.append(dialog);
  });
  const photo = root.querySelector<HTMLInputElement>(
    '#center-PHOTO input[type="file"]',
  );
  photo?.addEventListener("change", () => {
    // 서버가 거절하면 파일이 입력에 남아도 그림은 나타나지 않는다.
    const { name } = photo.files![0];
    if (name === "rejected.png") return;
    if (name === "rejected-once.png" && !photo.dataset.rejected) {
      photo.dataset.rejected = "true";
      return;
    }
    setTimeout(
      () => {
        photo
          .closest("#center-PHOTO")!
          .querySelector('[class*="Box-root"]')!.innerHTML =
          '<img src="data:image/png;base64,AA==" alt="">';
      },
      name === "late.png" ? 20_000 : 300,
    );
  });
  for (const [code, details] of Object.entries(pointDetails)) {
    const card = root.querySelector<HTMLElement>(`#center-${code}`);
    card
      ?.querySelector(".point-hover-target")
      ?.addEventListener("click", () => {
        const label = card.querySelector("p")!.textContent;
        card.innerHTML = `<div class="CareerStack-root"><svg data-testid="CheckCircleIcon"></svg><p>${label}</p></div>${details}`;
        wireSelects(card);
      });
  }
}

function wireSelects(root: ParentNode): void {
  for (const trigger of root.querySelectorAll<HTMLElement>(
    '[aria-haspopup="listbox"]',
  ))
    wireSelect(
      trigger,
      selectOptions[(trigger.nextElementSibling as HTMLInputElement).name],
      (label) => (trigger.textContent = label),
    );
}

/** 선택 칸: 누르면 목록이 본문 끝에 뜨고, 고른 뒤 잠시 있다 사라진다. */
export function wireSelect(
  trigger: HTMLElement,
  labels: readonly string[],
  choose: (label: string) => void,
): void {
  trigger.addEventListener("mousedown", () => {
    const menu = document.createElement("div");
    menu.innerHTML = `<ul role="listbox">${labels
      .map((label) => `<li role="option">${label}</li>`)
      .join("")}</ul>`;
    menu.addEventListener("keydown", (event) => {
      if (event.key === "Escape") menu.remove();
    });
    for (const option of menu.querySelectorAll("li"))
      option.addEventListener("click", () => {
        choose(option.textContent!);
        setTimeout(() => menu.remove(), 200);
      });
    document.body.append(menu);
  });
}

/** 검색 목록. 선택지 글자와, 고르면 화면이 스스로 채우는 칸. */
export type ListItem = {
  text: string;
  label?: string;
  fills?: Record<string, string>;
  /** 직접입력 선택지. 목록에 있는 항목과 달리 구분 칩이 없다. */
  direct?: true;
};

interface SearchModel {
  direct: boolean;
  /** 직접입력 선택지가 안내 문구 없이 입력한 글자만 보인다(대학교 학교명). */
  unmarkedDirect: boolean;
  asksForQuery: boolean;
  loaded(): boolean;
  load(): void;
  current(): string;
  choose(item: ListItem | undefined): void;
}

const listRowHeight = 40;
const renderedOptions = 13;

/** 검색 칸: 보이는 줄만 문서에 두는 목록, 늦게 오는 목록, 고르지 않으면 지워지는 글자. */
export function wireSearch(
  input: HTMLInputElement,
  list: ListItem[],
  model: SearchModel,
) {
  let popup: HTMLElement | undefined;
  let scrollTop = 0;
  const matches = (): ListItem[] => {
    const query = input.value.trim();
    if (model.asksForQuery && !query) return [];
    const found = model.loaded()
      ? list.filter(({ text }) =>
          text.toLowerCase().includes(query.toLowerCase()),
        )
      : [];
    if (model.direct && model.unmarkedDirect && query)
      return [{ text: query, direct: true }, ...found];
    return model.direct &&
      query &&
      !found.some(({ label, text }) => (label ?? text) === query)
      ? [
          {
            text: `직접입력시 클릭 "${query}"`,
            label: query,
            direct: true,
          },
          ...found,
        ]
      : found;
  };
  const close = () => {
    popup?.remove();
    popup = undefined;
    scrollTop = 0;
    input.setAttribute("aria-expanded", "false");
  };
  const draw = () => {
    if (!popup) return;
    const found = matches();
    popup.replaceChildren();
    if (!found.length) {
      popup.innerHTML = `<div class="CareerAutocomplete-noOptions">${model.asksForQuery && !input.value ? "검색어를 입력해 주세요." : "검색 결과가 없습니다."}</div>`;
      return;
    }
    const listbox = document.createElement("div");
    listbox.setAttribute("role", "listbox");
    const limit = Math.max(0, (found.length - 8) * listRowHeight);
    Object.defineProperties(listbox, {
      clientHeight: { value: 8 * listRowHeight },
      scrollTop: {
        get: () => scrollTop,
        set: (value: number) => {
          scrollTop = Math.min(Math.max(0, value), limit);
          setTimeout(draw, 10);
        },
      },
    });
    const first = Math.max(0, Math.floor(scrollTop / listRowHeight) - 5);
    found.slice(first, first + renderedOptions).forEach((item, offset) => {
      const option = document.createElement("div");
      option.setAttribute("role", "option");
      option.dataset.optionIndex = String(first + offset);
      option.innerHTML = `<div><p></p>${item.direct ? "" : "<span>본교</span>"}</div>`;
      option.querySelector("p")!.textContent = item.text;
      option.addEventListener("click", () => {
        close();
        model.choose(item);
        input.value = model.current();
      });
      listbox.append(option);
    });
    popup.append(listbox);
  };
  const show = () => {
    if (!popup) {
      popup = document.createElement("div");
      popup.className = "CareerAutocomplete-popper";
      document.body.append(popup);
      input.setAttribute("aria-expanded", "true");
    }
    draw();
    if (!model.loaded())
      setTimeout(() => {
        if (model.loaded()) return draw();
        model.load();
        // 목록이 늦게 도착하면 화면이 입력한 글자를 지운다.
        input.value = model.current();
        draw();
      }, 300);
  };
  input.addEventListener("mousedown", show);
  input.addEventListener("input", () => {
    scrollTop = 0;
    if (!input.value) model.choose(undefined);
    show();
  });
  input.addEventListener("blur", () => {
    close();
    input.value = model.current();
  });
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
