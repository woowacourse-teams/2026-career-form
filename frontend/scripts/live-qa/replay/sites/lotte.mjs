// 롯데그룹 통합 채용: 서버는 화면 뼈대와 양식 조각만 주고 나머지는 브라우저가 그린다.
import { HTML_TYPE } from "../snapshot.mjs";

const NOTICE = "22028482";
const WRITE = `/apply/write/${NOTICE}`;
const DETAIL = `/apply/write/detail/${NOTICE}`;
const SHARED = ["lotte", "shared"];
const SEARCH = /^\/apply\/(search\w+|getlang\w+|getOverseaMajor)$/;

/** 목록표의 이름과 검색어(또는 부모 값). 점수까지 보내는 어학 확인은 저장한 요청으로만 답한다. */
function listQuery(kind, sent) {
  const value = (...names) =>
    names.map((name) => sent.get(name)).find((found) => found !== null) ?? "";
  if (kind === "searchSchool")
    return [
      `${kind} schType=${value("schType")}&isLocal=${value("isLocal")}`,
      value("schKeywd"),
    ];
  if (kind === "getlangpointList")
    return [kind, `${value("langkindcd")}&${value("examcd")}`];
  return [kind, value("keywd", "schcd", "cddes1", "continentcd")];
}

export function lotte(snapshots) {
  const assets = snapshots.assets("lotte", "shared", "assets");
  const page = (file) => ({
    body: snapshots.text("lotte", "lotte-grs", "definition", file),
    contentType: HTML_TYPE,
  });
  return {
    url: `https://recruit.lotte.co.kr${WRITE}`,
    respond({ url, body }) {
      if (url.pathname === WRITE) return page("shell.html");
      if (url.pathname === DETAIL) return page("detail.html");
      const search = SEARCH.exec(url.pathname);
      if (search) {
        const sent = new URLSearchParams(body ?? "");
        return sent.has("point")
          ? snapshots.search([...SHARED, "searches"], search[1], body)
          : snapshots.list(SHARED, ...listQuery(search[1], sent));
      }
      if (url.pathname.endsWith("/jquery.mousewheel.min.js"))
        return {
          body: snapshots.text("lotte", "shared", "assets", "_mousewheel.js"),
          contentType: "application/javascript",
        };
      return assets(url.pathname);
    },
    // 봇 확인 스크립트와 아이콘은 양식과 무관하다.
    ignores: (url) => /^\/(Germitt|favicon)/.test(url.pathname),
    async open(page) {
      await page.locator('button[name="btnApplyForm"]').click();
      await page.locator("#step2").waitFor({ state: "attached" });
      // 이력사항 단계로 옮긴다. 저장은 일어나지 않는다.
      await page.locator("ul.tab-list > li[name='s2']").click();
      await page.locator("#step2.on").waitFor();
    },
    read: (page) => page.evaluate(readHistory),
  };
}

/**
 * 페이지 안에서 실행한다: 이력사항 칸의 화면 값을 사람이 읽는 이름으로 돌려준다. 숨었거나 잠긴 칸은
 * `{ off: 까닭, value }`다. 이름을 적어 두지 않은 칸은 화면이 붙인 이름(title) 아래에 화면 순서대로 둔다.
 */
