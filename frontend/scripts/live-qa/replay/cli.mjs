// 저장본 검사: 저장해 둔 채용 사이트 화면에 확장을 실행하고 정답표와 비교한다.
import { parseArgs } from "node:util";
import { resolve } from "node:path";
import { openReplayBrowser, runAutofill, serveSnapshot } from "./browser.mjs";
import { grade } from "./grade.mjs";
import * as careerlinkScenarios from "./scenarios/careerlink.mjs";
import * as mrs2Scenarios from "./scenarios/hplace-mrs2.mjs";
import * as hplaceScenarios from "./scenarios/hplace-v1.mjs";
import { scenarios as lotteHistory } from "./scenarios/lotte-history.mjs";
import * as samsungScenarios from "./scenarios/samsung.mjs";
import { careerlink } from "./sites/careerlink.mjs";
import { hplaceV1 } from "./sites/hplace-v1.mjs";
import { hplaceMrs2 } from "./sites/hplace-mrs2.mjs";
import { lotte } from "./sites/lotte.mjs";
import { samsung } from "./sites/samsung.mjs";
import { snapshotReader } from "./snapshot.mjs";

const SUITES = {
  "samsung-basic": { site: samsung(), scenarios: samsungScenarios.basic },
  "samsung-education": {
    site: samsung("car_schl"),
    scenarios: samsungScenarios.education,
  },
  "samsung-career": {
    site: samsung("car_carr"),
    scenarios: samsungScenarios.careers,
  },
  "samsung-certificate": {
    site: samsung("car_cert"),
    scenarios: samsungScenarios.certificates,
  },
  "lotte-history": { site: lotte, scenarios: lotteHistory },
  "hplace-v1-basic": {
    site: hplaceV1("wonik", 1),
    scenarios: hplaceScenarios.basic,
  },
  "hplace-v1-history": {
    site: hplaceV1("wonik", 2),
    scenarios: hplaceScenarios.history,
  },
  "hplace-v1-extra": {
    site: hplaceV1("wonik", 3),
    scenarios: hplaceScenarios.extra,
  },
  "hplace-v1-glovis-basic": {
    site: hplaceV1("glovis", 1),
    scenarios: hplaceScenarios.glovisBasic,
  },
  "hplace-v1-glovis-history": {
    site: hplaceV1("glovis", 2),
    scenarios: hplaceScenarios.glovisHistory,
  },
  "hplace-v1-glovis-extra": {
    site: hplaceV1("glovis", 3),
    scenarios: hplaceScenarios.extra,
  },
  "hplace-mrs2-gsenc-basic": {
    site: hplaceMrs2("gsenc", 1),
    scenarios: mrs2Scenarios.gsencBasic,
  },
  "hplace-mrs2-ahnlab-basic": {
    site: hplaceMrs2("ahnlab", 1),
    scenarios: mrs2Scenarios.ahnlabBasic,
  },
  "hplace-mrs2-gsenc-history": {
    site: hplaceMrs2("gsenc", 2),
    scenarios: mrs2Scenarios.gsencHistory,
  },
  "hplace-mrs2-gsenc-extra": {
    site: hplaceMrs2("gsenc", 3),
    scenarios: mrs2Scenarios.gsencExtra,
  },
  "hplace-mrs2-ahnlab-history": {
    site: hplaceMrs2("ahnlab", 2),
    scenarios: mrs2Scenarios.ahnlabHistory,
  },
  "hplace-mrs2-ahnlab-extra": {
    site: hplaceMrs2("ahnlab", 3),
    scenarios: mrs2Scenarios.ahnlabExtra,
  },
  "careerlink-hanjucorp": {
    site: careerlink("hanjucorp"),
    scenarios: careerlinkScenarios.hanjucorp,
  },
  "careerlink-semes": {
    site: careerlink("semes"),
    scenarios: careerlinkScenarios.semes,
  },
  "careerlink-kbam": {
    site: careerlink("kbam"),
    scenarios: careerlinkScenarios.kbam,
  },
};

