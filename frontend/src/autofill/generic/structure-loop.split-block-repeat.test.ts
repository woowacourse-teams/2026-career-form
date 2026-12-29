import { afterEach, describe, expect, it, vi } from "vitest";

import { createEmptyProfile, type Profile } from "../../profile/model";
import type {
  InteractionDecisionRequest,
  InteractionDecisionResponse,
} from "../api/interaction-types";
import type {
  AnalysisApiClient,
  GenericFieldsRequest,
  GenericFieldsResponse,
  SectionClassifyRequest,
} from "../api/types";
import { runGenericStructureLoop } from "./structure-loop";

afterEach(() => {
  document.body.replaceChildren();
  vi.clearAllMocks();
});

/**
 * One career unit: a block with its own heading and a table whose row
 * headers split it into several sections. Only the first unit carries the
 * add control; every added unit carries a remove control instead.
 */
function unit(first: boolean): string {
  return `<div class="unit"><h3>경력사항</h3>
    ${first ? '<button type="button" class="add">추가</button>' : '<button type="button">삭제</button>'}
    <table><tbody>
      <tr><th>회사명</th><td><input name="company[]" aria-label="회사명"></td><th>부서</th><td><input name="dept[]" aria-label="부서"></td></tr>
      <tr><th>재직기간</th><td><input name="start[]" aria-label="입사일"></td><th>퇴사일</th><td><input name="end[]" aria-label="퇴사일"></td></tr>
      <tr><th>업무</th><td><input name="rank[]" aria-label="직위"></td><th>담당업무</th><td><input name="duty[]" aria-label="담당업무"></td></tr>
      <tr><th>연봉</th><td><input name="pay[]" aria-label="연봉"></td><th>퇴직사유</th><td><input name="why[]" aria-label="퇴직사유"></td></tr>
    </tbody></table></div>`;
}

const BASIC = `<div class="area"><h2>기본정보</h2><input name="name" aria-label="이름"><input name="mail" aria-label="메일"></div>`;
const INTRO = `<div class="area"><h2>자기소개</h2><textarea name="intro" aria-label="자기소개"></textarea></div>`;

/** The add control sits on the unit's own block. */
function install() {
  document.body.innerHTML = `<main>${BASIC}<div id="careers">${unit(true)}</div>${INTRO}</main>`;
  growOnAdd(document.querySelector("#careers")!);
}

/** The add control sits outside the unit, beside another block's fields. */
function installSharedAdd() {
  document.body.innerHTML = `<main><div id="careers">${BASIC}${unit(
    false,
  ).replace(
    '<button type="button">삭제</button>',
    "",
  )}<button type="button" class="add">추가</button></div>${INTRO}</main>`;
  growOnAdd(document.querySelector("#careers")!);
}

function growOnAdd(list: Element) {
  list.addEventListener("click", (event) => {
    if ((event.target as Element).closest(".add"))
      list.insertAdjacentHTML("beforeend", unit(false));
  });
}

function recordClicks(): string[] {
  const clicks: string[] = [];
  document.addEventListener(
    "click",
    (event) => clicks.push((event.target as Element).textContent?.trim() ?? ""),
    true,
  );
  return clicks;
}

function api() {
  const decisions: InteractionDecisionRequest[] = [];
  const client = {
    analyzePreparation: vi.fn(),
    analyzeFields: vi.fn(),
    decideInteractions: vi.fn(
      async (
        request: InteractionDecisionRequest,
      ): Promise<InteractionDecisionResponse> => {
        decisions.push(request);
        return {
          schemaVersion: 2,
          snapshotId: request.snapshotId,
          status: "COMPLETE",
          mode: "GENERIC",
          decisions: request.decisions.map((decision) => {
            const add = decision.candidates.find((candidate) =>
              candidate.semanticContext?.labels?.some(
                (label) => label.text === "추가",
              ),
            );
            return {
              decisionId: decision.decisionId,
              role: decision.role,
              selection: add ? ("SELECTED" as const) : ("ABSTAINED" as const),
              candidateId: add?.candidateId ?? null,
            };
          }),
        };
      },
    ),
    classifySections: vi.fn(async (request: SectionClassifyRequest) => ({
      schemaVersion: 1 as const,
      snapshotId: request.snapshotId,
      status: "COMPLETE" as const,
      sections: request.sections.map((section) => ({
        sectionId: section.sectionId,
        category: /경력/.test(section.title ?? "") ? "CAREER" : "NONE",
        confidence: 1,
      })),
    })),
    analyzeGenericFields: vi.fn(
      async (
        request: GenericFieldsRequest,
      ): Promise<GenericFieldsResponse> => ({
        schemaVersion: 3,
        snapshotId: request.snapshotId,
        status: "COMPLETE",
        diagnostics: { jevCalls: 0, elapsedMs: 0 },
        fields: [],
      }),
    ),
  };
  return { client: client as unknown as AnalysisApiClient, decisions };
}