function readHistory() {
  const visible = (element) => !!element?.getClientRects().length;
  const text = (element) => element.textContent.replace(/\s+/g, " ").trim();
  const seen = new Set();
  const read = (control) => {
    if (!control) return undefined;
    seen.add(control);
    const list = control.matches("select");
    // 펼침 목록의 첫째는 안내 문구다.
    const shown = !list
      ? control.value
      : control.selectedIndex > 0
        ? text(control.selectedOptions[0])
        : "";
    const off = !visible(list ? control.parentElement : control)
      ? "숨김"
      : control.disabled && "잠김";
    return off ? { off, value: shown } : shown;
  };
  const rows = (name) => [
    ...document.querySelectorAll(`fieldset.form-field-body[name="${name}"]`),
  ];
  const value = (row, name) =>
    read(row.querySelector(`[name="${name}"]:is(input, textarea)`));
  const chosen = (row, name) =>
    read(row.querySelector(`div.select-custom-group[name="${name}"] > select`));
  const month = (row, name) =>
    read(row.querySelector(`div[name="${name}"] input`));
  const school = (row, prefix) => {
    const area = row.querySelector(`[name="${prefix}Domastic"]`);
    return {
      school: read(area?.querySelector('input[name="schnmfull"]')),
      major: read(area?.querySelector('input[name="majornmfull"]')),
      start: month(row, "entyyyymm"),
      end: month(row, "gradyyyymm"),
      admission: chosen(row, "enttypecd"),
      completion: chosen(row, "gradtypecd"),
      gpa: value(row, "creditavgpoint"),
      gpaScale: read(row.querySelector(`div[name="${prefix}Common2"] select`)),
      credits: value(row, "finishpoint"),
      thesisTitle: value(row, "thesistitle"),
      thesisSummary: value(row, "thesissummary"),
    };
  };
  const highSchool = document.querySelector(
    "div.form-field.ancestor > fieldset",
  );
  const college = document.querySelector('div[name="collage"] > fieldset');
  const noCollege = document.querySelector('input[name="collageEnable"]');
  seen.add(noCollege);
  const form = {
    finalEducation: read(document.querySelector("#edulvlcd")),
    highSchool: {
      school: read(
        highSchool.querySelector('[name="hsDomastic"] input[name="schnmfull"]'),
      ),
      end: read(
        highSchool.querySelector(
          '[name="hsDomastic"] div[name="gradyyyymm"] input',
        ),
      ),
      region: chosen(highSchool, "location"),
      overseasSchool: read(
        highSchool.querySelector('[name="hsOversea"] input[name="schnmfull"]'),
      ),
    },
    noCollege: noCollege.checked,
    college: school(college, "col"),
    universities: rows("univ").map((row) => school(row, "univ")),
    masterShown: visible(
      document.querySelector('div.form-field[name="ms-group"]'),
    ),
    master: school(rows("ms")[0], "ms"),
    doctor: school(rows("dr")[0], "dr"),
    careers: rows("career").map((row) => ({
      company: value(row, "compnm"),
      status: chosen(row, "inofficecd"),
      start: value(row, "workstayyyymm"),
      end: value(row, "workendyyyymm"),
      reason: value(row, "changereason"),
      employment: chosen(row, "hiretypecd"),
      department: value(row, "deptnm"),
      work: value(row, "detaildesc"),
      grade: value(row, "jobgreadnm"),
      salary: value(row, "yearsalary"),
    })),
    projects: rows("project")
      .filter(visible)
      .map((row) => ({
        name: value(row, "projectnm"),
        work: value(row, "performdesc"),
        organization: value(row, "projectorgnm"),
        start: value(row, "workstayyyymm"),
        end: value(row, "workendyyyymm"),
        role: value(row, "role"),
      })),
    certificates: rows("licenseField").map((row) => ({
      name: value(row, "licensename"),
      issuer: value(row, "licenseorgnm"),
      date: value(row, "licensedate"),
      number: value(row, "input_licenseno"),
    })),
    languages: rows("languageField").map((row) => ({
      language: value(row, "langType"),
      test: value(row, "testNm"),
      score: value(row, "scoreVal"),
      date: value(row, "examDate"),
    })),
    openPopups: [...document.querySelectorAll("div.popup-container")].filter(
      visible,
    ).length,
  };
  const add = (name, shown) => (form[name] ??= []).push(shown);
  for (const control of document.querySelectorAll(
    '#step2 :is(input:not([type="hidden"], [type="file"]), textarea, div.select-custom-group > select)',
  )) {
    if (seen.has(control)) continue;
    if (control.matches('[type="radio"], [type="checkbox"]')) {
      const label = control.parentElement.querySelector("label");
      // 하나도 고르지 않은 라디오 묶음은 첫 단추가 대표한다.
      const mates = [...document.getElementsByName(control.name)];
      const alone =
        control.type === "checkbox" ||
        (mates[0] === control && !mates.some((mate) => mate.checked));
      if (!visible(label) || !(control.checked || alone)) continue;
      const choice = text(label);
      const place = label.title.replace(choice, "").trim();
      if (place) add(`${place} 국내·외 구분`, control.checked ? choice : "");
      else add(choice, control.checked ? "고름" : "");
      continue;
    }
    const button =
      control.matches("select") &&
      control.parentElement.querySelector(":scope > button");
    if (visible(button || control))
      add(button?.title || control.title || control.name, read(control));
  }
  return form;
}
