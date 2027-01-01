// 커리어링크: 여러 회사가 하위 도메인만 바꿔 쓴다. 화면은 브라우저가 그리고, 지원서와 목록은 API가 준다.
import { JSON_TYPE } from "../snapshot.mjs";

const API = "api.inhr.co.kr";
const reply = (data) => ({
  body: JSON.stringify({ code: "0000", message: "성공", data }),
  contentType: JSON_TYPE,
});
/** 목록 파일 이름: 경로와 요청 본문의 이름·값을 밑줄로 잇는다. */
const listName = (path, body) =>
  `${path}_${Object.entries(JSON.parse(body || "{}"))
    .flat()
    .join("_")}_`.replace(/[^0-9A-Za-z가-힣]+/g, "_");

export const careerlink = (company) => (snapshots) => {
  const host = `${company}.careerlink.kr`;
  const assets = snapshots.responses(
    company,
    ["careerlink", company, "assets"],
    ["careerlink", "shared", "assets"],
  );
  // 공고 번호는 아무 숫자나 된다. 목록 파일 이름에 남은 0000과 맞춘다.
  const url = `https://${host}/jobs/apply?coNo=0000&rcrtNo=0000`;
  const definition = JSON.parse(
    snapshots.text("careerlink", company, "definition.json"),
  );
  // 로그인 화면을 넘기는 쿠키. 이름의 번호는 저장한 화면의 회사 정보에 있다.
  const group = /"grpCoNo":"(\w+)"/.exec(assets(new URL(url)).body)[1];
  const list = (name) => {
    const parts = ["careerlink", "shared", "lists", `${name}.json`];
    return snapshots.exists(...parts)
      ? { body: snapshots.text(...parts), contentType: JSON_TYPE }
      : undefined;
  };
  // 입력 창의 저장은 구역의 줄 전체를 보낸다. 받은 줄을 지원서에 붙여 돌려준다.
  const rows = {};
  return {
    url,
    // 항목마다 입력 창을 열고 저장해 다른 사이트보다 오래 걸린다. 가장 긴 시나리오가 이 PC에서 혼자
    // 돌 때 1분쯤 걸리고, 두 시나리오가 함께 돌거나 CI가 느린 날을 생각해 기본 120초보다 길게 둔다.
    runLimitMs: 180_000,
    async prepare(context) {
      await context.addCookies([
        {
          name: `CAREERLINK_SITE_${group}`,
          value: JSON.stringify({
            atData: "fake",
            rtData: "fake",
            memNo: "fake",
            nonMemberYn: "N",
          }),
          domain: host,
          path: "/",
        },
      ]);
    },
    respond({ url, body }) {
      if (url.hostname !== API) return assets(url);
      const path = url.pathname;
      if (path === "/v1/apply/detail") return reply({ ...definition, ...rows });
      // 계정 정보는 저장하지 않았다. 이름, 휴대폰 번호, 이메일이 빈다.
      if (path === "/v1/member/profile") return reply({});
      // 임시저장(temp)과 최종 제출(final)은 답하지 않아 저장본에 없는 요청으로 실패한다.
      const save = /^\/v1\/apply\/(\w+)\/save$/.exec(path);
      if (save && !["temp", "final"].includes(save[1])) {
        Object.assign(rows, JSON.parse(body));
        return reply(null);
      }
      // 학교·전공(srch)과 회사(keyword)는 검색어로 찾고, 나머지는 목록을 통째로 부른다.
      const { srch, keyword, ...fixed } = JSON.parse(body || "{}");
      const word = srch ?? keyword;
      if (path.endsWith("/list") && word) {
        const query = new URLSearchParams(fixed).toString();
        return snapshots.list(
          ["careerlink", "shared"],
          query ? `${path} ${query}` : path,
          word,
        );
      }
      if (path.endsWith("/list")) return list(listName(path, body));
      return undefined;
    },
    // 글꼴, 방문 통계, 상담 창은 양식과 무관하다.
    ignores: (url) =>
      !/(^|\.)(careerlink\.kr|inhr\.co\.kr|kakao\.com|kakaocdn\.net)$/.test(
        url.hostname,
      ),
    async open(page) {
      await page.locator("#center-PSN_INFO").waitFor({ state: "attached" });
    },
    read: (page) => page.evaluate(readForm),
  };
};

