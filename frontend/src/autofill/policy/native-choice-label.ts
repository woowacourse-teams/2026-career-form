import { resolveChoiceOption } from "../profile/choice-option";
import type { NativeField } from "./native-form-contract";
import { text } from "./primitives";

/** A typed 대학원 입학구분 and the page label of the same meaning. */
const admissionLabels: Readonly<Record<string, string>> = {
  신입학: "입학",
  편입학: "편입",
};

/**
 * The page label a DIRECT radio offers for the profile value: 퇴직 → 퇴사 for
 * the employment status, 신입학 → 입학 for the graduate admission. A value no
 * label means is returned as-is, so it matches no option; undefined when
 * several labels mean it. Other fields keep their value.
 */
export function nativeChoiceLabel(
  field: NativeField | undefined,
  value: string,
  controls: readonly Element[],
): string | undefined {
  if (field?.type !== "radio" || field.binding.type !== "DIRECT") return value;
  const key = field.binding.profileFieldKey;
  const options = controls.map((control) => ({
    displayName: text((control as HTMLInputElement).labels?.[0]?.textContent),
  }));
  if (key === "education.graduateSchool.admissionType") {
    const label = admissionLabels[value.trim()];
    return label && options.some((o) => o.displayName === label)
      ? label
      : value;
  }
  if (key !== "careers.career.employmentStatus") return value;
  const match = resolveChoiceOption(key, value, options);
  if (match.status === "ambiguous") return undefined;
  return match.status === "unique" ? match.option.displayName : value;
}
