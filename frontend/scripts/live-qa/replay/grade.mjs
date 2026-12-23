// 정답표와 화면 값의 비교. 정답은 사람이 적고, 실행 결과로 만들지 않는다.

/** 정답에 적은 칸만 비교한다. 적지 않은 칸은 보지 않는다. */
export function compare(expected, actual, path = "") {
  if (expected !== null && typeof expected === "object")
    return Object.entries(expected).flatMap(([key, value]) =>
      compare(value, actual?.[key], path ? `${path}.${key}` : key),
    );
  return [{ path, expected, actual: actual ?? null, ok: expected === actual }];
}

/** 알려진 버그의 칸은 틀려도 실패가 아니고, 맞게 바뀌면 표에서 지우라고 알린다. */
export function grade({ expected, known = {} }, actual) {
  const cells = compare(expected, actual);
  const unknown = Object.keys(known).filter(
    (path) => !cells.some((cell) => cell.path === path),
  );
  if (unknown.length) throw new Error(`정답표에 없는 알려진 버그: ${unknown}`);
  return {
    total: cells.length,
    wrong: cells.filter((cell) => !cell.ok && !known[cell.path]),
    known: cells
      .filter((cell) => !cell.ok && known[cell.path])
      .map((cell) => ({ ...cell, issue: known[cell.path] })),
    fixed: cells
      .filter((cell) => cell.ok && known[cell.path])
      .map((cell) => ({ ...cell, issue: known[cell.path] })),
  };
}
