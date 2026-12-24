// CF-600 증거 사진(저장소에 넣지 않는 임시 도구): 원익큐엔씨와 현대글로비스 1단계 저장본을 가짜 프로필로
// 자동 기입하고 정답표와 비교한 뒤, 확장 패널을 떼고 전체 화면을 찍는다.
import { writeFile } from "node:fs/promises";

const tree = process.env.TREE;
const base = `${tree}/frontend/scripts/live-qa/replay`;
const { openReplayBrowser, runAutofill, serveSnapshot } = await import(
  `${base}/browser.mjs`
);
const { grade } = await import(`${base}/grade.mjs`);
const { basic, glovisBasic } = await import(`${base}/scenarios/hplace-v1.mjs`);
const { hplaceV1 } = await import(`${base}/sites/hplace-v1.mjs`);
const { snapshotReader } = await import(`${base}/snapshot.mjs`);

const [snapshots, out] = process.argv.slice(2);
const shots = [
  ["wonik-all", "wonik", basic["모든 칸과 현주소"]],
  [
    "wonik-exempt-eligible",
    "wonik",
    basic["면제, 장애와 보훈 대상, 빈 상세주소"],
  ],
  ["glovis-all", "glovis", glovisBasic["모든 칸과 현주소"]],
  ["glovis-no-result", "glovis", glovisBasic["검색 결과가 없는 주소"]],
  ["glovis-two-results", "glovis", glovisBasic["같은 도로명이 둘인 주소"]],
];
let code = 0;
for (const [name, company, scenario] of shots) {
  if (!scenario) throw new Error(`시나리오가 없다: ${name}`);
  const site = hplaceV1(company, 1)(snapshotReader(snapshots));
  const browser = await openReplayBrowser({
    extension: `${tree}/frontend/.output/chrome-mv3`,
    profile: scenario.profile,
  });
  try {
    const missed = await serveSnapshot(browser.context, site);
    const page = await browser.context.newPage();
    await page.goto(site.url);
    await site.open(page);
    const state = await runAutofill({ worker: browser.worker, page });
    const result = grade(scenario, {
      ...(await site.read(page)),
      pending: state.pending.map(
        ({ label, category, guidance }) => label ?? `${category}: ${guidance}`,
      ),
    });
    // 값을 다 읽은 뒤 확장 패널을 떼고, 창을 화면 높이만큼 늘려 고정 막대가 칸 위에 오지 않게 한다.
    // 패널은 자기 스타일이 우선이라 display로는 숨겨지지 않는다.
    await page.evaluate(() => {
      document.querySelector("career-form-profile-panel").remove();
      window.scrollTo(0, 0);
    });
    const height = await page.evaluate(
      () => document.documentElement.scrollHeight,
    );
    await page.setViewportSize({ width: 1440, height });
    await page.evaluate(() => window.scrollTo(0, 0));
    await page.screenshot({ path: `${out}/${name}.png`, fullPage: true });
    const record = {
      counts: state.counts,
      pending: state.pending,
      total: result.total,
      wrong: result.wrong,
      known: result.known,
      fixed: result.fixed,
      missed: [...new Set(missed)],
    };
    await writeFile(`${out}/${name}.json`, JSON.stringify(record, null, 2));
    console.log(
      `${name}: 정답표 ${record.total}칸, 틀림 ${record.wrong.length}, 알려진 버그 ${record.known.length}, 고쳐짐 ${record.fixed.length}, 저장본에 없는 요청 ${record.missed.length}, 확인 필요 ${state.pending.map(({ label }) => label).join(", ") || "없음"}`,
    );
    if (record.wrong.length || record.fixed.length || record.missed.length)
      code = 1;
  } finally {
    await browser.close();
  }
}
process.exit(code);
