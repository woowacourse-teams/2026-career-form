import type { Profile } from "../../../profile/model";
import { isDisplayed } from "../../dom/write-target";
import { resolveValueBinding } from "../../profile/value-binding";
import { waitFor } from "../hplace/v1-basic-write";
import { setNativeValue } from "../lotte/text";

/**
 * 고등학교 졸업구분에서 검정고시를 고르면 사이트가 자격취득월을 묻는 창을 연다. 프로필의 합격일자로
 * 답한다. 합격일자가 없으면 창을 그대로 둔다. 취소를 누르면 사이트가 졸업구분을 졸업으로 바꾼다.
 */
export async function answerPassMonth(
  document: Document,
  profile: Profile,
  current: () => boolean,
): Promise<void> {
  const month = resolveValueBinding(profile, {
    type: "DERIVED",
    recipe: "YEAR_MONTH",
    profileFieldKey: "education.highSchool.qualificationPassDate",
  });
  if (month.status !== "resolved") return;
  const box = () =>
    document.querySelector<HTMLInputElement>(
      '#modalConfirmTemplate input[name="bDate"]',
    );
  const opened = () => {
    const input = box();
    return !!input && isDisplayed(input);
  };
  if (!(await waitFor(opened, current))) return;
  setNativeValue(box()!, month.value);
  document.querySelector<HTMLElement>("#modalConfirmTemplate #btnOK")?.click();
  await waitFor(() => !opened(), current);
}
