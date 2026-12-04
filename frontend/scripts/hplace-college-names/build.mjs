// Builds src/autofill/adapters/hplace/college-names.json: our catalog
// university id -> the Hplace MRS2 college name for the same campus.
// Input: the bundled catalog and a saved Hplace college-name snapshot.
// Run: node scripts/hplace-college-names/build.mjs (from frontend/).
import { readFileSync, writeFileSync } from "node:fs";

const here = new URL(".", import.meta.url);
const catalog = JSON.parse(
  readFileSync(new URL("../../src/profile/catalog-data/entries.json", here)),
);
const SNAPSHOT = "hplace-colleges-2026-12-02.json";
const hplace = new Set(
  JSON.parse(readFileSync(new URL(SNAPSHOT, here))).names,
);
const catalogVersion = /CATALOG_VERSION = "([^"]+)"/.exec(
  readFileSync(new URL("../../src/profile/catalog.ts", here), "utf8"),
)[1];

// Bases whose Hplace list separates a campus by its own name. Each key is
// the city of that campus in our catalog detail; every other campus of the
// base is the plain base name. Checked by hand against the snapshot.
const BRANCHES = {
  건국대학교: { 충주: "건국대학교(글로컬)" },
  경희대학교: { 용인: "경희대학교(국제캠퍼스)" },
  고려대학교: { 세종: "고려대학교(세종)" },
  단국대학교: { 천안: "단국대학교(천안)" },
  동국대학교: { 경주: "동국대학교(경주)" },
  상명대학교: { 천안: "상명대학교(천안)" },
  연세대학교: { 원주: "연세대학교(원주)" },
  전남대학교: { 여수: "전남대학교(여수캠퍼스)" },
  중앙대학교: { 안성: "중앙대학교 다빈치캠퍼스" },
  한양대학교: { 안산: "한양대학교(ERICA)" },
  홍익대학교: { 세종: "홍익대학교(세종)" },
};

const universities = catalog.filter((e) => e.kind === "university");
const nameCount = new Map();
for (const e of universities)
  nameCount.set(e.name, (nameCount.get(e.name) ?? 0) + 1);
// A campus variant of the base: "X(...)" or "X ...캠퍼스", never a graduate school.
const hasVariant = (base) =>
  [...hplace].some(
    (h) =>
      !h.includes("대학원") &&
      (h.startsWith(`${base}(`) ||
        (h.startsWith(`${base} `) && h.endsWith("캠퍼스"))),
  );
const city = (e) => {
  const place = e.detail.split("·")[1]?.trim() ?? "";
  return place.split(" ").at(-1).replace(/(시|군|구)$/, "");
};

const map = {};
for (const e of universities) {
  if (nameCount.get(e.name) === 1 && hplace.has(e.name)) {
    map[e.id] = e.name;
    continue;
  }
  if (e.name.includes("폴리텍")) continue;
  const base = e.name.replace(/\s+\S+캠퍼스$/, "");
  if (!/대학교$/.test(base)) continue;
  const branches = BRANCHES[base];
  if (branches) {
    const name = branches[city(e)] ?? base;
    if (hplace.has(name)) map[e.id] = name;
    continue;
  }
  if (e.name !== base) continue;
  for (const candidate of [base, base.replace(/^국립/, "")])
    if (hplace.has(candidate) && !hasVariant(candidate)) {
      map[e.id] = candidate;
      break;
    }
}

const out = new URL(
  "../../src/autofill/adapters/hplace/college-names.json",
  here,
);
writeFileSync(
  out,
  `${JSON.stringify({ catalogVersion, snapshot: SNAPSHOT, map }, null, 1)}\n`,
);
console.log(
  `universities ${universities.length}, mapped ${Object.keys(map).length}`,
);