/**
 * 페이지 안에서 실행한다: 인적사항 칸과 구역별 줄을 화면에 보이는 이름으로 돌려준다. 칸이 없으면
 * null이고, 숨었거나 잠긴 칸은 `{ off: 까닭, value }`다. 줄은 구역 제목 아래에 화면 순서대로 두고,
 * 이름(h6)과 기간, 상태, `항목: 값`을 읽는다.
 */
function readForm() {
  const text = (element) =>
    (element?.textContent ?? "")
      .replace(/\u200b/g, "")
      .replace(/\s+/g, " ")
      .trim();
  const one = (selector) => document.querySelector(selector);
  const seen = new Set();
  const cell = (element) => {
    if (!element) return null;
    seen.add(element);
    // 고르는 칸은 숨은 입력 바로 앞의 단추에 고른 값이 보인다.
    const button = element.previousElementSibling;
    const shown = button?.matches('[class*="Select-select"]')
      ? text(button)
      : element.value;
    const off = !element.getClientRects().length
      ? "숨김"
      : element.disabled && "잠김";
    return off ? { off, value: shown } : shown;
  };
  const value = (selector) => cell(one(selector));
  const pressedIn = (group) =>
    [...group.querySelectorAll('button[aria-pressed="true"]')]
      .map(text)
      .join(", ");
  const pressed = (code) => {
    const group = one(`#center-${code}`);
    if (!group) return null;
    seen.add(group);
    return pressedIn(group);
  };
  // 한문 이름 칸이 따로 없는 회사는 취미 칸(HOB)의 라벨을 바꿔 쓴다. 화면의 라벨로 읽는다.
  const hob = one("#center-HOB");
  const [enlisted = null, discharged = null] = [
    ...document.querySelectorAll('#center-MSRV input[placeholder^="YYYY"]'),
  ].map(cell);
  const BODY1 = 'p[class*="Typography-body1"]';
  // 값은 항목 바로 뒤에 있고, 긴 글은 구분선 제목 아래에 따로 있다(담당업무).
  const valueOf = (label) =>
    label.nextElementSibling?.matches(BODY1)
      ? label.nextElementSibling
      : label
          .closest('[class*="Divider-root"]')
          ?.nextElementSibling?.querySelector(BODY1);

  const rowOf = (row) => {
    const found = { 이름: text(row.querySelector("h6")) };
    const loose = [];
    for (const label of row.querySelectorAll('p[class*="Typography-body2"]')) {
      const shown = valueOf(label);
      if (shown) found[text(label)] = text(shown);
      else loose.push(label);
    }
    // 이름 없는 글은 묶음마다 잇는다: 기간(2012.03.02~2015.02.10)과 졸업, 편입 같은 상태
    const groups = [...new Set(loose.map((p) => p.parentElement))].map(
      (parent) =>
        [...parent.children]
          .filter((child) => loose.includes(child))
          .map(text)
          .join(""),
    );
    found.기간 = groups.find((group) => group.includes("~"));
    found.상태 =
      groups.filter((group) => !group.includes("~")).join(", ") || undefined;
    return found;
  };
  const sections = {};
  for (const card of document.querySelectorAll(
    '[id^="center-"][id$="_INFO"]',
  )) {
    const code = card.id.slice("center-".length);
    // 줄이 아니라 칸을 둔 구역은 아래에서 읽는다.
    if (
      [...card.querySelectorAll('[id^="center-"]')].some(
        (inner) => !inner.id.startsWith(card.id),
      )
    )
      continue;
    const content = card.querySelector('[class*="CardContent-root"]');
    // 학교 구역만 줄이 CardContent 바로 아래에 있다.
    const holder = /^(HISC|COLLEGE|UNIV|GRDSCL)_/.test(code)
      ? content
      : content?.firstElementChild;
    sections[text(card.querySelector('[class*="CardHeader-root"] p'))] = [
      ...(holder?.children ?? []),
    ].map(rowOf);
  }
  const checked = one('#center-QITM input[type="checkbox"]');
  if (checked) seen.add(checked);
  const form = {
    이름: value('input[name="APLT_NM"]'),
    "영문 이름": value('input[name="APLT_ENM"]'),
    "한문 이름": value('input[name="APLT_CNM"]'),
    ...(hob && {
      [text(hob.querySelector("label")).replace(/\s*\*$/, "")]:
        value('input[name="HOB"]'),
    }),
    "희망 연봉": value('input[name="HOPE_ANIC"]'),
    "직전 연봉": value('input[name="BEF_ANIC"]'),
    생년월일: value("#center-BYMD input"),
    성별: pressed("SEX_GBCD"),
    "휴대폰 번호": value('input[name="HP_NO"]'),
    이메일: value('input[name="EMAIL_GBCD"]'),
    국적: value("#center-NTNL input"),
    "긴급 연락처 국가번호": value('#center-EMGY_HP_NO input[role="combobox"]'),
    "긴급 연락처": value('input[name="emgy_hp_no"]'),
    우편번호: value('input[name="zip_no"]'),
    주소: value('input[name="adr"]'),
    상세주소: value('input[name="adr_ptc"]'),
    병역: pressed("MSRV"),
    군별: value('input[name="amft_gbcd"]'),
    계급: value('input[name="mlh_gbcd"]'),
    병과: value('#center-MSRV input[role="combobox"]'),
    입대날짜: enlisted,
    전역날짜: discharged,
    전역사유: value('input[name="dcms_rsn_gbcd"]'),
    면제사유: value('input[name="exmt_rsn"]'),
    "병역 확인": checked?.checked ?? null,
    "장애 정도": value('input[name="dsb_gbcd"]'),
    "장애 종류": value('input[name="dsb_ptc_gbcd"]'),
    "장애 등록번호": value('input[name="dsb_reg_no"]'),
    "보훈 관계": value('input[name="vtrn_rel_gbcd"]'),
    "보훈 번호": value('input[name="vtrn_reg_no"]'),
    "보훈 구분": value('input[name="vtrn_gbcd"]'),
    ...sections,
    openDialogs: document.querySelectorAll('[role="dialog"]').length,
  };
  // 위에서 이름을 적어 읽지 않은 칸은 화면의 라벨로 읽는다. 새 칸이 생겨도 빠지지 않는다.
  for (const group of document.querySelectorAll('[id^="center-"]')) {
    if (group.id.includes("_INFO")) continue;
    const label = (element) => text(element).replace(/\s*\*$/, "");
    const title = label(
      group.querySelector('p[class*="Typography-body"], label'),
    );
    const controls = [
      ...group.querySelectorAll('input:not([type="file"]), textarea'),
    ];
    for (const control of controls.filter((control) => !seen.has(control))) {
      const own = label(
        control.closest('[class*="FormControl-root"]')?.querySelector("label"),
      );
      form[own && own !== title ? `${title} ${own}` : title] = cell(control);
    }
    // 파일 칸은 첨부하면 안내 문구가 사라진다.
    if (group.querySelector('input[type="file"]'))
      form[controls.length ? `${title} 파일 첨부` : "사진"] =
        /파일을 첨부해 주세요|사진을 등록해 주세요/.test(text(group))
          ? ""
          : "첨부함";
    // 아직 열지 않은 묶음은 제목만 보인다.
    else if (!controls.length && !seen.has(group))
      form[title] = pressedIn(group);
  }
  return form;
}
