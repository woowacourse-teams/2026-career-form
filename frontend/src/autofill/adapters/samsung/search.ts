import { waitFor } from "../hplace/v1-basic-write";
import { v1Text } from "../hplace/v1-dialog";
import { setNativeValue } from "../lotte/text";

/** 목록은 사이트 서버가 준다. */
const searchMs = 8000;

/**
 * 학교와 전공의 검색 창에서 하나를 고른다. 칸에 글자를 직접 쓰면 사이트가 코드를 기억하지
 * 않는다. `queries`를 차례로 찾아 `pick`이 하나로 정한 결과만 누르고, 정하지 못하면 창을 닫는다.
 */
export async function chooseFromSearch(
  input: HTMLInputElement,
  queries: readonly string[],
  pick: (names: readonly string[]) => string | undefined,
  current: () => boolean,
): Promise<boolean> {
  const cell = input.closest(".full");
  const opener = cell?.querySelector<HTMLElement>(".searchHandlerOn");
  const box = cell?.querySelector<HTMLInputElement>(".searchHandlerText");
  const results = cell?.querySelector(".resultWrap2");
  if (!opener || !box || !results) return false;
  opener.click();
  for (const query of queries) {
    const previous = results.firstElementChild;
    setNativeValue(box, query);
    const enter = { key: "Enter", keyCode: 13, which: 13, bubbles: true };
    box.dispatchEvent(new KeyboardEvent("keyup", enter));
    const answered = await waitFor(
      () =>
        !!results.firstElementChild && results.firstElementChild !== previous,
      current,
      searchMs,
    );
    if (!answered) break;
    const options = [
      ...results.querySelectorAll<HTMLElement>("button[data-value]"),
    ];
    const name = pick(options.map(v1Text));
    const matches = options.filter((option) => v1Text(option) === name);
    if (matches.length !== 1) continue;
    matches[0].click();
    return waitFor(() => input.value.trim() === name, current);
  }
  cell!.querySelector<HTMLElement>(".searchHandlerOff")?.click();
  return false;
}
