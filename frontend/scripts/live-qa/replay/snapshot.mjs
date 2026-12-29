// site-snapshots 저장소의 파일을 읽는다.
import { createHash } from "node:crypto";
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { extname, join } from "node:path";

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

export function snapshotReader(root) {
  const read = (...parts) => readFileSync(join(root, ...parts));
  return {
    text: (...parts) => read(...parts).toString("utf8"),
    exists: (...parts) => existsSync(join(root, ...parts)),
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
  };
}
