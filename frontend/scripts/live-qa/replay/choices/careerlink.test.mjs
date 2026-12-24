import { expect, it } from "vitest";

it.skipIf(!process.env.SITE_SNAPSHOTS)(
  "커리어링크: 프로필의 모든 선택지가 정답표대로 이어진다",
  async () => {
    const { compare } = await import("./compare.mjs");
    expect(await compare("careerlink")).toEqual([]);
  },
  120_000,
);
