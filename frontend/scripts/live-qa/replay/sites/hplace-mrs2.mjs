// 에이치닷 옛 방식(MRS2): 화면 뼈대에 저장한 양식을 넣으면, 사이트의 화면 코드가 단계 자료를 불러 칸을 그린다.
import { HTML_TYPE, JSON_TYPE } from "../snapshot.mjs";

const FORM = "/mrs2/applicant/resume/writeResume";
const ADDRESS_HOST = "api.poesis.kr";
const json = (value) => ({
  body: typeof value === "string" ? value : JSON.stringify(value),
  contentType: JSON_TYPE,
});

export const hplaceMrs2 = (company, step) => (snapshots) => {
  const load = (...parts) =>
    JSON.parse(snapshots.text("hplace-mrs2", ...parts));
  const { defs, names, kind, noticePopup, shell } = load(
    company,
    "definition.json",
  );
  // 안랩 자료에는 스크립트 목록이 없다. 화면 코드의 버전이 같은 GS건설의 목록을 쓴다.
  const scripts = shell.js ?? load("gsenc", "definition.json").shell.js;
  const assets = snapshots.assets("hplace-mrs2", "shared", "assets");
  const form = shell.html
    .replace(/(name="(?:resumeSn|recruitNoticeSn)" value=")"/g, '$11"')
    .replace(/(name="serverTime" value=")"/, '$12026.12.24 12:00:00"')
    .replace(/(name="step"[^>]*value=")[^"]*"/, `$1${step}"`);
  const html = [
    '<!doctype html><html lang="ko"><head><meta charset="utf-8">',
    ...shell.css.map((path) => `<link rel="stylesheet" href="${path}">`),
    `</head><body class="${shell.body}">${form}`,
    ...scripts.map((path) => `<script src="${path}"></script>`),
    "</body></html>",
  ].join("");

  /** 학교, 전공, 자격증, 어학 시험은 검색어별 실제 응답만 쓴다. 저장하지 않은 검색은 빠진 요청으로 센다. */
  function search(list, sent) {
    if (list === "retrieveForeignExamGradeList")
      return json(
        load("shared", "lists", `${list}.json`)[sent.get("foreignExamCode")] ??
          [],
      );
    const [, word] = [...sent].find(([key]) => key.endsWith("Name")) ?? [];
    const query = Buffer.from(`${list}${word}`).toString("hex");
    const file = ["shared", "lists", "queries", `${query}.json`];
    return snapshots.exists("hplace-mrs2", ...file)
      ? json(load(...file))
      : undefined;
  }

  return {
    url: `https://${company}.recruiter.co.kr${FORM}`,
    respond({ url, body }) {
      const path = url.pathname;
      if (url.hostname === ADDRESS_HOST)
        return snapshots.search(
          ["hplace-mrs2", "shared", "searches"],
          "address",
          url.searchParams.get("q"),
        );
      if (path === FORM) return { body: html, contentType: HTML_TYPE };
      const data = /\/resume\/step([1-4])\.json$/.exec(path);
      if (data) return json(defs[data[1]]);
      if (path.endsWith("/getStepCustomNameInfo")) return json(names);
      if (path.endsWith("/contractSubjectType")) return json(kind);
      if (path === "/applicant/resume/v2/check-ybm-response")
        return json("true");
      if (path === "/app/noticePopup/getResumeStart")
        return json(noticePopup ?? { noticePopupVOList: [] });
      const list = /\/com\/code\/(retrieve\w+)$/.exec(path);
      if (list) return search(list[1], new URLSearchParams(body));
      return assets(path);
    },
    // 글꼴과 방문 통계는 양식과 무관하다. 저장과 제출을 포함한 사이트 요청은 모두 빠진 요청으로 센다.
    ignores: (url) =>
      !url.hostname.endsWith(".recruiter.co.kr") &&
      url.hostname !== ADDRESS_HOST,
    async open(page) {
      page.on("dialog", (dialog) => dialog.accept());
      // 단계 자료를 모두 받아 칸을 그린 뒤에 시작한다.
      await page.waitForFunction(
        () =>
          document.readyState === "complete" &&
          window.jQuery.active === 0 &&
          document.querySelector("section.writeResume [name]"),
      );
    },
    read: (page) => page.evaluate(readForm),
  };
};

/**
 * 페이지 안에서 실행한다: `name` 속성을 경로로 삼아 화면 값을 돌려준다. `college[0].academyName`은
 * `college.0.academyName`이다. 확장이 모르는 칸도 이름이 있으면 읽는다. 숨었거나 잠긴 칸은 `{ off, value }`다.
 */
function readForm() {
  const text = (element) => element?.textContent.replace(/\s+/g, " ").trim();
  const labelOf = (element) => text([...(element.labels ?? [])].at(-1)) ?? "";
  const form = {};
  const groups = Map.groupBy(
    document.querySelectorAll("section.writeResume [name]"),
    (element) => element.name,
  );
  for (const [name, elements] of groups) {
    // 코드와 순번은 사이트가 고른 값에 붙이는 숨은 값이다. 우편번호는 숨은 칸의 값이 글자로 보인다.
    const [element] = elements;
    const hidden = element.type === "hidden";
    if (!name || (hidden && !/Name$|zipCode$|pictureFile$/.test(name)))
      continue;
    const choice = /^(radio|checkbox)$/.test(element.type);
    const value = choice
      ? elements
          .filter((one) => one.checked)
          .map(labelOf)
          .join(", ")
      : element.matches("select")
        ? element.value && text(element.selectedOptions[0])
        : element.value;
    const box = hidden || choice ? element.parentElement : element;
    const off = !box.checkVisibility()
      ? "숨김"
      : elements.every((one) => one.disabled)
        ? "잠김"
        : undefined;
    const path = name.replace(/\[(\d+)\]/g, ".$1").split(".");
    const last = path.pop();
    let row = form;
    for (const key of path) row = row[key] ??= {};
    row[last] = off ? { off, value } : value;
  }
  form.openPopups = document.querySelectorAll("#searchAppAdressForm").length;
  return form;
}
