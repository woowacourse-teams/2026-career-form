import type { FieldAnalysis } from "../../api/types";
import type { FieldCandidateHandle } from "../../dom/types";
import { basicName } from "./basic-controls";
import { v1Name } from "./v1-basic-controls";

/** 프로필에 적는 일반 이름 -> 에이치닷 선택지의 이름. */
export const disabilityTypeNames: Readonly<Record<string, string>> = {
  뇌전증장애: "뇌전증장애(간질장애)",
  "장루·요루장애": "장루/요루장애",
  지적장애: "지적장애(정신박약/정신지체)",
  자폐성장애: "자폐성장애(발달장애)",
};

/**
 * 장애 유형 규칙에 일반 이름을 더한다. 이미 설치된 옛 방식 확장은 모르는 이름이 든 서버
 * 대응표를 통째로 거절하므로 서버가 아니라 여기에서 더한다.
 */
export function withHplaceDisabilityNames(
  analysis: FieldAnalysis,
  handle: FieldCandidateHandle | undefined,
): FieldAnalysis {
  const name = handle?.candidate.domName;
  const binding =
    analysis.matchType === "MATCH" ? analysis.valueBinding : undefined;
  if (
    binding?.type !== "LOOKUP" ||
    (name !== basicName("disabilityType") && name !== v1Name("disabilityType"))
  )
    return analysis;
  const offered = new Set(Object.values(binding.optionMap));
  const names = Object.entries(disabilityTypeNames).filter(([, target]) =>
    offered.has(target),
  );
  return {
    ...analysis,
    valueBinding: {
      ...binding,
      optionMap: { ...Object.fromEntries(names), ...binding.optionMap },
    },
  } as FieldAnalysis;
}
