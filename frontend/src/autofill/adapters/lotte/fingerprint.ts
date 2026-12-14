const host = "recruit.lotte.co.kr";
const writePath = /^\/apply\/write\/\d+$/;

export type LotteStep = "personal" | "history";

/**
 * 롯데그룹 통합 채용 지원서 작성 화면: 정확한 호스트와 경로, 그리고 개인정보
 * 패널의 영문이름 입력(`#nmeng`)이 함께 있어야 한다. 칸마다의 구조는 각 칸
 * 명세가 다시 확인한다.
 */
export function isLotteDocument(document: Document): boolean {
  const location = document.location;
  return (
    !!location &&
    /^https?:$/.test(location.protocol) &&
    location.hostname.toLowerCase().replace(/\.$/, "") === host &&
    writePath.test(location.pathname) &&
    document.getElementById("nmeng") instanceof HTMLInputElement
  );
}

/** 지금 보이는 단계(`div.ui-content.stepN.on`). 자기소개서 단계와 판단 불가는 undefined. */
export function lotteStep(document: Document): LotteStep | undefined {
  if (!isLotteDocument(document)) return undefined;
  const shown = Array.from(
    document.querySelectorAll("div.ui-content.on"),
  ).filter((panel) => /^step\d$/.test(panel.id));
  if (shown.length !== 1) return undefined;
  return shown[0].id === "step1"
    ? "personal"
    : shown[0].id === "step2"
      ? "history"
      : undefined;
}
