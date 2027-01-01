// 공용 가짜 프로필(frontend/fixtures)을 시나리오의 바탕으로 쓴다.
import { readFileSync } from "node:fs";

const read = (person) =>
  JSON.parse(
    readFileSync(
      new URL(
        `../../../../fixtures/profile-full.${person}.example.json`,
        import.meta.url,
      ),
      "utf8",
    ),
  ).profile;

/** 장애·보훈 비대상이고 군필인 사람 */
export const fullProfile = () => read("ineligible");
/** 장애·보훈 대상이고 병역이 면제인 사람 */
export const eligibleProfile = () => read("eligible");

let next = 0;
/** 항목 하나를 복사해 값 일부를 바꾼다. 같은 항목을 여러 번 써도 식별자가 겹치지 않는다. */
export const withValues = (entry, values = {}) => ({
  ...entry,
  id: `replay-${++next}`,
  values: { ...entry.values, ...values },
});
