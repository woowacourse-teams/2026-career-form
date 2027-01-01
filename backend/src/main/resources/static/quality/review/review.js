import { accessHeaders, clearAccess } from "../access.js";

const API = "/api/v1/quality/review";
const PAGE = "/quality/review/";
const CAUSES = { NEW_SITE: "새 사이트", NEW_FIELD: "새 칸", MISMATCH: "AI의 답이 달라짐" };
const NAME_RECIPES = {
  KOREAN_FULL_NAME: "성 + 이름",
  HANJA_FULL_NAME: "한자 성 + 이름",
  ENGLISH_FULL_NAME_GIVEN_FIRST: "영문 이름 + 성",
  ENGLISH_FULL_NAME_FAMILY_FIRST: "영문 성 + 이름",
};
const DATE_PARTS = { YEAR: "연도", MONTH: "월", DAY: "일" };
const INFERENCES = {
  PAIRED_DATE: "짝 날짜로 추론",
  LANGUAGE_SCORE: "어학 점수로 추론",
  LANGUAGE_GRADE: "어학 등급으로 추론",
};

const status = document.getElementById("review-status");
const waitingRows = document.getElementById("review-waiting-rows");
const waitingEmpty = document.getElementById("review-waiting-empty");
const sheetPanel = document.getElementById("review-sheet");
const policyRows = document.getElementById("review-policy-rows");
const policiesEmpty = document.getElementById("review-policies-empty");

class ApiError extends Error {
  constructor(code) {
    super(`review api ${code}`);
    this.code = code;
  }
}

function element(tag, text, className) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = text;
  if (className) node.className = className;
  return node;
}

function say(text) {
  status.textContent = text;
}

function leave() {
  clearAccess();
  location.replace(PAGE);
}

async function api(path, options = {}) {
  const response = await fetch(API + path, {
    method: options.method ?? "GET",
    credentials: "omit",
    headers: { ...accessHeaders(), ...(options.body === undefined ? {} : { "Content-Type": "application/json" }) },
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  });
  if (response.status === 401) leave();
  if (!response.ok) throw new ApiError(response.status);
  return response.status === 204 ? undefined : response.json();
}

/** 실패를 사람이 다음에 할 일을 알 수 있는 말로 바꾼다. */
function failure(error, fallback) {
  if (!(error instanceof ApiError)) return "연결을 확인한 뒤 다시 시도해 주세요.";
  if (error.code === 401) return "로그인이 만료되었습니다. 다시 로그인해 주세요.";
  if (error.code === 503) {
    return "지금 불러올 수 없습니다. 정책을 아직 올리지 못했거나 저장소가 응답하지 않습니다. 잠시 후 다시 시도해 주세요.";
  }
  return fallback;
}

function button(label, className, action) {
  const node = element("button", label, className);
  node.type = "button";
  node.addEventListener("click", action);
  return node;
}

/** 사이트 첫 화면으로 가는 링크. 서버가 준 주소가 https가 아니면 글자로만 보인다. */
function siteName(site) {
  if (typeof site.link !== "string" || !site.link.startsWith("https://")) return document.createTextNode(site.host);
  const anchor = element("a", site.host);
  anchor.setAttribute("href", site.link);
  anchor.target = "_blank";
  anchor.rel = "noopener noreferrer";
  return anchor;
}

function row(values) {
  const line = element("tr");
  values.forEach(value => {
    const cell = element("td");
    cell.append(value instanceof Node ? value : String(value ?? "-"));
    line.append(cell);
  });
  return line;
}

function showNumbers(summary) {
  const share = summary.policyShare;
  const requested = share.total > 0;
  number("review-number-waiting", `${summary.waitingSites}곳`);
  number("review-number-policies", `${summary.policies}개`);
  number("review-number-share", requested ? `${Math.round((share.decidedByPolicy / share.total) * 100)}%` : "-",
    requested ? `${share.total}칸 가운데 ${share.decidedByPolicy}칸` : "요청 없음");
}

function number(id, value, detail) {
  const box = document.getElementById(id);
  box.querySelector("[data-value]").textContent = value;
  if (detail !== undefined) box.querySelector("[data-detail]").textContent = detail;
}

