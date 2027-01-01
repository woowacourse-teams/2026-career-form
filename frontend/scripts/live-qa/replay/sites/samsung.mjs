// 삼성 채용 경력 지원서: 화면은 브라우저가 그리고, 단계별 답변과 선택 목록은 API가 준다.
/* global jQuery */
import { HTML_TYPE, JSON_TYPE } from "../snapshot.mjs";

const HOST = "www.samsungcareers.com";
const ADDRESS_HOST = "business.juso.go.kr";
const FORM = "/resume/modify";
const SEARCHES = ["samsung", "shared", "searches"];
/** 공용 가짜 프로필과 같은 사람. 사이트는 회원 정보의 이름을 미리 적어 둔다. */
const MEMBER = { name: "김가상", name1: "가상", name2: "김" };

export function samsung(snapshots) {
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
      if (url.pathname === "/api/getCodeData")
        return snapshots.search(SEARCHES, "getCodeData", body);
      // 저장(/api/resume/save), 파일(/api/resumeFile), 제출은 답하지 않아 저장본에 없는 요청으로 실패한다.
      const answer = /^\/api\/(Common|resumeData)\/(\w+)$/.exec(url.pathname);
      if (answer) {
        const saved = JSON.parse(definition(`${answer[1]}_${answer[2]}.json`));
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
      await page.locator("#loading").waitFor({ state: "hidden" });
    },
    read: (page) => page.evaluate(readBasic),
  };
}

/**
 * 페이지 안에서 실행한다: 기본인적사항 칸의 화면 값을 사람이 읽는 이름으로 돌려준다. 숨었거나 잠긴
 * 칸은 `{ off: 까닭, value }`다. 이름을 적어 두지 않은 칸은 id 아래에 둔다.
 */
function readBasic() {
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
  };
  const form = {};
  for (const control of document.querySelectorAll(
    '#contents :is(input:not([type="hidden"]), select, textarea)',
  )) {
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
      // 저장할 때 보내는 값은 화면 글자가 아니라 사이트가 따로 기억하는 코드다.
      const code = jQuery(control).data("selected") || "";
      if (code !== control.value) value = `${value} (저장 코드 ${code})`;
    }
    const off = !shown.getClientRects().length
      ? "숨김"
      : control.disabled && "잠김";
    form[names[control.id] ?? control.id] = off ? { off, value } : value;
  }
  return form;
}
