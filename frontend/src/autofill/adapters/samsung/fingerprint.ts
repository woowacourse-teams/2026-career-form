const host = "www.samsungcareers.com";
const formPath = "/resume/modify";

/** 옆 목록이 가리키는 현재 단계(예: `car_basic`). 사이트는 주소를 바꾸지 않고 본문만 바꾼다. */
export function samsungStep(document: Document): string | undefined {
  return document.querySelector<HTMLElement>("#remoteSideBar li.current")
    ?.dataset.target;
}

/**
 * 삼성 채용의 경력 지원서 작성 화면. 신입과 외국인 공고는 단계 이름의 앞부분이 다르고
 * 양식도 달라 범용 분석에 맡긴다.
 */
export function isSamsungDocument(document: Document): boolean {
  const location = document.location;
  return (
    !!location &&
    /^https?:$/.test(location.protocol) &&
    location.hostname.toLowerCase().replace(/\.$/, "") === host &&
    location.pathname === formPath &&
    samsungStep(document)?.startsWith("car_") === true
  );
}
