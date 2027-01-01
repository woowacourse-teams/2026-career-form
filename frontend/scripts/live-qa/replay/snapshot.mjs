// site-snapshots 저장소의 파일을 읽는다.
import { createHash } from "node:crypto";
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { extname, join, relative, sep } from "node:path";
import { gunzipSync } from "node:zlib";

export const JSON_TYPE = "application/json; charset=utf-8";
export const HTML_TYPE = "text/html; charset=utf-8";
const ASSET_TYPES = {
  ".css": "text/css",
  ".js": "application/javascript",
  ".png": "image/png",
  ".gif": "image/gif",
  ".ttf": "font/ttf",
  ".woff": "font/woff",
  ".woff2": "font/woff2",
};

/** 응답에서 항목의 배열. 배열이 다른 값 안에 있으면 `at`이 그 경로다(`data.list`). */
export const rowsOf = ({ at }, response) =>
  at ? at.split(".").reduce((value, key) => value?.[key], response) : response;

/** 응답의 나머지는 그대로 두고 항목의 배열만 바꾼다. */
function withRows({ at }, response, rows) {
  if (!at) return rows;
  const [key, ...rest] = at.split(".");
  return {
    ...response,
    [key]: rest.length
      ? withRows({ at: rest.join(".") }, response[key], rows)
      : rows,
  };
}

/** 부모 값이나 검색어 하나의 목록. 여러 목록을 글자로 감싸 한 파일에 담기도 한다(`key`). */
export const ownRows = ({ key }, response) =>
  key === undefined ? response : JSON.parse(response[key]);

/**
 * 사이트의 검색과 같이 이름에 검색어가 든 항목. 대소문자를 가리거나, 검색어로 시작하는 이름을 앞에
 * 두거나, 개수를 줄이는 사이트도 있다.
 */
export function matching(
  { match, caseSensitive, prefixFirst, limit },
  rows,
  word,
) {
  const text = (value) =>
    caseSensitive ? (value ?? "") : (value ?? "").toLowerCase();
  const later = (row) => !text(row[match]).startsWith(text(word));
  const found = rows.filter((row) => text(row[match]).includes(text(word)));
  if (prefixFirst) found.sort((a, b) => later(a) - later(b));
  return found.slice(0, limit);
}

export function snapshotReader(root) {
  /** 큰 목록은 압축해 둔다. */
  const read = (...parts) => {
    const content = readFileSync(join(root, ...parts));
    return parts.at(-1).endsWith(".gz") ? gunzipSync(content) : content;
  };
  return {
    text: (...parts) => read(...parts).toString("utf8"),
    exists: (...parts) => existsSync(join(root, ...parts)),
    /** 폴더 안의 모든 파일. 경로는 `/`로 나눈다. */
    files: (...parts) =>
      readdirSync(join(root, ...parts), {
        recursive: true,
        withFileTypes: true,
      })
        .filter((entry) => entry.isFile())
        .map((entry) =>
          relative(join(root, ...parts), join(entry.parentPath, entry.name))
            .split(sep)
            .join("/"),
        ),
    /** 화면 코드 묶음: 경로를 주면 파일을, 없으면 undefined를 돌려준다. */
    assets(...directory) {
      const index = JSON.parse(read(...directory, "index.json"));
      return (pathname) => {
        const file = index[pathname];
        if (!file) return;
        // 옛 방식의 목록에는 파일 이름만 있다.
        const name = file.f ?? file;
        return {
          body: read(...directory, name),
          contentType: file.ct ?? ASSET_TYPES[extname(name)],
        };
      };
    },
    /**
     * 응답 하나가 파일 하나인 화면 코드 묶음(`u` 주소, `h` 머리글, `b` base64 본문). 주소의 회사 자리
     * `{company}`를 채워 주소의 경로까지로 찾는다. 앞 폴더에 같은 주소가 있으면 그것을 쓴다.
     */
    responses(company, ...directories) {
      const files = new Map();
      for (const directory of directories.toReversed())
        for (const name of readdirSync(join(root, ...directory))) {
          const { u, h, b } = JSON.parse(read(...directory, name));
          const url = new URL(u.replaceAll("{company}", company));
          const type = h.find((header) => header.name === "content-type");
          files.set(url.origin + url.pathname, {
            body: Buffer.from(b, "base64"),
            contentType: type?.value,
          });
        }
      return (url) => files.get(url.origin + url.pathname);
    },
    /** 검색 응답: 종류와 요청 본문이 저장할 때와 같아야 한다. */
    search(directory, kind, body) {
      const key = createHash("sha1").update(`${kind}\n${body}`).digest("hex");
      const parts = [...directory, `${kind}-${key.slice(0, 16)}.json`];
      return existsSync(join(root, ...parts))
        ? { body: read(...parts), contentType: JSON_TYPE }
        : undefined;
    },
    /**
     * 목록표(`lists.json`)에 있는 목록의 응답. `word`는 검색어나 부모 값이다. 저장한 실제 응답이 먼저다.
     * 없으면 전체 목록에서 이름에 검색어가 든 항목만 남긴다. 전체 목록도 없으면 답하지 않는다.
     */
    list(directory, name, word) {
      const entry = JSON.parse(read(...directory, "lists.json")).find(
        (list) => list.name === name,
      );
      const saved = entry?.queries?.[word];
      if (typeof saved === "string")
        return { body: read(...directory, saved), contentType: JSON_TYPE };
      const load = (file) => JSON.parse(read(...directory, file));
      const json = (value) => ({
        body: JSON.stringify(value),
        contentType: JSON_TYPE,
      });
      const own = saved ?? entry?.files?.[word];
      if (own) return json(ownRows(own, load(own.file)));
      if (!entry?.match) return;
      const full = load(entry.file);
      const found = matching(entry, rowsOf(entry, full), word);
      // 이름에 없는 말로도 찾아 주는 사이트에서는 못 찾은 것이 없다는 뜻이 아니다.
      if (entry.hiddenWords && !found.length) return;
      return json(withRows(entry, full, found));
    },
  };
}
