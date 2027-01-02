// 삼성 채용 경력 지원서: 화면은 브라우저가 그리고, 단계별 답변과 선택 목록은 API가 준다.
/* global jQuery */
import { HTML_TYPE, JSON_TYPE } from "../snapshot.mjs";

const HOST = "www.samsungcareers.com";
const ADDRESS_HOST = "business.juso.go.kr";
const FORM = "/resume/modify";
const SEARCHES = ["samsung", "shared", "searches"];
/** 공용 가짜 프로필과 같은 사람. 사이트는 회원 정보의 이름을 미리 적어 둔다. */
const MEMBER = { name: "김가상", name1: "가상", name2: "김" };

/** 단계마다 마지막에 오는 목록과 단추. 이 둘이 보이면 화면이 다 그려진 것이다. */
const STEPS = {
  car_schl: ["#grad", "#education-button"],
  car_carr: ["#etscdDeropdown", "#militaryDropdown-button"],
  car_cert: [undefined, "#addEtcBtn"],
};

/** `step`은 여는 단계다. 바뀐 내용이 없으면 사이트가 저장하지 않고 다음 단계로 간다. */
export const samsung =
  (step = "car_basic") =>
  (snapshots) => {
    const assets = snapshots.assets("samsung", "shared", "assets");
    const definition = (file) =>
      snapshots.text("samsung", "samsung-electronics", "definition", file);
    const json = (value) => ({
      body: JSON.stringify(value),
      contentType: JSON_TYPE,
    });
    return {
      url: `https://${HOST}${FORM}`,
      respond({ url, body }) {
        if (url.hostname === ADDRESS_HOST)
          return snapshots.search(
            SEARCHES,
            "address",
            new URLSearchParams(body).get("keyword"),
          );
        if (url.hostname !== HOST) return undefined;
        if (url.pathname === FORM)
          return { body: definition("shell.html"), contentType: HTML_TYPE };
        if (url.pathname === "/api/getCodeData") {
          // 검색어가 있으면 목록표에서, 목록을 통째로 부르면 요청 본문으로 찾는다.
          const { keyword, ...list } = JSON.parse(body);
          const name = Object.entries(list).map((pair) => pair.join("="));
          return keyword
            ? snapshots.list(["samsung", "shared"], name.join("&"), keyword)
            : snapshots.search(SEARCHES, "getCodeData", body);
        }
        // 저장(/api/resume/save), 파일(/api/resumeFile), 제출은 답하지 않아 저장본에 없는 요청으로 실패한다.
        const answer = /^\/api\/(Common|resumeData)\/(\w+)$/.exec(url.pathname);
        if (answer) {
          const saved = JSON.parse(
            definition(`${answer[1]}_${answer[2]}.json`),
          );
          return json(
            answer[2] === "basic"
              ? { ...saved, basic: { ...saved.basic, ...MEMBER } }
              : saved,
          );
        }
        return assets(url.pathname);
      },
      // 로그인 확인, 방문 통계는 양식과 무관하다.
      ignores: (url) => ![HOST, ADDRESS_HOST].includes(url.hostname),
      async open(page) {
        // 목록이 모두 온 뒤에 단추가 생긴다. 휴대폰 국가번호의 목록이 가장 길다.
        await page.waitForFunction(
          () => document.querySelector("#mptelcountry")?.options.length > 100,
        );
        await page.locator("#telcountry-button").waitFor();
        const loading = page.locator("#loading");
        await loading.waitFor({ state: "hidden" });
        const steps = Object.keys(STEPS);
        for (const next of steps.slice(0, steps.indexOf(step) + 1)) {
          const [list, button] = STEPS[next];
          await page.evaluate(() => jQuery(window).trigger("resetDomChange"));
          await page.locator("#nextBtn").click();
          await page
            .locator(`#remoteSideBar li.current[data-target="${next}"]`)
            .waitFor();
          if (list)
            await page.waitForFunction(
              (selector) =>
                document.querySelector(selector)?.options.length > 1,
              list,
            );
          await page.locator(button).waitFor();
          await loading.waitFor({ state: "hidden" });
        }
      },
      read: (page) => page.evaluate(readStep),
    };
  };

