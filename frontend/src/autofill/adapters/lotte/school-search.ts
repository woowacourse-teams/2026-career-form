import { waitFor } from "../hplace/v1-basic-write";
import type { LotteSchoolSearch } from "./history-controls";
import { exactly, only, searchAndAdd, text, type SearchStep } from "./search-popup";
import type { LotteWriteResult } from "./select";

/**
 * 롯데 학교 검색 창(2026-12-15 측정). 고등학교·전문대학·대학교·대학원마다 창이 따로 있다.
 * 학교명으로 검색하면 `resultSchool`에 학교가, 학교를 누르면 `resultMajor`에 그 학교의
 * 전공 전체가 나온다(고등학교는 전공 목록이 없다). 전공을 고르지 않으면 학교만 채운다.
 */
export interface LotteSchoolRow {
  row: HTMLFieldSetElement;
  school: HTMLInputElement;
  major?: HTMLInputElement;
}

const list =
  (name: string) =>
  (popup: HTMLElement): Element | undefined =>
    only(popup, `ul[name="${name}"]`);

/**
 * 국내 학교만 검색한다. 해외가 골라져 있으면 쓰지 않는다. 사이트는 추가한 행의 라디오 이름 뒤에
 * 행마다 다른 글자를 붙인다(2026-12-23 저장본). 그래서 이름의 앞부분으로 찾는다.
 */
async function domestic(
  row: HTMLFieldSetElement,
  region: string,
  owned: () => boolean,
): Promise<boolean> {
  const radios = Array.from(
    row.querySelectorAll<HTMLInputElement>(`input[type="radio"][name^="${region}"]`),
  );
  const label = (radio: HTMLInputElement) =>
    text(row.querySelector(`label[for="${CSS.escape(radio.id)}"]`) ?? radio);
  const local = radios.filter((radio) => label(radio) === "국내");
  if (radios.length !== 2 || local.length !== 1) return false;
  if (local[0].checked) return true;
  if (radios.some((radio) => radio.checked)) return false;
  local[0].click();
  return waitFor(() => local[0].checked, owned);
}

/** `school`과 글자가 같은 학교 하나(`major`가 있으면 그 학교의 같은 전공 하나)를 골라 추가한다. */
export async function writeLotteSchool(
  target: LotteSchoolRow,
  search: LotteSchoolSearch,
  school: string,
  major: string | undefined,
  owned: () => boolean,
): Promise<LotteWriteResult> {
  const { row } = target;
  if (!(await domestic(row, search.region, owned))) return "failed";
  const opener = only<HTMLButtonElement>(row, `[name="${search.area}"] button.bttn`);
  const steps: SearchStep[] = [
    { list: list("resultSchool"), matches: exactly(school) },
  ];
  if (major) steps.push({ list: list("resultMajor"), matches: exactly(major) });
  return searchAndAdd(
    only<HTMLElement>(row.ownerDocument, `div.popup-container.${search.popup}`),
    opener,
    school,
    steps,
    () =>
      target.school.value === school &&
      (!major || target.major?.value === major),
    owned,
  );
}