function profile(count: number): Profile {
  return {
    ...createEmptyProfile(),
    careers: Array.from({ length: count }, (_, index) => ({
      id: `career-${index}`,
      sectionId: "career",
      values: {},
    })),
  };
}

const boundUnits = (
  rows: Map<Element, { category: string; index: number }>,
) => {
  const units = Array.from(document.querySelectorAll(".unit"));
  return [...rows].map(([row, { category, index }]) => [
    units.indexOf(row),
    category,
    index,
  ]);
};

describe("a repeated unit whose block the page splits into several sections", () => {
  it("presses the block's add control once and binds unit i to entry i", async () => {
    install();
    const clicks = recordClicks();
    const { client } = api();
    const result = await runGenericStructureLoop({
      document,
      profile: profile(2),
      apiClient: client,
    });
    expect(clicks).toEqual(["추가"]);
    expect(document.querySelectorAll(".unit")).toHaveLength(2);
    expect(boundUnits(result.context.repeatRows)).toEqual([
      [0, "careers", 0],
      [1, "careers", 1],
    ]);
  });

  it("presses the add control the first unit keeps for each further entry", async () => {
    install();
    const clicks = recordClicks();
    const { client } = api();
    const result = await runGenericStructureLoop({
      document,
      profile: profile(3),
      apiClient: client,
    });
    expect(clicks).toEqual(["추가", "추가"]);
    expect(document.querySelectorAll(".unit")).toHaveLength(3);
    expect(boundUnits(result.context.repeatRows)).toEqual([
      [0, "careers", 0],
      [1, "careers", 1],
      [2, "careers", 2],
    ]);
  });

  it("presses nothing when the add control's box also holds another block's field", async () => {
    installSharedAdd();
    const clicks = recordClicks();
    const { client } = api();
    const result = await runGenericStructureLoop({
      document,
      profile: profile(2),
      apiClient: client,
    });
    expect(clicks).toEqual([]);
    expect(document.querySelectorAll(".unit")).toHaveLength(1);
    expect(result.context.repeatRows.size).toBe(0);
  });

  it("presses nothing for a single profile entry", async () => {
    install();
    const clicks = recordClicks();
    const { client } = api();
    const result = await runGenericStructureLoop({
      document,
      profile: profile(1),
      apiClient: client,
    });
    expect(clicks).toEqual([]);
    expect(result.context.repeatRows.size).toBe(0);
  });

  it("reads a block's heading as often for many fields as for few", async () => {
    const headingReads = async (extraRows: number) => {
      install();
      const block = document.querySelector(".unit")!;
      block
        .querySelector("tbody")!
        .insertAdjacentHTML(
          "beforeend",
          Array.from(
            { length: extraRows },
            (_, index) =>
              `<tr><th>항목${index}</th><td><input name="extra${index}" aria-label="항목${index}"></td></tr>`,
          ).join(""),
        );
      const matches = vi.spyOn(block.querySelector("h3")!, "matches");
      const { client } = api();
      await runGenericStructureLoop({
        document,
        profile: profile(1),
        apiClient: client,
      });
      return matches.mock.calls.filter(([selector]) =>
        selector.startsWith("legend, h1"),
      ).length;
    };

    const few = await headingReads(0);
    expect(few).toBeGreaterThan(0);
    expect(await headingReads(12)).toBe(few);
  });
});
