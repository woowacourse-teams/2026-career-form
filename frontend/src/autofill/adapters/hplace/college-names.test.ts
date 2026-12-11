import { expect, it } from "vitest";
import { getCatalogEntry } from "../../../profile/catalog";
import snapshot from "../../../../scripts/hplace-college-names/hplace-colleges-2026-12-02.json";
import table from "./college-names.json";
import { hplaceCollegeName } from "./college-names";

it("maps only bundled university entries to names the Hplace snapshot lists", () => {
  const names = new Set(snapshot.names);
  const ids = Object.keys(table.map);
  expect(ids.length).toBeGreaterThan(0);
  for (const [id, name] of Object.entries(table.map)) {
    expect(getCatalogEntry(id)?.kind, id).toBe("university");
    expect(names.has(name), `${id} -> ${name}`).toBe(true);
  }
});
it.each([
  ["한양대학교", "53123000", "40af3d57bb5bb5b0"],
  ["단국대학교", "53030000", "68a9a2a577013baf"],
  ["동국대학교", "53041000", "40af3d57bb5bb5b0"],
  ["건국대학교", "53006000", "40af3d57bb5bb5b0"],
  ["연세대학교", "53080000", "40af3d57bb5bb5b0"],
])(
  "names the %s main campus plainly and its branch differently",
  (base, school, branch) => {
    const main = hplaceCollegeName(
      `university:kess:${school}:a7149b19bd06a284`,
    );
    const other = hplaceCollegeName(`university:kess:${school}:${branch}`);
    expect(main).toBe(base);
    expect(other).toBeTruthy();
    expect(other).not.toBe(main);
  },
);
it("returns undefined for an id without a table entry", () => {
  expect(hplaceCollegeName("university:kess:none:none")).toBeUndefined();
});
