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
        return snapshots.search(
          ["hplace-v1", "shared", "searches"],
          search[1],
          body || url.search,
        );
      return assets(path);
    },
    // 글꼴, 방문 통계, 오류 수집은 양식과 무관하다.
    ignores: (url) =>
      !url.hostname.endsWith(".recruiter.co.kr") ||
      url.pathname === "/v1/events:bulk",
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
 * 바로 아래에 둔다. 한 칸에 값이 여럿이면 화면 순서대로 쉼표로 잇는다.
 */
function readForm() {
  const text = (element) => element.textContent.replace(/\s+/g, " ").trim();
  const shown = (element) => {
    if (element.matches("input, textarea")) return element.value;
    if (element.matches("p"))
      return element.closest("button") ? "" : text(element);
    // 나란히 놓인 단추는 굵은 것이 고른 값이고, 펼치는 단추는 글자가 고른 값이다.
    if (element.matches(".ats-justify-between"))
      return /선택해주세요\.?$/.test(text(element)) ? "" : text(element);
    return element.matches(".ats-b1-bold") ? text(element) : "";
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
    card[label] = [
      ...element.parentElement.querySelectorAll("p, input, textarea, button"),
    ]
      .map(shown)
      .filter((value) => value && value !== label && value !== "/")
      .join(", ");
  }
  return form;
}
