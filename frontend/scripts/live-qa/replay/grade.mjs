// 정답표와 화면 값의 비교. 정답은 사람이 적고, 실행 결과로 만들지 않는다.

/**
 * 칸을 비워 두어도 되는 이유. 앞의 네 가지는 `harness/policies/autofill-visual-evidence.md`와 같고 뒤의
 * 두 가지는 저장본 검사에만 쓴다. 다른 이유로 비는 칸은 버그이므로 `known`에 Issue 번호로 적는다.
 */
export const BLANK = {
  notInProfile: "프로필에 항목이 없음",
  file: "확장이 저장하지 않는 파일의 첨부",
  applicant: "본인이 쓰거나 확인하는 칸",
  ambiguous: "후보가 여럿이라 정할 수 없음",
  notReplayed: "저장본이 흉내 내지 않는 기능",
  notGiven: "이 시나리오의 가짜 프로필에 값을 넣지 않음",
};

// 지원서의 칸이 아니라 화면 전체의 상태다.
const NOT_ROWS = /^(pending|openDialogs|openPopups|masterShown)(\.|$)/;

/** 정답에 적은 칸을 비교한다. 숨었거나 잠긴 칸은 `{ off, value }`다. */
export function compare(expected, actual, path = "") {
  if (expected !== null && typeof expected === "object")
    return Object.entries(expected).flatMap(([key, value]) =>
      compare(value, actual?.[key], path ? `${path}.${key}` : key),
    );
  const shown = actual?.off ? actual.value : actual;
  return [{ path, expected, actual: shown ?? null, ok: expected === shown }];
}

/** 화면에서 읽은 칸을 펼친다. 줄이 없는 구역은 빈 칸 하나로 보고, 화면에 없는 칸(null)은 뺀다. */
function cellsOf(actual, path = "") {
  if (actual === null || actual === undefined) return [];
  if (typeof actual !== "object") return [{ path, value: actual }];
  if (actual.off) return [{ path, value: actual.value, off: actual.off }];
  const entries = Object.entries(actual);
  if (!entries.length) return [{ path, value: "" }];
  return entries.flatMap(([key, value]) =>
    cellsOf(value, path ? `${path}.${key}` : key),
  );
}

/** 반복되는 줄의 순번을 뺀 이름: `직장경력 2.부서`는 `직장경력.부서`, `careers.0.salary`는 `careers.salary` */
const nameOf = (path) => path.replace(/[ .]\d+(?=\.|$)/g, "");

/** 정답이 없는 칸을 비워 두는 이유(`blank`)와 맞춰 본다. */
function checkBlanks({ expected, blank = {} }, actual) {
  const rows = cellsOf(actual).filter(
    ({ path, off }) => off !== "숨김" && !NOT_ROWS.test(path),
  );
  if (!rows.length) throw new Error("화면에서 읽은 줄이 없음");
  const answered = new Set(
    compare(expected, actual).map(({ path }) => path.replace(/\.length$/, "")),
  );
  const open = rows.filter(({ path }) => !answered.has(path));
  const explained = new Set();
  const filled = [];
  const unused = [];
  for (const [name, reason] of Object.entries(blank)) {
    if (!Object.values(BLANK).includes(reason))
      throw new Error(`정해 두지 않은 이유: ${name}`);
    const cells = [
      ...open.filter(({ path }) => nameOf(path) === name),
      // 묶음 이름 하나로 적은 이유는 묶음 전체가 비어야 맞다. 채워진 묶음의 빈 칸을 가리지 않는다.
      ...rows.filter(({ path }) => nameOf(path).startsWith(`${name}.`)),
    ];
    if (!cells.length) unused.push(name);
    for (const { path, value } of cells) {
      explained.add(path);
      if (value !== "" && value !== false)
        filled.push({ path, expected: "", actual: value, ok: false });
    }
  }
  return {
    filled,
    unused,
    unanswered: open
      .filter(({ path, off }) => !off && !explained.has(path))
      .map(({ path, value }) => ({ path, value })),
  };
}

/**
 * 알려진 버그의 칸은 틀려도 실패가 아니고, 맞게 바뀌면 표에서 지우라고 알린다. 화면에 보이는데 정답도
 * 이유도 없는 칸은 `unanswered`, 화면에 없거나 정답이 이미 있는 칸의 이유는 `unused`로 알린다.
 */
export function grade({ expected, known = {}, blank }, actual) {
  const cells = compare(expected, actual);
  const unknown = Object.keys(known).filter(
    (path) => !cells.some((cell) => cell.path === path),
  );
  if (unknown.length) throw new Error(`정답표에 없는 알려진 버그: ${unknown}`);
  const { filled, unanswered, unused } = checkBlanks(
    { expected, blank },
    actual,
  );
  return {
    total: cells.length,
    wrong: [
      ...cells.filter((cell) => !cell.ok && !known[cell.path]),
      ...filled,
    ],
    known: cells
      .filter((cell) => !cell.ok && known[cell.path])
      .map((cell) => ({ ...cell, issue: known[cell.path] })),
    fixed: cells
      .filter((cell) => cell.ok && known[cell.path])
      .map((cell) => ({ ...cell, issue: known[cell.path] })),
    unanswered,
    unused,
  };
}
