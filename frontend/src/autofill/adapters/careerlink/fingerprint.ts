const companyHost = /^(?:[a-z0-9-]+\.)+careerlink\.kr\.?$/;
const applyPath = "/jobs/apply";
const personalCardId = "center-PSN_INFO";

/**
 * 커리어링크 플랫폼의 지원서 화면: 회사별 하위 도메인, 정확한 경로, 그리고
 * 인적사항 구역과 다른 구역 카드가 함께 있어야 한다.
 */
export function isCareerlinkDocument(document: Document): boolean {
  const location = document.location;
  return (
    !!location &&
    /^https?:$/.test(location.protocol) &&
    companyHost.test(location.hostname.toLowerCase()) &&
    location.pathname === applyPath &&
    document.getElementById(personalCardId) !== null &&
    document.querySelector(
      `[id^="center-"][id$="_INFO"]:not(#${personalCardId})`,
    ) !== null
  );
}
