import { render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { AutofillWorkflow } from "../../workflow/AutofillWorkflow";
import type { Profile } from "../../../profile/model";
import type {
  AttachmentList,
  AttachmentLinks,
  AttachmentStore,
} from "../../../attachments/model";
import { resetHplacePage } from "../../workflow/test-utils/hplace.fixture";
import {
  appendCard,
  chipText,
  cardInput,
  cards,
  mountV1Step2,
  v1HistoryAnalysis,
  v1HistoryPreparation,
  v1HistoryProfile,
} from "./v1-history.test-fixtures";

// 원익과 현대글로비스의 전체 흐름은 저장본 검사(scripts/live-qa/replay)가 본다.
// 여기에는 저장본이 없는 회사의 화면만 남긴다: 월까지만 적는 날짜, 새로고침 뒤에도 남는 빈 카드.

afterEach(resetHplacePage);

/** Synthetic attachment store: metadata of stored kinds and saved links. */
function attachmentStore(
  files: readonly ("resume" | "portfolio")[],
  links: AttachmentLinks,
): AttachmentStore {
  const list = Object.fromEntries(
    files.map((kind) => [
      kind,
      { name: "synthetic.pdf", type: "application/pdf", size: 1 },
    ]),
  ) as unknown as AttachmentList;
  return {
    list: async () => list,
    save: vi.fn(),
    remove: vi.fn(),
    loadFile: async () => undefined,
    pruneEvidence: async () => undefined,
    loadLinks: async () => links,
    saveLink: vi.fn(),
    removeLink: vi.fn(),
  };
}

function run(profile: Profile, store: AttachmentStore) {
  render(
    <AutofillWorkflow
      pageDocument={document}
      onExit={() => undefined}
      repository={{ load: async () => profile }}
      attachmentStore={store}
      apiClient={{
        loadExecutionPolicy: async () => undefined,
        analyzePreparation: async (request) => v1HistoryPreparation(request),
        analyzeFields: async (request) => v1HistoryAnalysis(request),
      }}
    />,
  );
}

// About 50 controls with live-budget waits: bounded well inside the 120 s
// Hplace test timeout instead of the global 30 s findBy limit.
const resultScreen = () =>
  screen.findByText("기입 결과", {}, { timeout: 100_000 });

it("runs on a second tenant that keeps empty cards and adds a 포트폴리오 entry without a URL input", async () => {
  const page = mountV1Step2("2", "k");
  // Persisted across reloads on this tenant: one empty card each.
  const hs = appendCard("고등학교");
  const u0 = appendCard("대학교");
  run(
    v1HistoryProfile(),
    attachmentStore(["resume"], { portfolio: "https://example.com/p" }),
  );
  expect(await resultScreen()).toBeVisible();
  expect(screen.queryByText("자동 기입을 멈췄어요")).toBeNull();
  // Existing cards count toward the profile entries: never a duplicate.
  expect(page.addClicks()).toEqual([
    "대학교",
    "대학원",
    "직장경력",
    "직장경력",
  ]);
  expect(page.attachmentAdds()).toEqual(["경력기술서", "포트폴리오"]);
  expect(cards("고등학교")).toHaveLength(1);
  expect(cards("대학교")).toHaveLength(2);
  // The pre-existing empty cards are filled.
  expect(chipText(hs, "학교정보")).toEqual(["합성고등학교"]);
  expect(cardInput(hs, "입학일").value).toBe("2006.03");
  expect(chipText(u0, "학교정보")).toEqual(["합성대학교"]);
  expect(cardInput(u0, "입학일").value).toBe("2009.03");
  expect(chipText(cards("대학교")[1], "학교정보")).toEqual(["합성전문대학"]);
  expect(cardInput(cards("직장경력")[0], "회사명을 입력해주세요.").value).toBe(
    "합성회사",
  );
  // The pre-existing 대학교 card's 전공 add (run 4's last planned action) and
  // the added card's one both ran, and both majors were picked.
  expect(page.majorAdds()).toEqual(["대학교 0", "대학교 1"]);
  expect(chipText(u0, "전공")).toEqual(["합성공학"]);
  expect(chipText(cards("대학교")[1], "전공")).toEqual(["합성경영"]);
  // The measured entries: 경력기술서 file + URL, 포트폴리오 file only.
  const [careerRow, portfolioRow] = Array.from(
    document.querySelectorAll(".x-attachrow"),
  );
  expect(careerRow.querySelectorAll('input[type="file"]')).toHaveLength(1);
  expect(careerRow.querySelectorAll('input[type="text"]')).toHaveLength(1);
  expect(portfolioRow.querySelectorAll('input[type="file"]')).toHaveLength(1);
  expect(portfolioRow.querySelectorAll('input[type="text"]')).toHaveLength(0);
  // Run 6: month-level 재학기간 and picked names without review-key spans
  // leave no item listed as 입력 못함.
  expect(cardInput(cards("대학교")[1], "졸업일").value).toMatch(/^\d{4}\.02$/);
  expect(screen.queryAllByText("입력 못함")).toHaveLength(0);
  expect(page.forbiddenClicks()).toEqual([]);
});
