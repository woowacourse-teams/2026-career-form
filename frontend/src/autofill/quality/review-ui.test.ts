import { readFileSync } from "node:fs";
import { afterEach, expect, it, vi } from "vitest";
import { waitFor } from "@testing-library/dom";

const root = "../../../../backend/src/main/resources/static/quality/";
const api = "/api/v1/quality/review";
const siteId = "0123456789abcdef0123456789abcdef";
const host = "careers.example.test";

type Call = { url: string; method: string; body: unknown };
type Reply = { status?: number; body?: unknown };

const summary = {
  waitingSites: 1,
  policies: 2,
  policyShare: { days: 7, decidedByPolicy: 30, total: 120 },
};
const waiting = {
  sheets: [
    {
      siteId,
      host,
      link: `https://${host}/`,
      requests: 5,
      days: 2,
      lastRequestedOn: "2030-01-04",
      waitingFields: 6,
      cause: "NEW_SITE",
    },
  ],
};
const line = (signature: string, name: string, rest: object) => ({
  signature,
  name,
  control: "TEXT",
  exampleValue: null,
  profileFieldKey: null,
  binding: null,
  inference: null,
  seen: 3,
  lowConfidence: false,
  sameName: false,
  sameAnswer: false,
  review: null,
  ...rest,
});
const sheet = {
  siteId,
  host,
  link: `https://${host}/`,
  revision: "revision-1",
  sections: [
    {
      category: "CAREER",
      name: "경력",
      fields: [
        line("sig-company", "회사명", {
          exampleValue: "가나다전자",
          profileFieldKey: "careers.career.companyName",
        }),
        line("sig-department", "부서", {
          exampleValue: "플랫폼개발팀",
          profileFieldKey: "careers.career.department",
          lowConfidence: true,
        }),
        line("sig-position", "직위", {
          exampleValue: "선임",
          profileFieldKey: "careers.career.position",
          review: {
            exampleValue: "플랫폼개발팀",
            profileFieldKey: "careers.career.department",
            binding: null,
          },
        }),
      ],
    },
    {
      category: "EDUCATION",
      name: "학력",
      fields: [
        line("sig-name", "성명", {
          exampleValue: "홍길동",
          binding: "NAME:KOREAN_FULL_NAME",
        }),
        line("sig-year", "입학 연도", {
          exampleValue: "2015",
          profileFieldKey: "education.university.startDate",
          binding: "DATE_PART:YEAR",
          inference: "PAIRED_DATE",
          sameName: true,
          sameAnswer: true,
        }),
      ],
    },
  ],
  unfilled: [
    { signature: "sig-essay", name: "자기소개", control: "TEXTAREA", seen: 4 },
  ],
};
const policies = {
  policies: [
    {
      siteId,
      host,
      link: `https://${host}/`,
      approved: 4,
      excluded: 1,
      unfilled: 2,
      decidedOn: "2030-01-03",
      lastRequestedOn: "2030-01-05",
      skippedAlone: 3,
      waitingFields: 0,
    },
  ],
};

/** 검토 API를 흉내 낸다. 주소와 방식으로 답을 고르고 부른 것을 모아 둔다. */
function serve(overrides: Record<string, Reply> = {}): Call[] {
  const calls: Call[] = [];
  const replies: Record<string, Reply> = {
    [`GET ${api}/summary`]: { body: summary },
    [`GET ${api}/sheets`]: { body: waiting },
    [`GET ${api}/sheets/${siteId}`]: { body: sheet },
    [`GET ${api}/policies`]: { body: policies },
    [`POST ${api}/sheets/${siteId}/decision`]: {
      body: { approved: 4, excluded: 1, unfilled: 1 },
    },
    [`DELETE ${api}/sites/${siteId}`]: { status: 204 },
    ...overrides,
  };
  vi.stubGlobal("fetch", async (url: string, init: RequestInit = {}) => {
    const method = init.method ?? "GET";
    calls.push({
      url,
      method,
      body: typeof init.body === "string" ? JSON.parse(init.body) : undefined,
    });
    const reply = replies[`${method} ${url}`] ?? { status: 404 };
    const status = reply.status ?? 200;
    return new Response(
      status === 204 ? null : JSON.stringify(reply.body ?? {}),
      { status },
    );
  });
  return calls;
}

async function openPage(): Promise<void> {
  document.documentElement.innerHTML = readFileSync(
    new URL(root + "review/index.html", import.meta.url),
    "utf8",
  );
  const access =
    await import("../../../../backend/src/main/resources/static/quality/access.js");
  access.setAccess("synthetic", "fixture");
  await import("../../../../backend/src/main/resources/static/quality/review/review.js");
  await waitFor(() =>
    expect(document.querySelectorAll("[data-waiting-site]")).toHaveLength(1),
  );
}

