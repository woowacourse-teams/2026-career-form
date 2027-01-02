// 저장본에 빠진 목록이 있는지 목록표(`lists.json`)와 파일을 맞춰 본다.
import { readdirSync } from "node:fs";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";
import { parseArgs } from "node:util";
import { matching, ownRows, rowsOf, snapshotReader } from "./snapshot.mjs";

/** 이름이 같은 항목의 순서는 사이트가 정하므로 비교하지 않는다. */
function agrees({ hiddenWords }, filtered, real) {
  const [ours, theirs] = [filtered, real].map((rows) =>
    rows.map((row) => JSON.stringify(row)).sort(),
  );
  return hiddenWords
    ? ours.every((row) => theirs.includes(row))
    : ours.join() === theirs.join();
}

/** 빠졌거나 어긋난 것 */
export function missing(snapshots, directory) {
  const found = [];
  const lists = JSON.parse(snapshots.text(...directory, "lists.json"));
  const used = new Set();
  const has = (label, file) => {
    used.add(file);
    if (snapshots.exists(...directory, file)) return true;
    found.push(`${label}: 파일 없음 (${file})`);
    return false;
  };
  const load = (label, file) =>
    has(label, file)
      ? JSON.parse(snapshots.text(...directory, file))
      : undefined;
  const count = (label, expected, rows) => {
    if (rows && rows.length !== expected)
      found.push(`${label}: 항목이 ${expected}개가 아니라 ${rows.length}개`);
  };

  const full = new Map();
  for (const list of lists.filter(({ scope }) => scope === "FULL")) {
    const response = load(list.name, list.file);
    full.set(list.name, response && rowsOf(list, response));
    count(list.name, list.count, full.get(list.name));
  }
  for (const list of lists) {
    const { name, scope, parents, files, reason, queries } = list;
    if (scope === "QUERIES" && !reason)
      found.push(`${name}: 전체 목록을 받지 못한 이유가 없음`);
    if (scope === "BY_PARENT") {
      for (const [value, own] of Object.entries(files)) {
        const label = `${name} ${value}`;
        const response = load(label, own.file);
        count(
          label,
          own.count,
          response && rowsOf(list, ownRows(own, response)),
        );
      }
      const values = parents.flatMap(
        ({ list: parent, code, values: fixed }) =>
          fixed ?? (full.get(parent) ?? []).map((row) => row[code]),
      );
      for (const value of new Set(values))
        if (!files[value]) found.push(`${name}: ${value}의 목록이 없음`);
    }
    for (const [word, saved] of Object.entries(queries ?? {})) {
      const label = `${name} ${word}`;
      const file = saved.file ?? saved;
      if (!has(label, file) || !full.get(name)) continue;
      const filtered = matching(list, full.get(name), word);
      const real = rowsOf(list, ownRows(saved, load(label, file)));
      if (!agrees(list, filtered, real))
        found.push(`${label}: 전체 목록을 거른 결과가 실제 응답과 다름`);
    }
  }
  for (const folder of new Set([...used].map((path) => path.split("/")[0])))
    for (const path of snapshots.files(...directory, folder))
      if (!used.has(`${folder}/${path}`))
        found.push(`${folder}/${path}: 목록표에 없는 파일`);
  return found;
}

function main() {
  const { values: options } = parseArgs({
    options: {
      snapshots: { type: "string", default: process.env.SITE_SNAPSHOTS },
      site: { type: "string" },
    },
  });
  if (!options.snapshots) {
    console.error("site-snapshots 저장소의 위치를 --snapshots로 알려 주세요.");
    return 2;
  }
  const root = resolve(options.snapshots);
  const snapshots = snapshotReader(root);
  const sites = readdirSync(root).filter(
    (site) =>
      snapshots.exists(site, "shared") &&
      (!options.site || site === options.site),
  );
  if (!sites.length) {
    console.error(`저장본이 없음: ${options.site ?? root}`);
    return 2;
  }
  let failed = false;
  for (const site of sites) {
    if (!snapshots.exists(site, "shared", "lists.json")) {
      console.log(`${site}: 목록표가 없어 확인하지 않음`);
      failed ||= options.site === site;
      continue;
    }
    const found = missing(snapshots, [site, "shared"]);
    console.log(
      `${site}: ${found.length ? `빠진 것 ${found.length}개` : "빠진 것 없음"}`,
    );
    for (const line of found) console.log(`  ${line}`);
    failed ||= found.length > 0;
  }
  return failed ? 1 : 0;
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? "").href)
  process.exit(main());
