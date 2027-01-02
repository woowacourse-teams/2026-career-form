import type { Profile } from "../../profile/model";
import type { FieldAnalysis } from "../api/types";
import { resolveValueBinding } from "./value-binding";

/**
 * 종류와 해당 여부를 한 칸에서 고르는 화면이 있다(병역구분과 미필·면제, 장애 유형과 비대상).
 * 프로필에 종류가 없으면 같은 규칙 표에서 `fallbackKey`의 값을 찾는다. 표에 없는 값은 고르지
 * 않고 결과 화면에 그 값과 함께 나온다.
 */
export function withFallbackKey(
  analysis: FieldAnalysis,
  profile: Profile,
  fallbackKey: string,
): FieldAnalysis {
  const binding =
    analysis.matchType === "MATCH" ? analysis.valueBinding : undefined;
  return binding?.type === "LOOKUP" &&
    resolveValueBinding(profile, {
      type: "DIRECT",
      profileFieldKey: binding.profileFieldKey,
    }).status === "missing"
    ? withLookupKey(analysis, fallbackKey)
    : analysis;
}

/** 같은 규칙 표에서 다른 항목의 값을 찾는다. */
export function withLookupKey(
  analysis: FieldAnalysis,
  profileFieldKey: string,
): FieldAnalysis {
  const binding =
    analysis.matchType === "MATCH" ? analysis.valueBinding : undefined;
  return binding?.type === "LOOKUP"
    ? ({
        ...analysis,
        valueBinding: { ...binding, profileFieldKey },
      } as FieldAnalysis)
    : analysis;
}