function showWaiting(sites) {
  waitingRows.replaceChildren(...sites.map(site => {
    const open = button("열기", "review-action", () => openSheet(site.siteId));
    open.dataset.openSheet = site.siteId;
    const line = row([siteName(site), CAUSES[site.cause] ?? site.cause, site.waitingFields, site.requests, site.days,
      site.lastRequestedOn, open]);
    line.dataset.waitingSite = site.siteId;
    return line;
  }));
  waitingEmpty.hidden = sites.length > 0;
}

function showPolicies(policies) {
  policyRows.replaceChildren(...policies.map(policy => {
    const line = row([siteName(policy), policy.approved, policy.excluded, policy.unfilled, policy.decidedOn,
      policy.lastRequestedOn, policy.skippedAlone, policy.waitingFields, deleteButton(policy)]);
    line.dataset.policySite = policy.siteId;
    return line;
  }));
  policiesEmpty.hidden = policies.length > 0;
}

/** 괄호 안에 적는 것. 프로필 항목 이름이 있으면 그 이름을, 없으면 조합 방식을 적는다. */
function source(answer) {
  const [kind, detail] = (answer.binding ?? "").split(":");
  const recipe = kind === "NAME" ? NAME_RECIPES[detail] ?? detail : null;
  if (kind === "DATE_PART" && answer.profileFieldKey) {
    return `${answer.profileFieldKey}의 ${DATE_PARTS[detail] ?? detail}`;
  }
  if (answer.profileFieldKey) return recipe ? `${answer.profileFieldKey}, ${recipe}` : answer.profileFieldKey;
  return recipe ?? "무응답";
}

function answerText(answer) {
  return `${answer.exampleValue ?? "예시 값 없음"} (${source(answer)})`;
}

function flag(kind, label) {
  const node = element("span", label, "review-flag");
  node.dataset.flag = kind;
  return node;
}

function flags(field) {
  return [
    field.review ? flag("review", "다시 볼 칸") : null,
    field.lowConfidence ? flag("low-confidence", "확신도 낮음") : null,
    field.sameName ? flag("same-name", "같은 이름의 칸이 더 있음") : null,
    field.sameAnswer ? flag("same-answer", "같은 답의 칸이 더 있음") : null,
    field.inference ? flag("inference", INFERENCES[field.inference] ?? field.inference) : null,
  ].filter(Boolean);
}

/** `칸 이름 : 예시 값 (프로필 항목)` 한 줄. 체크된 채 열리고, 뺄 칸만 체크를 푼다. */
function lineItem(field) {
  const item = element("li", undefined, "review-line");
  item.dataset.line = field.signature;
  const label = element("label");
  const box = element("input");
  box.type = "checkbox";
  box.checked = true;
  box.dataset.signature = field.signature;
  label.append(box, element("span", `${field.name} : ${answerText(field)}`, "review-answer"), ...flags(field));
  item.append(label);
  if (field.review) {
    item.append(element("p", `AI가 최근 낸 답 : ${answerText(field.review)}. 체크를 두면 지금 답을 그대로 둡니다.`,
      "review-again"));
  }
  return item;
}

function sectionBlock(section) {
  const block = element("section", undefined, "review-section");
  const list = element("ul");
  list.append(...section.fields.map(lineItem));
  block.append(element("h3", section.name ? `${section.name} (${section.category})` : section.category), list);
  return block;
}

function unfilledBlock(fields) {
  const block = element("section", undefined, "review-section review-unfilled");
  block.id = "review-unfilled";
  const list = element("ul");
  list.append(...fields.map(field => element("li", `${field.name} (${field.seen}회 관측)`)));
  block.append(element("h3", "채우지 않는 칸"),
    element("p", "응답에 답이 나가지 않던 칸입니다. 확인을 누르면 채우지 않는 칸으로 정해집니다.", "review-guide"), list);
  return block;
}

function showSheet(sheet) {
  const head = element("div", undefined, "section-head");
  head.append(element("h2", sheet.host), siteName({ host: "사이트 첫 화면 열기", link: sheet.link }));
  const confirm = button("확인", "review-primary", () => decide(sheet, confirm, reopen));
  confirm.id = "review-confirm";
  const reopen = button("장 다시 열기", "review-action", () => openSheet(sheet.siteId));
  reopen.id = "review-reopen";
  reopen.hidden = true;
  const actions = element("div", undefined, "review-actions");
  actions.append(confirm, reopen, button("닫기", "review-action", closeSheet), deleteButton(sheet));
  sheetPanel.replaceChildren(head,
    element("p", "모든 칸이 체크된 채 열립니다. 뺄 칸만 체크를 풀고 확인을 누르세요.", "review-guide"),
    ...sheet.sections.map(sectionBlock), ...(sheet.unfilled.length > 0 ? [unfilledBlock(sheet.unfilled)] : []), actions);
  sheetPanel.dataset.siteId = sheet.siteId;
  sheetPanel.hidden = false;
}

