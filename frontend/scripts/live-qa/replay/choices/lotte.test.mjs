import { expect, it } from "vitest";

it.skipIf(!process.env.SITE_SNAPSHOTS)(
  "롯데: 프로필의 모든 선택지가 정답표대로 이어진다",
  async () => {
    const { compare } = await import("./compare.mjs");
    expect(await compare("lotte")).toEqual([]);
  },
  120_000,
);
