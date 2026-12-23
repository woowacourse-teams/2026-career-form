// 공용 가짜 프로필(frontend/fixtures)을 시나리오의 바탕으로 쓴다.
import { readFileSync } from "node:fs";

const FULL = new URL(
  "../../../../fixtures/profile-full.ineligible.example.json",
  import.meta.url,
);

export const fullProfile = () => JSON.parse(readFileSync(FULL, "utf8")).profile;

let next = 0;
/** 항목 하나를 복사해 값 일부를 바꾼다. 같은 항목을 여러 번 써도 식별자가 겹치지 않는다. */
export const withValues = (entry, values = {}) => ({
  ...entry,
  id: `replay-${++next}`,
  values: { ...entry.values, ...values },
});