function closeSheet() {
  sheetPanel.replaceChildren();
  delete sheetPanel.dataset.siteId;
  sheetPanel.hidden = true;
}

async function openSheet(siteId) {
  say("");
  try {
    showSheet(await api(`/sheets/${encodeURIComponent(siteId)}`));
  } catch (error) {
    closeSheet();
    say(error.code === 404 ? "이 사이트에는 지금 정할 칸이 없습니다." : failure(error, "장을 열지 못했습니다."));
    if (error.code === 404) await load();
  }
}

async function decide(sheet, confirm, reopen) {
  const excluded = Array.from(sheetPanel.querySelectorAll("[data-signature]"))
    .filter(box => !box.checked)
    .map(box => box.dataset.signature);
  confirm.disabled = true;
  try {
    const result = await api(`/sheets/${encodeURIComponent(sheet.siteId)}/decision`,
      { method: "POST", body: { revision: sheet.revision, excluded } });
    closeSheet();
    await load();
    say(`${sheet.host}의 칸을 정했습니다. 통과 ${result.approved}칸, 뺌 ${result.excluded}칸, 채우지 않음 ${result.unfilled}칸`);
  } catch (error) {
    // 사람이 본 장과 다른 내용은 정책이 되지 않는다. 확인을 잠그고 다시 열게 한다.
    if (error.code === 409 || error.code === 400) {
      reopen.hidden = false;
      say("그사이 장의 내용이 달라졌습니다. 장을 다시 열어 확인해 주세요.");
      return;
    }
    confirm.disabled = false;
    say(error.code === 404 ? "이 사이트에는 지금 정할 칸이 없습니다." : failure(error, "정하지 못했습니다. 잠시 후 다시 시도해 주세요."));
  }
}

/** 한 번 누르면 묻고, 한 번 더 눌러야 지운다. */
function deleteButton(site) {
  const node = button("삭제", "review-danger", async () => {
    if (node.dataset.armed !== "true") {
      node.dataset.armed = "true";
      node.textContent = "한 번 더 누르면 삭제";
      say(`${site.host}의 관측과 정책을 지우려면 한 번 더 누르세요. 지운 뒤에는 처음부터 다시 모읍니다.`);
      return;
    }
    node.disabled = true;
    try {
      await api(`/sites/${encodeURIComponent(site.siteId)}`, { method: "DELETE" });
      if (sheetPanel.dataset.siteId === site.siteId) closeSheet();
      await load();
      say(`${site.host}의 관측과 정책을 지웠습니다.`);
    } catch (error) {
      node.disabled = false;
      node.dataset.armed = "false";
      node.textContent = "삭제";
      say(failure(error, "지우지 못했습니다. 잠시 후 다시 시도해 주세요."));
    }
  });
  node.dataset.deleteSite = site.siteId;
  return node;
}

async function load() {
  try {
    const [summary, waiting, policies] = await Promise.all([api("/summary"), api("/sheets"), api("/policies")]);
    showNumbers(summary);
    showWaiting(waiting.sheets);
    showPolicies(policies.policies);
  } catch (error) {
    say(failure(error, "지금 불러올 수 없습니다. 잠시 후 다시 시도해 주세요."));
  }
}

function showTab(name) {
  document.querySelectorAll("[data-tab]").forEach(tab => tab.setAttribute("aria-pressed", String(tab.dataset.tab === name)));
  document.getElementById("review-waiting").hidden = name !== "waiting";
  document.getElementById("review-policies").hidden = name !== "policies";
}

document.querySelectorAll("[data-tab]").forEach(tab => tab.addEventListener("click", () => showTab(tab.dataset.tab)));
document.getElementById("review-refresh").addEventListener("click", () => {
  say("");
  load();
});
document.getElementById("logout").addEventListener("click", leave);
load();
