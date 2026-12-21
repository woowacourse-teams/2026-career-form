import { waitFor } from "../hplace/v1-basic-write";

type TextControl = HTMLInputElement | HTMLTextAreaElement;

/** 사이트 스크립트가 감싼 value 대신 브라우저 원래 setter로 쓴다. */
export function setNativeValue(control: TextControl, value: string): void {
  const prototype =
    control instanceof HTMLTextAreaElement
      ? HTMLTextAreaElement.prototype
      : HTMLInputElement.prototype;
  Object.getOwnPropertyDescriptor(prototype, "value")!.set!.call(control, value);
}

/** 바꾸기 직전 확인: 프로필이 그대로이고 실행이 아직 이 칸의 것일 때만 true. */
export async function lotteMutationAllowed(
  owned: () => boolean,
  beforeMutation?: () => Promise<boolean>,
): Promise<boolean> {
  try {
    if (beforeMutation && !(await beforeMutation())) return false;
  } catch {
    return false;
  }
  return owned();
}

/** 글자 칸에 `target`을 쓰고 화면 값이 `shows`를 만족할 때까지 기다린다. maxlength를 넘으면 쓰지 않는다. */
export async function writeLotteText(
  control: TextControl,
  target: string,
  owned: () => boolean,
  shows: (value: string) => boolean = (value) => value === target,
): Promise<boolean> {
  if (control.maxLength >= 0 && target.length > control.maxLength) return false;
  control.focus();
  setNativeValue(control, target);
  for (const type of ["input", "change"])
    control.dispatchEvent(new Event(type, { bubbles: true }));
  control.blur();
  return waitFor(() => shows(control.value), owned);
}
