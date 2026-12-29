const host = "recruit.lotte.co.kr";
const writePath = /^\/apply\/write\/\d+$/;

export type LotteStep = "personal" | "history";

/**
 * 롯데그룹 통합 채용 지원서 작성 화면: 정확한 호스트와 경로로만 판별한다.
 * 공고마다 있는 칸이 달라 특정 칸을 요구하지 않는다. 입력 화면이 열렸는지는
 * `lotteStep`이, 칸마다의 구조는 각 칸 명세가 확인한다.
 */
export function isLotteDocument(document: Document): boolean {
  const location = document.location;
  return (
    !!location &&
    /^https?:$/.test(location.protocol) &&
    location.hostname.toLowerCase().replace(/\.$/, "") === host &&
    writePath.test(location.pathname)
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
