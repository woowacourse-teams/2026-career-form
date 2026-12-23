// site-snapshots 저장소의 파일을 읽는다.
import { createHash } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import { join } from "node:path";

export const JSON_TYPE = "application/json; charset=utf-8";
export const HTML_TYPE = "text/html; charset=utf-8";

export function snapshotReader(root) {
  const read = (...parts) => readFileSync(join(root, ...parts));
  return {
    text: (...parts) => read(...parts).toString("utf8"),
    /** 화면 코드 묶음: 경로를 주면 파일을, 없으면 undefined를 돌려준다. */
    assets(...directory) {
      const index = JSON.parse(read(...directory, "index.json"));
      return (pathname) => {
        const file = index[pathname];
        return (
          file && { body: read(...directory, file.f), contentType: file.ct }
        );
      };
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
