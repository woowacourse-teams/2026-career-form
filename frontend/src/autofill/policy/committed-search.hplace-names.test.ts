import { afterEach, beforeEach, expect, it } from "vitest";
import { getWorkflowAdapter } from "../adapters/workflow";
import { installExecutionPolicy } from "../workflow/execution-policy";
import { CATALOG, CATALOG_VERSION } from "../../profile/catalog";
import { hplaceCollegeName } from "../adapters/hplace/college-names";
import { approveCatalogMatch } from "../profile/catalog-identity";
import type { ProfileIdentity } from "../../profile/model";
import { committedSearchMatches } from "./committed-search";
import {
  onSiteEnter,
  takeSiteEnters,
  mountSearch,
  searchItem,
  showResults,
  widget,
} from "./__fixtures__/hplace-mrs2-search.synthetic";

beforeEach(() => void takeSiteEnters());
afterEach(() => installExecutionPolicy(document));

const SCHOOL_KEY = "education.university.schoolName";
const id = (school: string, campus: string) =>
  `university:kess:${school}:${campus}`;
const HANYANG = "53123000";
const MAIN = "a7149b19bd06a284";
const BRANCH = "40af3d57bb5bb5b0";

/** Search item bound to a real catalog entry, approved exactly as production does. */
function catalogItem(entryId: string, fieldKey = SCHOOL_KEY, suffix = "name") {
  const entry = CATALOG.find((e) => e.id === entryId);
  if (!entry) throw new Error(`catalog entry missing: ${entryId}`);
  const found = searchItem(entry.name, suffix);
  const identity: ProfileIdentity = {
    status: "selected",
    catalogId: entry.id,
    displayName: entry.name,
    originalText: entry.name,
    catalogVersion: CATALOG_VERSION,
  };
  const approval = approveCatalogMatch(identity, fieldKey, entry.name);
  if (approval.status !== "selected") throw new Error("not approved");
  found.item.profileFieldKey = fieldKey;
  found.item.searchIdentity = identity;
  found.item.catalogMatch = approval.match;
  return found;
}
/** Answer every Enter with `titles`, recording the query the site saw. */
function answer(handle: { elements: Element[] }, titles: string[]) {
  const query = handle.elements[0] as HTMLInputElement;
  const typed: string[] = [];
  query.addEventListener(
    "keypress",
    onSiteEnter(() => {
      typed.push(query.value);
      showResults(query, titles);
    }),
  );
  return typed;
}
async function run(
  handle: Parameters<
    NonNullable<ReturnType<typeof getWorkflowAdapter>["executeStateDriver"]>
  >[1],
  item: Parameters<
    NonNullable<ReturnType<typeof getWorkflowAdapter>["executeStateDriver"]>
  >[2],
) {
  const codes: unknown[] = [];
  const ok = await getWorkflowAdapter(document).executeStateDriver?.(
    document,
    handle,
    item,
    new AbortController().signal,
    ((code: unknown) => void codes.push(code)) as never,
  );
  return { ok, codes };
}
const mountMajor = () =>
  mountSearch("major", (s) => {
    s.fields[0].rawName = "entry.majorName";
  });

