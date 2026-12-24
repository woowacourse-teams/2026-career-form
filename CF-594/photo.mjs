// CF-594 증거 사진(저장소에 넣지 않는 임시 도구): 현대글로비스 학력·경력 저장본을 가짜 프로필로
// 자동 기입하고, 결과 화면 상태를 적은 뒤 확장 패널을 숨기고 전체 화면을 찍는다.
import { writeFile } from "node:fs/promises";

const tree = process.env.TREE;
const base = `${tree}/frontend/scripts/live-qa/replay`;
const { openReplayBrowser, runAutofill, serveSnapshot } = await import(
  `${base}/browser.mjs`
);
const { grade } = await import(`${base}/grade.mjs`);
const { glovisHistory } = await import(`${base}/scenarios/hplace-v1.mjs`);
const { hplaceV1 } = await import(`${base}/sites/hplace-v1.mjs`);
const { snapshotReader } = await import(`${base}/snapshot.mjs`);

const [snapshots, out] = process.argv.slice(2);
const site = hplaceV1("glovis", 2)(snapshotReader(snapshots));
const scenario = glovisHistory["학력과 경력"];
const browser = await openReplayBrowser({
  extension: `${tree}/frontend/.output/chrome-mv3`,
  profile: scenario.profile,
});
let code = 1;
try {
  const missed = await serveSnapshot(browser.context, site);
  const page = await browser.context.newPage();
  await page.goto(site.url);
  await site.open(page);
  // SHAPE: 회사명 줄에 입력을 하나 더 넣거나(two-inputs) 빼고(no-input) 결과 화면을 본다.
  const shape = process.env.SHAPE ?? "";
  if (shape) {
    await page.getByRole("button", { name: "직장경력", exact: true }).click();
    await page.waitForFunction(() =>
      Array.from(document.querySelectorAll('#root span[aria-hidden="true"]')).some(
        (s) => s.textContent.trim() === "회사명",
      ),
    );
    await page.evaluate((shape) => {
      const title = Array.from(
        document.querySelectorAll('#root span[aria-hidden="true"]'),
      ).find((s) => s.textContent.trim() === "회사명");
      const input = title.parentElement.querySelector("input");
      if (shape === "two-inputs")
        input.insertAdjacentHTML("afterend", '<input type="text">');
      else input.remove();
    }, shape);
  }
  const state = await runAutofill({ worker: browser.worker, page });
  if (shape) {
    await page.screenshot({ path: `${out}/glovis-${shape}-panel.png` });
    const company = await page.evaluate(() => {
      const title = Array.from(
        document.querySelectorAll('#root span[aria-hidden="true"]'),
      ).find((s) => s.textContent.trim() === "회사명");
      return Array.from(title.parentElement.querySelectorAll("input")).map(
        (i) => i.value,
      );
    });
    const record = { shape, counts: state.counts, pending: state.pending, company };
    await writeFile(`${out}/glovis-${shape}.json`, JSON.stringify(record, null, 2));
    console.log(JSON.stringify(record, null, 2));
    // 결과 화면은 프로필 항목 이름(직장명)으로 적는다.
    code = state.pending.some(
      (p) => p.category === "직장경력" && p.label === "직장명",
    ) &&
      company.every((v) => v === "")
      ? 0
      : 1;
    process.exitCode = code;
    throw Object.assign(new Error("shape-done"), { shapeDone: true });
  }
  const result = grade(scenario, {
    ...(await site.read(page)),
    pending: state.pending.map(
      ({ label, category, guidance }) => label ?? `${category}: ${guidance}`,
    ),
  });
  // 결과 화면(확장 패널)이 보이는 사진 한 장.
  await page.screenshot({ path: `${out}/glovis-history-panel.png` });
  // 확장 패널을 숨기고, 창을 화면 높이만큼 늘려 고정 막대가 칸 위에 오지 않게 한다.
  await page.evaluate(() => {
    for (const panel of document.querySelectorAll(
      "career-form-in-page-panel, career-form-profile-panel, career-form-side-panel-launcher",
    ))
      panel.style.setProperty("display", "none", "important");
    window.scrollTo(0, 0);
  });
  // 값 없는 구조(로컸에만 둠): 행 제목 span이 부모의 첫 자식인지(확장이 행으로 읽는 조건).
  const rows = await page.evaluate(() =>
    Array.from(document.querySelectorAll('#root span[aria-hidden="true"]')).map(
      (span) => [
        span.textContent.replace(/\s+/g, " ").trim(),
        span.parentElement.tagName,
        span.parentElement.firstElementChild === span,
      ],
    ),
  );
  await writeFile(`${out}/rows-local.json`, JSON.stringify(rows));
  const height = await page.evaluate(
    () => document.documentElement.scrollHeight,
  );
  await page.setViewportSize({ width: 1440, height });
  await page.evaluate(() => window.scrollTo(0, 0));
  await page.screenshot({ path: `${out}/glovis-history-full.png`, fullPage: true });
  const record = {
    counts: state.counts,
    pending: state.pending,
    total: result.total,
    wrong: result.wrong,
    known: result.known,
    fixed: result.fixed,
    missed: [...new Set(missed)],
  };
  await writeFile(`${out}/glovis-history.json`, JSON.stringify(record, null, 2));
  console.log(JSON.stringify(record, null, 2));
  code = result.wrong.length || record.missed.length ? 1 : 0;
} catch (error) {
  if (!error.shapeDone) throw error;
} finally {
  await browser.close();
}
process.exit(code);
