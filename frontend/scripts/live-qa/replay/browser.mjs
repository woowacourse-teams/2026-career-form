// 저장본 검사용 브라우저: 외부 접속을 막은 임시 Chromium에 빌드한 확장과 가짜 프로필을 넣는다.
/* global chrome */
import { mkdtemp, rm } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { chromium } from "playwright";
import { panelFailureCode, panelState } from "../page/panel.mjs";

const LOCAL = /^(localhost|127\.0\.0\.1)$/;
const RUN_LIMIT_MS = 120_000;

export async function openReplayBrowser({ extension, profile, show = false }) {
  const directory = await mkdtemp(join(tmpdir(), "career-form-replay-"));
  const context = await chromium.launchPersistentContext(directory, {
    channel: "chromium",
    headless: !show,
    viewport: { width: 1440, height: 1000 },
    args: [
      `--disable-extensions-except=${extension}`,
      `--load-extension=${extension}`,
      // 가로채지 못한 요청도 이름을 찾지 못해 밖으로 나가지 않는다.
      "--host-resolver-rules=MAP * ~NOTFOUND , EXCLUDE localhost , EXCLUDE 127.0.0.1",
    ],
  });
  const worker =
    context.serviceWorkers()[0] ??
    (await context.waitForEvent("serviceworker"));
  await worker.evaluate(
    (saved) => chrome.storage.local.set({ "careerForm.profile": saved }),
    { schemaVersion: 1, profile },
  );
  return {
    context,
    worker,
    async close() {
      await context.close();
      await rm(directory, { recursive: true, force: true, maxRetries: 5 });
    },
  };
}

/** 저장본으로 답하고, 답할 것이 없는 요청은 막고 기록한다. */
export async function serveSnapshot(context, site) {
  const missed = [];
  await context.route("**/*", async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    if (LOCAL.test(url.hostname) || !url.protocol.startsWith("http"))
      return route.continue();
    const answer = site.respond({
      url,
      method: request.method(),
      body: request.postData() ?? "",
    });
    if (answer) {
      const origin = request.headers().origin;
      return route.fulfill({
        status: 200,
        contentType: answer.contentType,
        body: answer.body,
        headers: origin
          ? {
              "access-control-allow-origin": origin,
              "access-control-allow-credentials": "true",
              "access-control-allow-headers":
                request.headers()["access-control-request-headers"] ?? "*",
              "access-control-allow-methods": "GET,POST,PUT,DELETE,OPTIONS",
            }
          : {},
      });
    }
    if (!site.ignores?.(url))
      missed.push(`${request.method()} ${url.pathname}`);
    return route.abort();
  });
  return missed;
}

/** 패널을 열어 자동 기입을 누르고 결과 화면까지 기다린다. */
/** `limitMs`는 사이트가 정한다. 정하지 않으면 120초다. */
export async function runAutofill({ worker, page, limitMs = RUN_LIMIT_MS }) {
  await page.bringToFront();
  // 사람이 아이콘을 누르면 Chrome이 탭 주소를 함께 넘긴다. 확장은 tabs 권한이 없어 직접 읽지 못한다.
  await worker.evaluate(async (url) => {
    const [tab] = await chrome.tabs.query({
      active: true,
      lastFocusedWindow: true,
    });
    chrome.action.onClicked.dispatch({ ...tab, url });
  }, page.url());
  const panel = page.locator("career-form-profile-panel");
  await panel.getByRole("button", { name: "자동 기입", exact: true }).click();
  const until = Date.now() + limitMs;
  while (Date.now() < until) {
    const state = await page.evaluate(panelState);
    if (state.stage === "result") return state;
    const failure = panelFailureCode(state);
    if (failure) throw new Error(failure);
    if (state.stage === "review" && state.writeEnabled)
      await panel
        .getByRole("button", { name: /항목 기입하기$|^선택하지 않고 계속$/ })
        .click();
    // 커리어링크는 입력 창으로 줄을 더하기 전에 구역별 줄 수를 묻는다. 저장은 가짜 응답만 받는다.
    const rows = panel.getByRole("button", {
      name: /^([1-9][0-9]*)?줄 기입하기$/,
    });
    if (await rows.isVisible()) await rows.click();
    await page.waitForTimeout(250);
  }
  throw new Error("replay-timeout");
}
