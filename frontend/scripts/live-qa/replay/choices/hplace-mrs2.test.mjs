import { expect, it } from "vitest";

it.skipIf(!process.env.SITE_SNAPSHOTS)(
  "에이치닷 옛 방식: 프로필의 모든 선택지가 정답표대로 이어진다",
  async () => {
    const { compare } = await import("./compare.mjs");
    expect(await compare("hplaceMrs2")).toEqual([]);
  },
  120_000,
);
