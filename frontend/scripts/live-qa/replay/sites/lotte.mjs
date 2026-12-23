// 롯데그룹 통합 채용: 서버는 화면 뼈대와 양식 조각만 주고 나머지는 브라우저가 그린다.
import { HTML_TYPE } from "../snapshot.mjs";

const NOTICE = "22028482";
const WRITE = `/apply/write/${NOTICE}`;
const DETAIL = `/apply/write/detail/${NOTICE}`;
const SEARCH = /^\/apply\/(search\w+|getlang\w+)$/;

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
      if (search)
        return snapshots.search(
          ["lotte", "shared", "searches"],
          search[1],
          body,
        );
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

/** 페이지 안에서 실행한다: 이력사항 칸의 화면 값을 사람이 읽는 이름으로 돌려준다. */
function readHistory() {
  const rows = (name) => [
    ...document.querySelectorAll(`fieldset.form-field-body[name="${name}"]`),
  ];
  const value = (row, name) =>
    row.querySelector(`[name="${name}"]:is(input, textarea)`)?.value;
  const chosen = (row, name) =>
    row
      .querySelector(`div.select-custom-group[name="${name}"] > select`)
      ?.selectedOptions[0]?.textContent.trim();
  const month = (row, name) =>
    row.querySelector(`div[name="${name}"] input`)?.value;
  const visible = (element) => !!element?.getClientRects().length;
  const school = (row, prefix) => {
    const area = row.querySelector(`[name="${prefix}Domastic"]`);
    return {
      school: area?.querySelector('input[name="schnmfull"]')?.value,
      major: area?.querySelector('input[name="majornmfull"]')?.value,
      start: month(row, "entyyyymm"),
      end: month(row, "gradyyyymm"),
      admission: chosen(row, "enttypecd"),
      completion: chosen(row, "gradtypecd"),
      gpa: value(row, "creditavgpoint"),
      gpaScale: row
        .querySelector(`div[name="${prefix}Common2"] select`)
        ?.selectedOptions[0]?.textContent.trim(),
      credits: value(row, "finishpoint"),
      thesisTitle: value(row, "thesistitle"),
      thesisSummary: value(row, "thesissummary"),
    };
  };
  const highSchool = document.querySelector(
    "div.form-field.ancestor > fieldset",
  );
  const college = document.querySelector('div[name="collage"] > fieldset');
  return {
    finalEducation: document
      .querySelector("#edulvlcd")
      .selectedOptions[0].textContent.trim(),
    highSchool: {
      school: highSchool.querySelector(
        '[name="hsDomastic"] input[name="schnmfull"]',
      ).value,
      end: highSchool.querySelector(
        '[name="hsDomastic"] div[name="gradyyyymm"] input',
      ).value,
      region: chosen(highSchool, "location"),
      overseasSchool: highSchool.querySelector(
        '[name="hsOversea"] input[name="schnmfull"]',
      ).value,
    },
    noCollege: document.querySelector('input[name="collageEnable"]').checked,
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
}