it.each([
  ["branch campus", BRANCH, "한양대학교(ERICA)"],
  ["main campus", MAIN, "한양대학교"],
])(
  "searches a catalog-selected %s by its Hplace name and clicks only that exact result",
  async (_, campus, hplaceName) => {
    mountSearch();
    const { handle, item } = catalogItem(id(HANYANG, campus));
    expect(hplaceCollegeName(id(HANYANG, campus))).toBe(hplaceName);
    const typed = answer(handle, ["한양대학교", "한양대학교(ERICA)"]);
    expect((await run(handle, item)).ok).toBe(true);
    expect(typed).toEqual([hplaceName]);
    expect(widget().name.value).toBe(hplaceName);
    expect(widget().display.textContent).toBe(hplaceName);
    expect(committedSearchMatches(handle, item)).toBe(true);
  },
);
it("rejects a catalog-selected university whose Hplace name is not listed exactly", async () => {
  mountSearch();
  const { handle, item } = catalogItem(id(HANYANG, MAIN));
  const typed = answer(handle, ["한양대학교(ERICA)", "한양대학교 부속"]);
  expect((await run(handle, item)).ok).toBe(false);
  expect(typed).toEqual(["한양대학교"]);
  expect(widget().name.value).toBe("");
});
it("keeps rejecting a catalog-selected university without a table entry", async () => {
  mountSearch();
  const entry = CATALOG.find(
    (e) =>
      e.kind === "university" &&
      hplaceCollegeName(e.id) === undefined &&
      approveCatalogMatch(
        {
          status: "selected",
          catalogId: e.id,
          displayName: e.name,
          originalText: e.name,
          catalogVersion: CATALOG_VERSION,
        },
        SCHOOL_KEY,
        e.name,
      ).status === "selected",
  );
  if (!entry) throw new Error("no unmapped approved university");
  const { handle, item } = catalogItem(entry.id);
  const typed = answer(handle, [entry.name]);
  expect((await run(handle, item)).ok).toBe(false);
  expect(takeSiteEnters()).toBe(typed.length);
  expect(typed).toEqual([]);
  expect(widget().name.value).toBe("");
  expect(handle.elements[0]).toHaveProperty("value", "");
});
it("keeps rejecting a catalog-selected graduate school", async () => {
  mountSearch("college", (s) => {
    s.fields[0].search.catalogKind = "graduateSchool";
  });
  const entry = CATALOG.find((e) => e.kind === "graduateSchool");
  if (!entry) throw new Error("no graduate school");
  const { handle, item } = catalogItem(
    entry.id,
    "education.graduateSchool.schoolName",
  );
  const typed = answer(handle, [entry.name]);
  expect((await run(handle, item)).ok).toBe(false);
  expect(typed).toEqual([]);
  expect(widget().name.value).toBe("");
});
it("keeps a manual university on its profile value and exact title", async () => {
  mountSearch();
  const { handle, item } = searchItem("가상대학교");
  const typed = answer(handle, ["가상대학교(분교)", "가상대학교"]);
  expect((await run(handle, item)).ok).toBe(true);
  expect(typed).toEqual(["가상대학교"]);
  expect(widget().name.value).toBe("가상대학교");
  expect(committedSearchMatches(handle, item)).toBe(true);
});
it("keeps a non-major plain search on its exact query and title", async () => {
  mountSearch("major");
  const { handle, item } = searchItem("소프트웨어공학과");
  const typed = answer(handle, ["소프트웨어공학"]);
  const { ok, codes } = await run(handle, item);
  expect(ok).toBe(false);
  expect(typed).toEqual(["소프트웨어공학과"]);
  expect(codes).toEqual(["SEARCH_NO_EXACT_MATCH"]);
  expect(widget().name.value).toBe("");
});

it.each([
  [
    "소프트웨어공학과",
    "소프트웨어공학",
    ["소프트웨어공학", "소프트웨어공학과"],
    "소프트웨어공학과",
  ],
  [
    "소프트웨어공학과",
    "소프트웨어공학",
    ["소프트웨어공학부"],
    "소프트웨어공학부",
  ],
  [
    "응용소프트웨어 전공",
    "응용소프트웨어",
    ["응용소프트웨어전공"],
    "응용소프트웨어전공",
  ],
])(
  "searches major %s as %s and commits the one matching result",
  async (profile, query, titles, committed) => {
    mountMajor();
    const { handle, item } = searchItem(profile);
    const typed = answer(handle, titles);
    expect((await run(handle, item)).ok).toBe(true);
    expect(typed).toEqual([query]);
    expect(widget().name.value).toBe(committed);
    expect(committedSearchMatches(handle, item)).toBe(true);
  },
);
it.each([
  ["ambiguous", ["응용소프트웨어전공", "응용소프트웨어과"], "SEARCH_AMBIGUOUS"],
  ["absent", ["전혀다른학과"], "SEARCH_NO_EXACT_MATCH"],
])("rejects a %s major result set", async (_, titles, code) => {
  mountMajor();
  const { handle, item } = searchItem("응용소프트웨어 전공");
  const typed = answer(handle, titles);
  const result = await run(handle, item);
  expect(result.ok).toBe(false);
  expect(typed).toEqual(["응용소프트웨어"]);
  expect(result.codes).toEqual([code]);
  expect(widget().name.value).toBe("");
});
