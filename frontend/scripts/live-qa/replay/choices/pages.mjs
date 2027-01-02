// 양식마다 지원서 화면을 jsdom에 띄운다. 선택지마다 다시 띄우지 않도록 딸린 칸은 열고 값은 비워 둔다.
import { readFileSync } from "node:fs";
import { mountPersonal } from "../../../../src/autofill/adapters/careerlink/careerlink.test-fixtures";
import * as v1 from "../../../../src/autofill/adapters/hplace/v1-basic.test-fixtures";
import * as history from "../../../../src/autofill/adapters/hplace/v1-history.test-fixtures";
import * as samsung from "../../../../src/autofill/adapters/samsung/samsung.test-fixtures";
import { setHplacePage } from "../../../../src/autofill/workflow/test-utils/hplace.fixture";

const WRITE_RESUME = "mrs2/release/js/applicant/writeResume";
const SITE_SCRIPTS = [
  "mit-common/js/lib/jquery/2.1.1/jquery-2.1.1.min.js",
  "mit-common/js/custom/D.js",
  "release/common/Dates.min.js",
  "release/common/_Form.min.js",
  "mit-common/js/custom/jquery.midasit.common.js",
  "mit-common/js/custom/jquery.midas.linkedForm.js",
  "mit-common/js/custom/jquery.midas.validater.js",
  "mit-common/js/custom/midas.customUI.js",
  "mit-common/js/custom/midas.address.js",
  "scripts/app/custom/popUp.js",
  "mrs2/release/js/applicant/applicantCommon.js",
  `${WRITE_RESUME}/writeResumeTimer.js`,
  `${WRITE_RESUME}/writeResumeTemplate.js`,
  `${WRITE_RESUME}/writeResume.js`,
];

const named = (name) => [...document.querySelectorAll(`[name="${name}"]`)];
const press = (name, label) =>
  named(name)
    .find((input) => input.closest("label")?.textContent.trim() === label)
    ?.click();
function chooseFirst(name) {
  for (const select of named(name)) {
    select.selectedIndex = 1;
    select.dispatchEvent(new Event("change", { bubbles: true }));
  }
}

/** 에이치닷 옛 방식: 저장한 양식을 저장한 사이트 코드로 그린다. */
export function mountMrs2(root, company, step, opened) {
  const read = (path) =>
    readFileSync(
      `${root}/hplace-mrs2/shared/assets/resources-2.0.3a__${path.replaceAll("/", "__")}`,
      "utf8",
    );
  const { defs, shell } = JSON.parse(
    readFileSync(`${root}/hplace-mrs2/${company}/definition.json`, "utf8"),
  );
  const form = defs[step];
  if (step === "2") {
    // 전공 줄 두 개가 있는 학력을 저장한 지원서로 그린다.
    const major = { majorCode: "1", majorName: "합성전공" };
    const school = {
      academyCode: "1",
      academyName: "합성학교",
      major: [major, major],
      majorSubject: [],
      semester: [],
    };
    const education = form.STEP.items[0].items.find(
      ({ code }) => code === 14,
    ).items;
    for (const item of education)
      for (const rows of ["highschool", "college", "graduateSchool"])
        if (item[rows]) item[rows] = [school];
  }
  setHplacePage(
    `https://${company}.recruiter.co.kr/mrs2/applicant/resume/writeResume`,
  );
  document.head.innerHTML = SITE_SCRIPTS.slice(-2)
    .map((path) => `<script src="/resources-2.0.3a/${path}"></script>`)
    .join("");
  document.body.innerHTML = shell.html;
  document.querySelector('[name="step"]').value = step;
  const prepare = ($) => {
    window.$ = window.jQuery = $;
    $.fn.ready = function () {
      return this;
    };
    $.ajax = ({ url }) => {
      const reply = {
        always: (done) => (done?.(), reply),
        fail: () => reply,
        done: (done) => (url.includes("/step") && done(form), reply),
      };
      return reply;
    };
  };
  const [jquery, ...scripts] = SITE_SCRIPTS.map(read);
  new Function(
    "prepare",
    [jquery, "prepare(window.jQuery)", ...scripts, "WriteResume.init()"].join(
      "\n;\n",
    ),
  )(prepare);
  if (opened) {
    press("military.militaryTypeCode", "군필");
    press("handicap.handicapYn", "대상");
  }
  if (step === "2") {
    press("highschool.graduationTypeCode", "졸업");
    press("college[0].degreeTypeCode", "학사");
    press("graduateSchool[0].degreeTypeCode", "석사");
    chooseFirst("career[0].careerCriteriaCodeSn");
    // 만점기준은 평점을 쓰면 열린다.
    const [score] = named("college[0].score");
    score.focus();
    score.value = "3";
    score.blur();
    // 제품은 새로 만든 빈 줄에만 프로필 항목을 배정한다.
    for (const field of document.querySelectorAll(
      "section.writeResume :is(input, select)",
    ))
      if (["radio", "checkbox"].includes(field.type)) field.checked = false;
      else field.value = "";
  }
}

