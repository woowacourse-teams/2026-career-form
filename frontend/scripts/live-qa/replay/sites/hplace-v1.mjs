// 에이치닷 새 방식(v1): 화면은 브라우저가 그리고, 양식 정의와 답변은 API가 준다.
import { HTML_TYPE, JSON_TYPE } from "../snapshot.mjs";

const COMPANIES = {
  wonik: {
    host: "wonik.recruiter.co.kr",
    notice: "275465",
    folder: "wonik-qnc",
  },
  glovis: {
    host: "glovis.recruiter.co.kr",
    notice: "275826",
    folder: "hyundai-glovis",
  },
};
const ADDRESS_SEARCH = "/addrlink/addrLinkApi.do";
const json = (body) => ({ body, contentType: JSON_TYPE });

export const hplaceV1 = (company, step) => (snapshots) => {
  const { host, notice, folder } = COMPANIES[company];
  const form = `/v1/applicant/resume-form/${notice}`;
  const assets = snapshots.assets("hplace-v1", "shared", "assets");
  const definition = (file) =>
    json(snapshots.text("hplace-v1", folder, "definition", `${file}.json`));
  return {
    url: `https://${host}${form}?step=${step}`,
    respond({ url, method, body }) {
      const path = url.pathname;
      if (path === form)
        return {
          body: snapshots.text("hplace-v1", "shared", "assets", "index.html"),
          contentType: HTML_TYPE,
        };
      if (path === "/jobflex-auth/v1/applicant/token")
        return json(
          JSON.stringify({
            accessToken: "fake",
            expiresAt: Date.now() + 3_600_000,
          }),
        );
      if (path === "/app/noticePopup/getResumeStart")
        return definition("noticePopup_getResumeStart");
      if (path.endsWith("/resume-parsing/availability"))
        return definition("resume-parsing_availability");
      if (path === "/applicant/resume/v2/check-ybm-response")
        return definition("resume_v2_check-ybm-response");
      const answers = /\/resume\/(step\d)$/.exec(path);
      // 단계 저장은 받은 것으로만 답하고 버린다.
      if (answers)
        return method === "PUT"
          ? json("{}")
          : definition(`resume_${answers[1]}`);
      if (path.endsWith("/resume/item"))
        return definition(
          `recruit-notice_resume_item_${url.searchParams.get("stepItemSn")}`,
        );
      const setting =
        /\/(resume\/steps|global-settings|criteria-setting|recruit-sectors)$/.exec(
          path,
        );
      if (setting)
        return definition(`recruit-notice_${setting[1].replace("/", "_")}`);
      const search = /\/search-filter\/([\w-]+)$/.exec(path);
      if (search)
        return snapshots.list(
          ["hplace-v1", "shared"],
          search[1],
          body
            ? Object.values(JSON.parse(body))[0]
            : url.searchParams.get("foreignExamCode"),
        );
      // 주소 검색 요청에는 사이트의 키가 들어 있다. 경로와 검색어만 본다.
      if (path === ADDRESS_SEARCH)
        return snapshots.search(
          ["hplace-v1", "shared", "searches"],
          "address",
          url.searchParams.get("keyword"),
        );
      return assets(path);
    },
    // 글꼴, 방문 통계, 오류 수집은 양식과 무관하다. 저장하지 않은 주소 검색은 빠진 요청으로 센다.
    ignores: (url) =>
      url.pathname !== ADDRESS_SEARCH &&
      (!url.hostname.endsWith(".recruiter.co.kr") ||
        url.pathname === "/v1/events:bulk"),
    async open(page) {
      // 양식과 함께 그려지는 목차가 붙으면 칸이 준비된 것이다.
      await page
        .getByTestId("resume-form-nav-group")
        .first()
        .waitFor({ state: "attached" });
    },
    read: (page) => page.evaluate(readForm),
  };
};

/**
 * 페이지 안에서 실행한다: `묶음 제목 > 칸 이름 > 화면 값`을 돌려준다. 제목이 없는 묶음의 칸은
 * 바로 아래에 둔다. 한 칸에 값이 여럿이면 화면 순서대로 쉼표로 잇는다. 병역, 장애, 보훈은 딸린 칸을
 * 하나씩 비교하도록 고른 상태, 입력, 펼침 목록을 화면 순서의 배열로 둔다. 숨었거나 잠긴 칸은
 * `{ off: 까닭, value }`로 둔다.
 */
function readForm() {
  const text = (element) => element.textContent.replace(/\s+/g, " ").trim();
  // 고른 값은 진한 글자이고 안내 문구와 단위는 흐리다. 문구는 회사마다 달라 글자로 구분하지 않는다.
  const isValue = (element) =>
    getComputedStyle(element).color === "rgb(52, 58, 64)";
  const shown = (element) => {
    // 라디오는 고른 것의 글자가 값이다.
    const label = element.closest("label");
    const radio = label?.querySelector('[type="radio"]');
    if (radio) return element === radio && radio.checked ? text(label) : "";
    if (element.matches("input, textarea")) return element.value;
    if (element.matches("p"))
      return !element.closest("button") && isValue(element)
        ? text(element)
        : "";
    // 나란히 놓인 단추는 굵은 것이 고른 값이고, 펼치는 단추는 글자가 고른 값이다.
    if (element.matches(".ats-justify-between"))
      return isValue(element.querySelector("p")) ? text(element) : "";
    return element.matches(".ats-b1-bold") ? text(element) : "";
  };
  const cell = (value, controls) => {
    if (!controls.length) return value;
    const off = !controls.some(
      (control) =>
        (control.closest("label") ?? control).getClientRects().length,
    )
      ? "숨김"
      : controls.every((control) => control.disabled) && "잠김";
    return off ? { off, value } : value;
  };
  const form = {};
  let card = form;
  for (const element of document.querySelectorAll(
    '#root p[mandatorytype], #root span[aria-hidden="true"]',
  )) {
    if (element.matches("p")) {
      card = form[text(element).replace(/^- /, "")] = {};
      continue;
    }
    const label = text(element);
    if (!label) continue;
    const parts = [
      ...element.parentElement.querySelectorAll("p, input, textarea, button"),
    ];
    if (["병역", "장애여부", "보훈여부"].includes(label)) {
      const choices = parts.filter((part) => part.matches("li > button"));
      card[label] = [
        cell(choices.map(shown).join(""), choices),
        ...parts
          .filter((part) => part.matches("input, .ats-justify-between"))
          .map((part) => cell(shown(part), [part])),
      ];
      continue;
    }
    card[label] = cell(
      parts
        .map(shown)
        .filter((value) => value && value !== label && value !== "/")
        .join(", "),
      parts.filter((part) => !part.matches("p")),
    );
  }
  form.openDialogs = document.querySelectorAll(
    '#overlay-root [role="dialog"]',
  ).length;
  return form;
}