async function openSheet(): Promise<void> {
  document.querySelector<HTMLButtonElement>("[data-open-sheet]")!.click();
  await waitFor(() =>
    expect(document.querySelectorAll("[data-signature]")).toHaveLength(5),
  );
}

const text = (selector: string) =>
  document.querySelector(selector)?.textContent ?? "";
const lineOf = (signature: string) =>
  document.querySelector(`[data-line="${signature}"]`)!;

afterEach(() => {
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  vi.resetModules();
});

it("shows the three numbers at the top", async () => {
  serve();
  await openPage();

  expect(text("#review-number-waiting")).toContain("1곳");
  expect(text("#review-number-policies")).toContain("2개");
  expect(text("#review-number-share")).toContain("25%");
  expect(text("#review-number-share")).toContain("120칸 가운데 30칸");
});

it("shows no share when no field was requested in the last seven days", async () => {
  serve({
    [`GET ${api}/summary`]: {
      body: {
        ...summary,
        policyShare: { days: 7, decidedByPolicy: 0, total: 0 },
      },
    },
  });
  await openPage();

  expect(text("#review-number-share")).not.toContain("%");
  expect(text("#review-number-share")).toContain("요청 없음");
});

it("lists waiting sites with a link to the site's first page", async () => {
  serve();
  await openPage();

  const row = document.querySelector("[data-waiting-site]")!;
  expect(row.textContent).toContain(host);
  expect(row.textContent).toContain("새 사이트");
  expect(row.textContent).toContain("2030-01-04");
  const link = row.querySelector("a")!;
  expect(link.getAttribute("href")).toBe(`https://${host}/`);
  expect(link.getAttribute("rel")).toContain("noreferrer");
  expect(link.getAttribute("target")).toBe("_blank");
});

it("does not link to an address that is not https", async () => {
  serve({
    [`GET ${api}/sheets`]: {
      body: { sheets: [{ ...waiting.sheets[0], link: "javascript:alert(1)" }] },
    },
  });
  await openPage();

  expect(document.querySelector("[data-waiting-site] a")).toBeNull();
});

it("opens a sheet with every line checked and no text input", async () => {
  serve();
  await openPage();
  await openSheet();

  const boxes = Array.from(
    document.querySelectorAll<HTMLInputElement>("[data-signature]"),
  );
  expect(boxes.every((box) => box.type === "checkbox" && box.checked)).toBe(
    true,
  );
  expect(
    document.querySelectorAll(
      "#management-panel input:not([type=checkbox]), #management-panel textarea, #management-panel select",
    ),
  ).toHaveLength(0);
});

it("writes each line as field name, example value and profile field", async () => {
  serve();
  await openPage();
  await openSheet();

  expect(lineOf("sig-company").textContent).toContain(
    "회사명 : 가나다전자 (careers.career.companyName)",
  );
  expect(lineOf("sig-name").textContent).toContain("성명 : 홍길동 (성 + 이름)");
  expect(lineOf("sig-year").textContent).toContain(
    "입학 연도 : 2015 (education.university.startDate의 연도)",
  );
});

it("flags low confidence, repeated names, repeated answers and inference", async () => {
  serve();
  await openPage();
  await openSheet();

  expect(lineOf("sig-department").textContent).toContain("확신도 낮음");
  expect(lineOf("sig-year").textContent).toContain("같은 이름의 칸이 더 있음");
  expect(lineOf("sig-year").textContent).toContain("같은 답의 칸이 더 있음");
  expect(lineOf("sig-year").textContent).toContain("짝 날짜로 추론");
  expect(lineOf("sig-company").querySelectorAll("[data-flag]")).toHaveLength(0);
});

it("shows the new AI answer under a line that needs another look", async () => {
  serve();
  await openPage();
  await openSheet();

  const again = lineOf("sig-position");
  expect(again.textContent).toContain("다시 볼 칸");
  expect(again.textContent).toContain(
    "AI가 최근 낸 답 : 플랫폼개발팀 (careers.career.department)",
  );
});

it("lists fields that stay unfilled without a checkbox", async () => {
  serve();
  await openPage();
  await openSheet();

  const unfilled = document.querySelector("#review-unfilled")!;
  expect(unfilled.textContent).toContain("채우지 않는 칸");
  expect(unfilled.textContent).toContain("자기소개");
  expect(unfilled.querySelectorAll("input")).toHaveLength(0);
});