/** 롯데: 저장한 양식 조각에 사이트 코드가 붙이는 버튼과 목록을 더한다. */
export function mountLotte(root, company, step) {
  setHplacePage("https://recruit.lotte.co.kr/apply/write/22000001");
  document.head.replaceChildren();
  document.body.innerHTML = readFileSync(
    `${root}/lotte/${company}/definition/detail.html`,
    "utf8",
  );
  const element = (tag, role, text) => {
    const made = document.createElement(tag);
    made.setAttribute("role", role);
    made.textContent = text.replace(/\s+/g, " ").trim();
    return made;
  };
  for (const select of document.querySelectorAll(
    "div.select-custom-group > select",
  )) {
    const button = element(
      "button",
      "combobox",
      select.selectedOptions[0]?.textContent ?? "",
    );
    button.type = "button";
    const list = element("div", "listbox", "");
    list.append(
      ...[...select.options].map((option) =>
        element("div", "option", option.textContent),
      ),
    );
    select.after(button, list);
  }
  for (const panel of document.querySelectorAll(".ui-content")) {
    const shown = panel.id === `step${step}`;
    panel.classList.toggle("on", shown);
    panel.style.display = shown ? "" : "none";
  }
  // 항목을 더하면 사이트가 추가 버튼을 숨긴다.
  for (const button of named("enableBtn")) button.style.display = "none";
}

/** 에이치닷 새 방식: 사이트 코드는 브라우저에서만 그려져 어댑터의 시험 화면을 쓴다. */
export async function mountV1(step, opened) {
  if (step === "1") {
    v1.mountV1Step1();
    if (opened) await v1.unlockDependents();
    return;
  }
  history.mountV1Step2();
  for (const level of ["고등학교", "대학교", "대학원", "직장경력"]) {
    const card = history.appendCard(level);
    if (!level.startsWith("대학")) continue;
    // 소재지는 학교를 고르면 열린다.
    history.cardDropdown(card, "region").disabled = false;
    // 전공 줄의 나머지 칸은 전공명을 고르면 열린다.
    for (let line = 0; line < 3; line++)
      history.openMajorLine(history.appendMajor(card));
  }
}

/** 커리어링크: 인적사항은 어댑터의 시험 화면을 쓴다. */
export function mountCareerlink(opened) {
  mountPersonal(["gender", "militaryDetails", "disability", "veteran"]);
  if (!opened) return;
  const served = [...document.querySelectorAll("#center-MSRV button")].find(
    ({ textContent }) => textContent === "군필",
  );
  served.click();
  served.setAttribute("aria-pressed", "false");
  for (const card of document.querySelectorAll(".point-hover-target"))
    card.click();
}

const SAMSUNG_STEPS = {
  basic: [samsung.mountSamsungBasic, ".disability, .vettgt"],
  education: [samsung.mountSamsungEducation, ".degree"],
  career: [samsung.mountSamsungCareer, ".served"],
};

/** 삼성: 딸린 칸을 펼쳐 둔다. */
export function mountSamsung(step) {
  const [mount, hidden] = SAMSUNG_STEPS[step];
  mount();
  for (const part of document.querySelectorAll(hidden)) part.style.display = "";
}
