import { waitFor } from "../hplace/v1-basic-write";
import { setNativeValue } from "../lotte/text";

/** 처음 여는 목록은 서버에서 받아 온다. */
const listLoadMs = 8000;
const searchMs = 8000;
/** 회사 검색은 입력 300ms 뒤에 조회하므로, 목록이 이만큼 그대로일 때 결과로 본다. */
const matchQuietMs = 400;
const emptyQuietMs = 1200;
const maxRetypes = 5;
const maxPages = 100;
const pageRenderMs = 200;
const directEntry = /^직접입력시 클릭/;

export interface SearchTarget {
  /** 차례로 검색할 글자. 첫 글자는 직접입력에도 쓴다. */
  queries: readonly string[];
  matches(option: string): boolean;
  /** 같은 이름이 여럿일 때 하나를 가려내는 조건. */
  narrows(option: string): boolean;
}

interface ListedOption {
  index: number;
  text: string;
  /** 이름 옆에 본교·분교 같은 구분 칩이 있다. */
  hasChip: boolean;
  /** 이 줄이 문서에 있던 스크롤 위치. */
  scrollTop: number;
}

const listbox = (input: HTMLInputElement) => {
  const document = input.ownerDocument;
  const owned = document.getElementById(
    input.getAttribute("aria-controls") ?? "",
  );
  return owned ?? document.querySelector<HTMLElement>('[role="listbox"]');
};

const optionElements = (input: HTMLInputElement) => [
  ...(listbox(input)?.querySelectorAll<HTMLElement>(
    '[role="option"][data-option-index]',
  ) ?? []),
];
const optionIndex = (option: HTMLElement) => Number(option.dataset.optionIndex);
/** 이름은 p에, 본교·분교 같은 구분은 그 옆 칩에 있다. */
const optionText = (option: HTMLElement) =>
  (option.querySelector("p") ?? option).textContent!.trim();

const emptyNotice = (input: HTMLInputElement) =>
  input.ownerDocument.querySelector('[class*="Autocomplete-noOptions"]')
    ?.textContent ?? "";

function type(input: HTMLInputElement, query: string): void {
  setNativeValue(input, query);
  input.dispatchEvent(new InputEvent("input", { bubbles: true, data: query }));
}

/** 빈 검색어로 열어 목록이 도착했는지 본다. 도착 전에는 직접입력만 보여 잘못 고를 수 있다. */
function openList(
  input: HTMLInputElement,
  current: () => boolean,
): Promise<boolean> {
  input.focus();
  input.dispatchEvent(new MouseEvent("mousedown", { bubbles: true }));
  input.click();
  return waitFor(
    () =>
      optionElements(input).length > 0 ||
      emptyNotice(input).includes("검색어를 입력"),
    current,
    listLoadMs,
  );
}

/**
 * 학교명의 직접입력은 안내 문구 없이 입력한 글자만 첫 줄에 보인다. 목록의 학교에는 구분 칩이
 * 있으므로, 이름이 같은 줄 가운데 칩 없는 첫 줄은 직접입력이다.
 */
const withoutUnmarkedDirectEntry = (same: readonly ListedOption[]) =>
  same.some(({ hasChip }) => hasChip)
    ? same.filter(({ index, hasChip }) => hasChip || index > 0)
    : same;

/** 검색어를 넣고 목록이 잠잠해질 때까지 기다린다. 화면이 글자를 지우면 다시 넣는다. */
async function settleQuery(
  input: HTMLInputElement,
  query: string,
  matches: (option: string) => boolean,
  current: () => boolean,
): Promise<boolean> {
  let retypes = 0;
  let shown = "";
  let quietSince = Date.now();
  type(input, query);
  const settled = await waitFor(
    () => {
      if (input.value !== query && retypes < maxRetypes) {
        retypes++;
        type(input, query);
        quietSince = Date.now();
      }
      const texts = optionElements(input).map(optionText);
      const now = texts.join("\n") + emptyNotice(input);
      if (now !== shown) {
        shown = now;
        quietSince = Date.now();
      }
      return (
        Date.now() - quietSince >=
        (texts.some(matches) ? matchQuietMs : emptyQuietMs)
      );
    },
    current,
    searchMs,
  );
  return settled && input.value === query;
}

/** 문서에는 보이는 줄만 있다. 끝까지 넘겨 가며 모두 읽는다. */
async function readAllOptions(
  input: HTMLInputElement,
  current: () => boolean,
): Promise<ListedOption[]> {
  const seen = new Map<number, ListedOption>();
  const collect = () => {
    const scrollTop = listbox(input)?.scrollTop ?? 0;
    for (const option of optionElements(input)) {
      const index = optionIndex(option);
      if (!seen.has(index))
        seen.set(index, {
          index,
          text: optionText(option),
          hasChip: option.querySelector("span") !== null,
          scrollTop,
        });
    }
  };
  collect();
  for (let page = 0; page < maxPages; page++) {
    const list = listbox(input);
    if (!list || !current()) break;
    const before = list.scrollTop;
    list.scrollTop = before + list.clientHeight;
    if (list.scrollTop === before) break;
    const last = Math.max(...seen.keys());
    await waitFor(
      () => optionElements(input).some((option) => optionIndex(option) > last),
      current,
      pageRenderMs,
    );
    collect();
  }
  return [...seen.values()];
}

async function pick(
  input: HTMLInputElement,
  { index, text, scrollTop }: ListedOption,
  current: () => boolean,
): Promise<boolean> {
  const list = listbox(input);
  if (list) list.scrollTop = scrollTop;
  const rendered = () =>
    optionElements(input).find(
      (option) => optionIndex(option) === index && optionText(option) === text,
    );
  if (!(await waitFor(() => !!rendered(), current))) return false;
  rendered()!.click();
  if (!(await waitFor(() => optionElements(input).length === 0, current)))
    return false;
  input.blur();
  // 고르지 않은 글자는 칸에서 벗어나면 사라진다.
  return waitFor(() => input.value.trim() !== "", current);
}

/** 검색어만 남은 칸은 채워진 것처럼 보이므로 비운다. */
function clear(input: HTMLInputElement): false {
  type(input, "");
  input.blur();
  return false;
}

/**
 * 글자가 같은 선택지 하나를 고른다. 여럿이면 `narrows`로 하나만 남을 때만 고르고,
 * 하나도 없으면 화면이 허용할 때 직접입력을 고른다.
 */
export async function chooseFromSearch(
  input: HTMLInputElement,
  target: SearchTarget,
  current: () => boolean,
): Promise<boolean> {
  if (!(await openList(input, current))) return clear(input);
  for (const query of target.queries) {
    if (!(await settleQuery(input, query, target.matches, current)))
      return clear(input);
    const same = withoutUnmarkedDirectEntry(
      (await readAllOptions(input, current)).filter(({ text }) =>
        target.matches(text),
      ),
    );
    const left =
      same.length > 1 ? same.filter(({ text }) => target.narrows(text)) : same;
    if (left.length === 1)
      return (await pick(input, left[0], current)) || clear(input);
    if (same.length) return clear(input);
  }
  const [name] = target.queries;
  if (
    input.value !== name &&
    !(await settleQuery(input, name, target.matches, current))
  )
    return clear(input);
  const list = listbox(input);
  if (list) list.scrollTop = 0;
  const direct = (await readAllOptions(input, current)).find(({ text }) =>
    directEntry.test(text),
  );
  return (!!direct && (await pick(input, direct, current))) || clear(input);
}