it("sends only the unchecked lines as excluded", async () => {
  const calls = serve();
  await openPage();
  await openSheet();

  document
    .querySelector<HTMLInputElement>('[data-signature="sig-department"]')!
    .click();
  document.querySelector<HTMLButtonElement>("#review-confirm")!.click();

  await waitFor(() =>
    expect(calls.some((call) => call.method === "POST")).toBe(true),
  );
  expect(calls.find((call) => call.method === "POST")).toEqual({
    url: `${api}/sheets/${siteId}/decision`,
    method: "POST",
    body: { revision: "revision-1", excluded: ["sig-department"] },
  });
  await waitFor(() =>
    expect(text("#review-status")).toContain(
      "통과 4칸, 뺌 1칸, 채우지 않음 1칸",
    ),
  );
  expect(document.querySelectorAll("[data-signature]")).toHaveLength(0);
});

it("asks to open the sheet again when its content changed", async () => {
  const calls = serve({
    [`POST ${api}/sheets/${siteId}/decision`]: {
      status: 409,
      body: { error: "SHEET_CHANGED" },
    },
  });
  await openPage();
  await openSheet();

  document.querySelector<HTMLButtonElement>("#review-confirm")!.click();

  await waitFor(() =>
    expect(text("#review-status")).toContain("장을 다시 열어"),
  );
  expect(
    document.querySelector<HTMLButtonElement>("#review-confirm")!.disabled,
  ).toBe(true);
  const sheetReads = () =>
    calls.filter((call) => call.url === `${api}/sheets/${siteId}`).length;
  const before = sheetReads();
  document.querySelector<HTMLButtonElement>("#review-reopen")!.click();
  await waitFor(() => expect(sheetReads()).toBe(before + 1));
});

it("lists policies with how often an approved field was skipped alone", async () => {
  serve();
  await openPage();

  document.querySelector<HTMLButtonElement>('[data-tab="policies"]')!.click();

  await waitFor(() =>
    expect(document.querySelectorAll("[data-policy-site]")).toHaveLength(1),
  );
  const cells = Array.from(
    document.querySelectorAll("[data-policy-site] td"),
  ).map((cell) => cell.textContent);
  expect(cells.slice(0, 8)).toEqual([
    host,
    "4",
    "1",
    "2",
    "2030-01-03",
    "2030-01-05",
    "3",
    "0",
  ]);
});

it("deletes a site only after the button is pressed twice", async () => {
  const calls = serve();
  await openPage();
  document.querySelector<HTMLButtonElement>('[data-tab="policies"]')!.click();
  await waitFor(() =>
    expect(document.querySelectorAll("[data-policy-site]")).toHaveLength(1),
  );
  const remove = document.querySelector<HTMLButtonElement>(
    "[data-policy-site] [data-delete-site]",
  )!;

  remove.click();
  const afterFirst = calls.filter((call) => call.method === "DELETE").length;
  remove.click();

  await waitFor(() =>
    expect(calls.filter((call) => call.method === "DELETE")).toHaveLength(1),
  );
  expect(afterFirst).toBe(0);
  expect(calls.find((call) => call.method === "DELETE")!.url).toBe(
    `${api}/sites/${siteId}`,
  );
  await waitFor(() => expect(text("#review-status")).toContain("지웠습니다"));
});

it("offers deletion on an open sheet too", async () => {
  const calls = serve();
  await openPage();
  await openSheet();
  const remove = document.querySelector<HTMLButtonElement>(
    "#review-sheet [data-delete-site]",
  )!;

  remove.click();
  remove.click();

  await waitFor(() =>
    expect(calls.filter((call) => call.method === "DELETE")).toHaveLength(1),
  );
});

it("tells when the policies are not loaded yet", async () => {
  serve({
    [`GET ${api}/summary`]: { status: 503, body: { error: "NOT_LOADED" } },
    [`GET ${api}/sheets`]: { status: 503, body: { error: "NOT_LOADED" } },
    [`GET ${api}/policies`]: { status: 503, body: { error: "NOT_LOADED" } },
  });
  document.documentElement.innerHTML = readFileSync(
    new URL(root + "review/index.html", import.meta.url),
    "utf8",
  );
  const access =
    await import("../../../../backend/src/main/resources/static/quality/access.js");
  access.setAccess("synthetic", "fixture");
  await import("../../../../backend/src/main/resources/static/quality/review/review.js");

  await waitFor(() =>
    expect(text("#review-status")).toContain("지금 불러올 수 없습니다"),
  );
});
