import { isDisplayed } from "../../dom/write-target";
import { waitFor } from "../hplace/v1-basic-write";
import { v1Text } from "../hplace/v1-dialog";
import { setNativeValue } from "../lotte/text";

/** 목록은 사이트 서버가 준다. */
const searchMs = 8000;

interface SearchPanel {
  box: HTMLInputElement;
  close(): void;
  /** `ask`로 새 목록을 부르고 그 선택지를 돌려준다. 답이 없으면 undefined. */
  options(
    ask: () => void,
    current: () => boolean,
  ): Promise<HTMLElement[] | undefined>;
  /** 분류를 고르고 이름을 직접 적는 목록을 부르는 단추. */
  other: HTMLElement | null;
}

/** 새 줄의 검색 창은 줄이 보인 뒤에 늦게 연결된다. 창이 열릴 때까지 누른다. */
async function openSearch(
  input: HTMLInputElement,
  current: () => boolean,
): Promise<SearchPanel | undefined> {
  const cell = input.closest(".full");
  const opener = cell?.querySelector<HTMLElement>(".searchHandlerOn");
  const box = cell?.querySelector<HTMLInputElement>(".searchHandlerText");
  const results = cell?.querySelector(".resultWrap2");
  const wrap = box?.closest<HTMLElement>(".dropSearchWrap");
  if (!cell || !opener || !box || !results || !wrap) return undefined;
  const opened = await waitFor(() => {
    if (!isDisplayed(wrap)) opener.click();
    return isDisplayed(wrap);
  }, current);
  if (!opened) return undefined;
  return {
    box,
    close: () => cell.querySelector<HTMLElement>(".searchHandlerOff")?.click(),
    async options(ask, current) {
      const previous = results.firstElementChild;
      ask();
      const answered = await waitFor(
        () =>
          !!results.firstElementChild && results.firstElementChild !== previous,
        current,
        searchMs,
      );
      return answered
        ? [...results.querySelectorAll<HTMLElement>("button[data-value]")]
        : undefined;
    },
    other: cell.querySelector<HTMLElement>(".searchEtc"),
  };
}

/**
 * 학교와 전공, 근무처의 검색 창에서 하나를 고른다. 칸에 글자를 직접 쓰면 사이트가 코드를
 * 기억하지 않는다. `queries`를 차례로 찾아 `pick`이 하나로 정한 결과만 누르고, 정하지 못하면 창을
 * 닫는다.
 */
export async function chooseFromSearch(
  input: HTMLInputElement,
  queries: readonly string[],
  pick: (names: readonly string[]) => string | undefined,
  current: () => boolean,
): Promise<boolean> {
  const panel = await openSearch(input, current);
  if (!panel) return false;
  const { box } = panel;
  for (const query of queries) {
    const options = await panel.options(() => {
      setNativeValue(box, query);
      const enter = { key: "Enter", keyCode: 13, which: 13, bubbles: true };
      box.dispatchEvent(new KeyboardEvent("keyup", enter));
    }, current);
    if (!options) break;
    const name = pick(options.map(v1Text));
    const matches = options.filter((option) => v1Text(option) === name);
    if (matches.length !== 1) continue;
    matches[0].click();
    return waitFor(() => input.value.trim() === name, current);
  }
  panel.close();
  return false;
}

/** 목록에 없는 이름을 분류 `기타`로 적는다. 화면에는 `[기타]이름`으로 들어간다. */
export async function typeOther(
  input: HTMLInputElement,
  name: string,
  current: () => boolean,
): Promise<boolean> {
  const panel = await openSearch(input, current);
  const options = await panel?.options(() => panel.other?.click(), current);
  const others = options?.filter((option) => v1Text(option) === "기타");
  if (others?.length === 1) {
    const dialogs = () => [
      ...input.ownerDocument.querySelectorAll<HTMLElement>(".modalWrap"),
    ];
    const before = new Set(dialogs());
    others[0].click();
    const dialog = () => dialogs().find((element) => !before.has(element));
    await waitFor(() => !!dialog(), current);
    const box = dialog()?.querySelector<HTMLInputElement>('input[type="text"]');
    if (box) {
      setNativeValue(box, name);
      dialog()!.querySelector<HTMLElement>(".btnSearch")?.click();
      if (await waitFor(() => input.value.trim() === `[기타]${name}`, current))
        return true;
      dialog()?.querySelector<HTMLElement>(".btnClose")?.click();
    }
  }
  panel?.close();
  return false;
}