const { values: options } = parseArgs({
  options: {
    snapshots: { type: "string", default: process.env.SITE_SNAPSHOTS },
    extension: { type: "string", default: ".output/chrome-mv3" },
    suite: { type: "string", multiple: true },
    jobs: { type: "string", default: "2" },
    show: { type: "boolean", default: false },
    screenshots: { type: "string" },
  },
});
if (!options.snapshots) {
  console.error("site-snapshots 저장소의 위치를 --snapshots로 알려 주세요.");
  process.exit(2);
}
const unknown = options.suite?.filter((suite) => !SUITES[suite]) ?? [];
if (unknown.length) {
  console.error(`없는 묶음: ${unknown}. 있는 묶음: ${Object.keys(SUITES)}`);
  process.exit(2);
}

const snapshots = snapshotReader(resolve(options.snapshots));

async function check({ suite, name, site, scenario }) {
  const browser = await openReplayBrowser({
    extension: resolve(options.extension),
    profile: scenario.profile,
    show: options.show,
  });
  try {
    const missed = await serveSnapshot(browser.context, site);
    await site.prepare?.(browser.context);
    const page = await browser.context.newPage();
    await page.goto(site.url);
    await site.open(page);
    await scenario.before?.(page);
    const { pending } = await runAutofill({
      worker: browser.worker,
      page,
      limitMs: site.runLimitMs,
    });
    const result = grade(scenario, {
      ...(await site.read(page)),
      // 최대 개수를 넘어 칸이 없는 항목은 구역과 이유로 비교한다.
      pending: pending.map(
        ({ label, category, guidance }) => label ?? `${category}: ${guidance}`,
      ),
    });
    if (options.screenshots)
      await page.screenshot({
        path: resolve(options.screenshots, `${suite}-${name}.png`),
        fullPage: true,
      });
    return { ...result, missed: [...new Set(missed)] };
  } finally {
    await browser.close();
  }
}

const show = JSON.stringify;
function report({ suite, name }, result) {
  console.log(`\n[${suite}] ${name}`);
  if (result.error) return console.log(`  실패: ${result.error}`);
  const right = result.total - result.wrong.length - result.known.length;
  console.log(`  정답 ${right}/${result.total}`);
  for (const cell of result.wrong)
    console.log(
      `  틀림 ${cell.path}: 기대 ${show(cell.expected)}, 화면 ${show(cell.actual)}`,
    );
  for (const cell of result.known)
    console.log(`  알려진 버그 ${cell.issue} ${cell.path}`);
  for (const cell of result.fixed)
    console.log(
      `  고쳐짐 ${cell.issue} ${cell.path}: 정답표의 known에서 지워 주세요.`,
    );
  for (const cell of result.unanswered)
    console.log(
      `  정답 없음 ${cell.path}: 화면 ${show(cell.value)}. 정답이나 비워 두는 이유를 적어 주세요.`,
    );
  for (const name of result.unused)
    console.log(
      `  맞지 않는 이유 ${name}: 화면에 없거나 정답이 이미 있습니다.`,
    );
  for (const request of result.missed)
    console.log(`  저장본에 없는 요청 ${request}`);
}

const started = Date.now();
const queue = Object.entries(SUITES)
  .filter(([suite]) => !options.suite || options.suite.includes(suite))
  .flatMap(([suite, { site, scenarios }]) =>
    Object.entries(scenarios).map(([name, scenario]) => ({
      suite,
      name,
      site: site(snapshots),
      scenario,
    })),
  );
const total = queue.length;
let failed = 0;
await Promise.all(
  Array.from({ length: Number(options.jobs) }, async () => {
    for (let job = queue.shift(); job; job = queue.shift()) {
      // Playwright 오류의 둘째 줄부터는 사이트 화면 조각이 섞인다. 공개 로그에는 첫 줄만 남긴다.
      const result = await check(job).catch((error) => ({
        error: error.message.split("\n")[0],
      }));
      if (
        result.error ||
        result.wrong.length ||
        result.fixed.length ||
        result.unanswered.length ||
        result.unused.length ||
        result.missed.length
      )
        failed++;
      report(job, result);
    }
  }),
);
const seconds = Math.round((Date.now() - started) / 1000);
console.log(`\n시나리오 ${total}개 중 ${total - failed}개 통과 (${seconds}초)`);
process.exitCode = failed ? 1 : 0;