/**
 * 페이지 안에서 실행한다: 지금 단계의 화면 값을 사람이 읽는 이름으로 돌려준다. 숨었거나 잠긴 칸은
 * `{ off: 까닭, value }`다. 표의 줄은 `학력`, `경력`, `어학`, `자격증` 아래에 머리글 이름으로 두고, 이름을 적어 두지 않은 칸은
 * id나 name 아래에 둔다.
 */
function readStep() {
  const names = {
    name: "지원자",
    name2: "국문 성",
    name1: "국문 이름",
    ename2: "영문 성",
    ename1: "영문 이름",
    rsctypecd: "현재 상태",
    disabilitycd: "장애 여부",
    disabilitygrdcd: "장애정도",
    vetcd: "보훈구분",
    vetno: "보훈번호",
    zipcd1: "우편번호",
    addr1: "주소",
    addr2: "나머지 주소",
    mptelcountry: "휴대폰 국가번호",
    mptel: "휴대폰 번호",
    telcountry: "전화번호 국가번호",
    tel: "전화번호",
    education: "최종학력",
    schl: "고등학교",
    grad: "고등학교 졸업구분",
    entym: "고등학교 입학년월",
    gradym: "고등학교 졸업년월",
    masconstnm: "세부전공",
    masthesis: "논문제목",
    schlact: "학업과정 중 특기사항",
    militaryDropdown: "병역사항",
    etscdDeropdown: "병역구분",
    milcdDropdown: "군별구분",
    rankcdDropdown: "제대계급",
    milstartdt: "병역 시작일",
    milenddt: "병역 종료일",
    milrmkArea: "주요활동사항",
    milreason: "면제사유",
  };
  const form = {};
  const rows = new Map();
  for (const [title, table] of [
    ["학력", "#educationForm"],
    ["경력", "#careersForm"],
    ["어학", "#bl_flpts"],
    ["자격증", "#etcForm"],
  ]) {
    const found = [...document.querySelectorAll(`${table} tr.formBox`)];
    for (const row of found) rows.set(row, {});
    if (found.length) form[title] = found.map((row) => rows.get(row));
  }
  /** 화면 글자와 사이트가 저장할 때 보내는 코드가 어긋나면 값에 드러낸다. */
  const withCode = (value, code, ok) =>
    ok ? value : `${value} (저장 코드 ${code})`;
  for (const control of document.querySelectorAll(
    '#contents :is(input:not([type="hidden"]), select, textarea)',
  )) {
    if (control.closest(".dropSearchWrap")) continue;
    if (control.type === "file") {
      const area = control.closest(".full");
      if (area.getClientRects().length)
        form["전공 소개서"] = area.querySelector(".attachedFile")
          ? "첨부함"
          : "";
      continue;
    }
    if (control.closest(".fileWrap")) continue;
    if (control.type === "radio") {
      if (control.checked)
        form["국내·해외"] = control.nextElementSibling.textContent.trim();
      continue;
    }
    let value = control.value;
    let shown = control;
    if (control.matches("select")) {
      shown = document.getElementById(`${control.id}-button`);
      value = value && control.selectedOptions[0].textContent.trim();
      const code = jQuery(control).data("selected") || "";
      value = withCode(value, code, code === control.value);
    } else if (control.closest(".input.search")) {
      // 빈 어학종류에는 코드 자리에 목록의 이름이 들어 있다.
      const code = (jQuery(control).data("value") || "").replace("lang2cd", "");
      value = withCode(value, code, !code === !value);
    }
    const row = rows.get(control.closest("tr.formBox"));
    if (row) {
      const cell = control.closest("td");
      const head = cell.closest("table").querySelectorAll("th")[cell.cellIndex];
      // 검색해서 고르는 칸은 늘 잠겨 있지만 지원자가 채우는 칸이다.
      const title = head.textContent.trim();
      // 점수와 만점은 한 열에 있다.
      row[title] = title in row ? `${row[title]}/${value}` : value;
      continue;
    }
    const off = !shown.getClientRects().length
      ? "숨김"
      : control.disabled && "잠김";
    const name = names[control.id] ?? names[control.name];
    form[name ?? (control.id || control.name)] = off ? { off, value } : value;
  }
  return form;
}
