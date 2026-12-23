import { resolveChoiceOption } from "../profile/choice-option";
import type { NativeField } from "./native-form-contract";
import { text } from "./primitives";

/**
 * The page label a DIRECT employment status radio offers for the profile value
 * (퇴직 → 퇴사). A status no label means is returned as-is, so it matches no
 * option; undefined when several labels mean it. Other fields keep their value.
 */
export function employmentStatusLabel(
  field: NativeField | undefined,
  value: string,
  controls: readonly Element[],
): string | undefined {
  if (
    field?.type !== "radio" ||
    field.binding.type !== "DIRECT" ||
    field.binding.profileFieldKey !== "careers.career.employmentStatus"
  )
    return value;
  const match = resolveChoiceOption(
    field.binding.profileFieldKey,
    value,
    controls.map((control) => ({
      displayName: text((control as HTMLInputElement).labels?.[0]?.textContent),
    })),
  );
  if (match.status === "ambiguous") return undefined;
  return match.status === "unique" ? match.option.displayName : value;
}
