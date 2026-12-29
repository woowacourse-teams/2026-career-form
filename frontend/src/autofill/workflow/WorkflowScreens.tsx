import {
  useId,
  useState,
  type Dispatch,
  type KeyboardEvent,
  type ReactNode,
  type SetStateAction,
} from "react";
import type { AddressResult } from "../address/types";
import type {
  EntryPlan,
  EmptyRequiredField,
  EntryReport,
  WorkflowAdapter,
  WorkflowDiagnostic,
} from "../adapters/workflow";
import {
  reviewItemsForDisplay,
  type ReviewPlanItem,
} from "../review/review-plan";
import type { ApprovedWriteResult } from "../write/executor";
import styles from "../../autofill-demo/AutofillDemo.module.css";
import { WorkflowResults, type WorkflowResultsProps } from "./WorkflowResults";
import type { RowSaveManual, RowSaveManualReason } from "../generic/row-save";
import { genericItemReason } from "../generic/grade-reason-text";
import { resultFieldLabel } from "./result-label";
import type { ResultSummary } from "./result-summary";
import resultStyles from "./WorkflowResults.module.css";
import resultCss from "./WorkflowResults.module.css?inline";
import { WorkflowLoading, type WriteProgress } from "./WorkflowLoading";
import { WorkflowError, type WorkflowErrorKind } from "./WorkflowError";
import type { WorkflowActivity } from "./progress-model";
import type { Profile } from "../../profile/model";
import { usePanelHeading, type PanelHeading } from "./panel-heading";
import {
  Header,
  mappingLabel,
  statusLabel,
  interactionLabel,
  currentPreview,
  type PreparationItem,
  type Stage,
} from "./workflow-model";

const DEFAULT_CONDITIONAL_REVIEW_REASON =
  "지원서 조건을 확인한 뒤 선택해 주세요.";

type ReviewTab = "planned" | "needs-review" | "blocked";

function reasonFor(item: ReviewPlanItem): string {
  return item.genericGrade ? genericItemReason(item) : item.reason;
}

interface WorkflowScreensProps {
  exitInToolbar?: boolean;
  /** Local profile-file attachment step shown under the fill results. */
  attachmentSection?: ReactNode;
  wasWritten?: WorkflowResultsProps["wasWritten"];
  progressIdFor?: WorkflowResultsProps["progressIdFor"];
  progressStateFor?: WorkflowResultsProps["progressStateFor"];
  activity?: WorkflowActivity;
  progress?: readonly WriteProgress[];
  developerMode?: boolean;
  writeTotal?: number;
  writeDone?: number;
  fieldStateFor?: WorkflowResultsProps["fieldStateFor"];
  profile?: Profile;
  optionsFor?(candidateId: string): readonly string[];
  currentCategory?: string;
  analysisSummary?: {
    mode: "ADAPTER" | "GENERIC";
    durationMs: number;
    fieldCount: number;
    matchedCount: number;
  };
  stage: Stage;
  preparationItems: readonly PreparationItem[];
  warnings: readonly string[];
  revealedPreparationKeys: ReadonlySet<string>;
  selectedPreparationKeys: ReadonlySet<string>;
  setRevealedPreparationKeys: Dispatch<SetStateAction<ReadonlySet<string>>>;
  setSelectedPreparationKeys: Dispatch<SetStateAction<ReadonlySet<string>>>;
  executePreparation(): Promise<void>;
  reviewItems: readonly ReviewPlanItem[];
  partial: boolean;
  toggleReviewItem(candidateId: string): void;
  executeWrites(): Promise<void>;
  results: readonly ApprovedWriteResult[];
  addressResult?: AddressResult;
  adapter: WorkflowAdapter;
  workflowDiagnostics: readonly WorkflowDiagnostic[];
  /** Our own wording for why the run stopped; shown to everyone when interrupted. */
  exceptionTitle: string;
  /** Defaults to an interruption; start errors name their own kind. */
  exceptionKind?: WorkflowErrorKind;
  /** Raw text for developer mode only. */
  exceptionDetail?: string;
  onRetry?(): void;
  unsupportedImageUrl?: string;
  writingImageUrl?: string;
  unsupportedKind?: "v1" | "builder";
  onLocate?(candidateId: string): boolean;
  operatedCategories?: readonly string[];
  onLocateSection?(candidateIds: readonly string[], category?: string): boolean;
  attachments?: readonly { fileName: string; fieldLabel: string }[];
  onLocateAttachments?(): boolean;
  onExit(): void;
  onRestart?(): void;
  onResultSummary?(summary: ResultSummary): void;
  manualRevealedLabels?: readonly string[];
  /** Generic path only: rows the extension saved with their own save button. */
  /** Rows the extension registered with the site's row save button. */
  savedRowKeys?: ReadonlySet<string>;
  rowSave?: {
    saved: number;
    manual: readonly RowSaveManual[];
    stopped: readonly string[];
  };
  /** Rows waiting for the user's approval (stage "entry-review"). */
  entryPlan?: EntryPlan;
  entryReport?: EntryReport;
  emptyRequired?: readonly EmptyRequiredField[];
  fillEntryRows?(): Promise<void>;
  declineEntryRows?(): void;
}

const ROW_SAVE_REASON: Record<RowSaveManualReason, string> = {
  "row-incomplete": "기입하지 못한 칸이 있어 저장하지 않았어요.",
  "already-registered": "이미 등록된 항목으로 보여 다시 저장하지 않았어요.",
  "button-disabled": "저장 버튼이 비활성이라 누르지 않았어요.",
  unconfirmed: "저장 버튼을 눌렀지만 등록을 확인하지 못했어요.",
  stopped: "같은 영역 앞 줄의 등록을 확인하지 못해 누르지 않았어요.",
};

function stageHeading(stage: Stage, interrupted: boolean): PanelHeading {
  if (stage === "preparation-review")
    return { title: "입력 항목 준비", step: "1 / 2" };
  if (stage === "review")
    return { title: "기입 확인", titleLabel: "자동 기입 확인", step: "2 / 2" };
  if (stage === "entry-review") return { title: "기입 확인", step: "2 / 2" };
  if (stage === "writing") return { title: "기입 중", step: "2 / 2" };
  if (stage === "result" || interrupted) return { title: "기입 결과" };
  return {};
}

function AnalysisNotices({
  partial,
  warnings,
}: {
  partial: boolean;
  warnings: readonly string[];
}) {
  return (
    <>
      {partial && (
        <aside className={styles.safety}>
          일부 필드는 분석하지 못해 자동 기입 대상에서 제외했습니다.
        </aside>
      )}
      {[...new Set(warnings)].map((warning) => (
        <aside className={styles.safety} key={warning}>
          분석 경고:{" "}
          {warning === "UNRESOLVED_FIELD"
            ? "일부 필드를 연결하지 못했습니다."
            : warning === "LLM_UNAVAILABLE"
              ? "LLM 분석 일부 미완료"
              : warning}
        </aside>
      ))}
    </>
  );
}

const GENERIC_STOP_REASON = "문제가 생겨 안전하게 멈췄어요.";

/**
 * Why the run stopped, shown above the fill results. Only our own fixed
 * wording reaches the page; raw error text stays in developer-mode details.
 */
function StopNotice({
  reason,
  detail,
  developerMode,
}: {
  reason?: string;
  detail?: string;
  developerMode: boolean;
}) {
  const trimmed = reason?.trim();
  const cause = trimmed
    ? /[.!?]$/.test(trimmed)
      ? trimmed
      : `${trimmed}.`
    : GENERIC_STOP_REASON;
  return (
    <aside className={styles.safety} role="alert">
      <h3>자동 기입을 멈췄어요</h3>
      <p>
        <span>{cause}</span>{" "}
        <span>
          이미 입력한 값은 그대로 있어요. 남은 항목은 아래 결과에서 확인해
          주세요.
        </span>
      </p>
      {developerMode && detail && (
        <details className={styles.errorDetails}>
          <summary>오류 정보</summary>
          <pre>{detail}</pre>
        </details>
      )}
    </aside>
  );
}

/** Marks what the row will do; the row itself stays a jump to the field. */
function CheckMark({ on }: { on: boolean }) {
  return (
    <span className={resultStyles.checkMark} data-on={on} aria-hidden="true">
      {on && (
        <svg
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="3"
          strokeLinecap="round"
          strokeLinejoin="round"
        >
          <path d="m5 12 5 5 9-10" />
        </svg>
      )}
    </span>
  );
}

export function WorkflowScreens({
  exitInToolbar = false,
  wasWritten,
  progressIdFor,
  progressStateFor,
  progress,
  developerMode = true,
  writeTotal,
  writeDone,
  activity,
  fieldStateFor,
  profile,
  optionsFor,
  stage,
  preparationItems,
  warnings,
  executePreparation,
  reviewItems,
  partial,
  toggleReviewItem,
  executeWrites,
  results,
  addressResult,
  analysisSummary,
  exceptionTitle,
  exceptionKind = "interrupted",
  exceptionDetail,
  onRetry,
  unsupportedImageUrl,
  writingImageUrl,
  unsupportedKind,
  onExit,
  onRestart,
  onResultSummary,
  onLocate,
  onLocateSection,
  attachments,
  onLocateAttachments,
  operatedCategories,
  currentCategory,
  manualRevealedLabels = [],
  rowSave,
  savedRowKeys,
  entryPlan,
  entryReport,
  emptyRequired,
  fillEntryRows,
  declineEntryRows,
  attachmentSection,
}: WorkflowScreensProps) {
  const reviewTabsId = useId();
  // A run that stopped after it started keeps the fill result screen and says
  // why it stopped there; only start failures use the separate error screen.
  const interrupted = stage === "exception" && exceptionKind === "interrupted";
  const inPanel = usePanelHeading(stageHeading(stage, interrupted));
  const [pickedReviewTab, setPickedReviewTab] = useState<ReviewTab | null>(
    null,
  );
  if (stage === "analyzing" || stage === "writing") {
    return (
      <WorkflowLoading
        developerMode={developerMode}
        writingImageUrl={writingImageUrl}
        total={writeTotal}
        done={writeDone}
        progress={progress}
        writing={stage === "writing"}
        currentCategory={currentCategory}
        activity={activity}
      />
    );
  }

  if (stage === "preparation-review") {
    const runnableItems = preparationItems.filter((item) => item.runnable);
    const additions = preparationItems.reduce(
      (count, item) => count + (item.requiredAdditions ?? 0),
      0,
    );
    const unavailableCount = preparationItems.length - runnableItems.length;
    return (
      <div className={`${styles.screen} ${resultStyles.results}`}>
        {!inPanel && <Header step="1 / 2" title="입력 항목 준비" />}
        <p className={styles.lead}>
          필요한 입력칸을 준비한 뒤 자동 기입할 항목만 확인합니다.
        </p>
        <div className={styles.countCard}>
          <strong>{runnableItems.length}개 준비</strong>
          <span>
            {additions > 0
              ? `입력 행 ${additions}개를 추가합니다.`
              : "현재 화면의 입력 행을 그대로 사용합니다."}
          </span>
          {unavailableCount > 0 && (
            <small>
              {unavailableCount}개 항목은 저장된 값이 없어 직접 선택이
              필요합니다.
            </small>
          )}
        </div>
        {warnings.map((warning) => (
          <aside className={styles.safety} key={warning}>
            분석 경고:{" "}
            {warning === "MANUAL_REVEAL_REQUIRED"
              ? "수동으로 펼쳐야 하는 영역이 있습니다."
              : warning === "LLM_UNAVAILABLE"
                ? "준비 항목을 분석하지 못했습니다. 현재 입력칸으로 계속합니다."
                : warning}
          </aside>
        ))}
        <div className={styles.act}>
          <button
            className={styles.primary}
            type="button"
            onClick={() => void executePreparation()}
          >
            준비하고 계속
          </button>
        </div>
      </div>
    );
  }

  if (stage === "review") {
    const isCalendar = (item: ReviewPlanItem) =>
      item.analysis?.writePlan?.command === "SELECT_DATE";
    const selectedCount = reviewItems.filter(
      (item) => item.selected && !item.disabled,
    ).length;
    // Only generic documents carry a grade. Static and component documents
    // keep their calendar and search fields in review regardless of selection.
    const tiered = reviewItems.some((item) => item.genericGrade);
    const displayedItems = reviewItemsForDisplay(reviewItems);
    // Panel membership follows what will be written automatically. On the
    // generic path a selected, available item belongs to the planned panel even
    // when its write plan opens a calendar or a search popup.
    const exceptionalItems = displayedItems.filter(
      (item) =>
        item.status !== "available" ||
        !item.selected ||
        item.genericGrade === "BLOCKED" ||
        (!tiered && (isCalendar(item) || item.searchValuePlan !== undefined)),
    );
    const plannedItems = displayedItems.filter(
      (item) =>
        item.selected && !item.disabled && !exceptionalItems.includes(item),
    );
    const plannedCount = tiered ? plannedItems.length : selectedCount;
    const blockedItems = tiered
      ? exceptionalItems.filter((item) => item.genericGrade === "BLOCKED")
      : [];
    const needsReviewItems = tiered
      ? exceptionalItems.filter((item) => item.genericGrade !== "BLOCKED")
      : exceptionalItems;
    const itemCountByTab: Record<ReviewTab, number> = {
      planned: plannedItems.length,
      "needs-review": needsReviewItems.length,
      blocked: blockedItems.length,
    };
    const tabOrder: readonly ReviewTab[] = tiered
      ? ["planned", "needs-review", "blocked"]
      : ["planned", "needs-review"];
    const reviewTab =
      pickedReviewTab && tabOrder.includes(pickedReviewTab)
        ? pickedReviewTab
        : needsReviewItems.length > 0
          ? "needs-review"
          : (tabOrder.find((tab) => itemCountByTab[tab] > 0) ?? "needs-review");
    const moveReviewTab = (
      event: KeyboardEvent<HTMLButtonElement>,
      from: ReviewTab,
    ) => {
      const last = tabOrder.length - 1;
      const index = tabOrder.indexOf(from);
      const target =
        event.key === "ArrowRight"
          ? tabOrder[index === last ? 0 : index + 1]
          : event.key === "ArrowLeft"
            ? tabOrder[index === 0 ? last : index - 1]
            : event.key === "Home"
              ? tabOrder[0]
              : event.key === "End"
                ? tabOrder[last]
                : undefined;
      if (!target) return;
      event.preventDefault();
      setPickedReviewTab(target);
      event.currentTarget.parentElement
        ?.querySelectorAll<HTMLButtonElement>('[role="tab"]')
        [tabOrder.indexOf(target)]?.focus();
    };
    return (
      <div className={styles.screen}>
        <style>{resultCss}</style>
        {!inPanel && <Header step="2 / 2" title="자동 기입 확인" />}
        <div
          className={`${resultStyles.summary} ${resultStyles.visuallyHidden}`}
        >
          <div
            className={resultStyles.summaryText}
            role="status"
            aria-atomic="true"
          >
            <h3>자동 기입할 항목을 확인해 주세요</h3>
          </div>
        </div>
        <div
          className={resultStyles.counts}
          role="tablist"
          aria-label="자동 기입 확인 구분"
        >
          <button
            type="button"
            role="tab"
            data-state="completed"
            id={`${reviewTabsId}-planned-tab`}
            aria-controls={`${reviewTabsId}-planned-panel`}
            aria-label={`자동 기입 예정 ${plannedCount}`}
            aria-selected={reviewTab === "planned"}
            tabIndex={reviewTab === "planned" ? 0 : -1}
            onClick={() => setPickedReviewTab("planned")}
            onKeyDown={(event) => moveReviewTab(event, "planned")}
          >
            기입 예정 <strong>{plannedCount}</strong>
          </button>
          <button
            type="button"
            role="tab"
            data-state="pending"
            id={`${reviewTabsId}-needs-review-tab`}
            aria-controls={`${reviewTabsId}-needs-review-panel`}
            aria-selected={reviewTab === "needs-review"}
            tabIndex={reviewTab === "needs-review" ? 0 : -1}
            onClick={() => setPickedReviewTab("needs-review")}
            onKeyDown={(event) => moveReviewTab(event, "needs-review")}
          >
            확인 필요 <strong>{needsReviewItems.length}</strong>
          </button>
          {tiered && (
            <button
              type="button"
              role="tab"
              data-state="pending"
              id={`${reviewTabsId}-blocked-tab`}
              aria-controls={`${reviewTabsId}-blocked-panel`}
              aria-selected={reviewTab === "blocked"}
              tabIndex={reviewTab === "blocked" ? 0 : -1}
              onClick={() => setPickedReviewTab("blocked")}
              onKeyDown={(event) => moveReviewTab(event, "blocked")}
            >
              입력 불가 <strong>{blockedItems.length}</strong>
            </button>
          )}
        </div>
        <section
          role="tabpanel"
          id={`${reviewTabsId}-planned-panel`}
          aria-labelledby={`${reviewTabsId}-planned-tab`}
          hidden={reviewTab !== "planned"}
          className={resultStyles.review}
        >
          {plannedItems.length > 0 ? (
            plannedItems.map((item) => (
              <article className={resultStyles.row} key={item.candidateId}>
                <div
                  className={`${resultStyles.heading} ${resultStyles.reviewHeading}`}
                  data-has-values="true"
                >
                  <CheckMark on={true} />
                  <button
                    type="button"
                    className={resultStyles.locate}
                    aria-label={`${resultFieldLabel(item)} 필드로 이동`}
                    disabled={!onLocate}
                    onClick={() => onLocate?.(item.candidateId)}
                  >
                    <span>{resultFieldLabel(item)}</span>
                    {onLocate && <span aria-hidden="true">↗</span>}
                  </button>
                  <div className={resultStyles.valueGroup}>
                    <span className={resultStyles.previewValue}>
                      {item.previewValue}
                    </span>
                  </div>
                </div>
              </article>
            ))
          ) : (
            <p className={resultStyles.empty}>자동 기입 예정 항목이 없어요.</p>
          )}
        </section>
        <AnalysisNotices partial={partial} warnings={warnings} />
        {reviewTab === "needs-review" && needsReviewItems.length > 0 && (
          <p className={resultStyles.guidance}>
            자동 기입에서 제외할 항목이 있는지 확인해 주세요.
          </p>
        )}
        {tiered && (
          <section
            role="tabpanel"
            id={`${reviewTabsId}-blocked-panel`}
            aria-labelledby={`${reviewTabsId}-blocked-tab`}
            hidden={reviewTab !== "blocked"}
            className={resultStyles.review}
            aria-label="입력 불가 항목"
          >
            {blockedItems.length === 0 && (
              <p className={resultStyles.empty}>입력 불가 항목이 없어요.</p>
            )}
            {blockedItems.map((item) => (
              <article className={resultStyles.row} key={item.candidateId}>
                <div
                  className={`${resultStyles.heading} ${resultStyles.reviewHeading}`}
                  data-has-values="true"
                >
                  <CheckMark on={false} />
                  <button
                    type="button"
                    className={resultStyles.locate}
                    aria-label={`${resultFieldLabel(item)} 필드로 이동`}
                    disabled={!onLocate}
                    onClick={() => onLocate?.(item.candidateId)}
                  >
                    <span>{resultFieldLabel(item)}</span>
                    {onLocate && <span aria-hidden="true">↗</span>}
                  </button>
                  <div className={resultStyles.valueGroup}>
                    <span className={resultStyles.previewValue}>
                      {item.previewValue}
                    </span>
                  </div>
                </div>
                {reasonFor(item) && (
                  <p className={resultStyles.guidance}>{reasonFor(item)}</p>
                )}
                <small
                  className={resultStyles.writtenTag}
                  data-generic-grade={item.genericGrade}
                >
                  입력 불가
                </small>
              </article>
            ))}
          </section>
        )}
        <section
          role="tabpanel"
          id={`${reviewTabsId}-needs-review-panel`}
          aria-labelledby={`${reviewTabsId}-needs-review-tab`}
          hidden={reviewTab !== "needs-review"}
          className={resultStyles.review}
          aria-label="확인 필요한 항목"
        >
          {needsReviewItems.length === 0 && (
            <p className={resultStyles.empty}>확인할 항목이 없어요.</p>
          )}
          {needsReviewItems.map((item) => {
            return (
              <article className={resultStyles.row} key={item.candidateId}>
                <div
                  className={`${resultStyles.heading} ${resultStyles.reviewHeading}`}
                  data-has-values="true"
                >
                  <CheckMark on={item.selected} />
                  <button
                    type="button"
                    className={resultStyles.locate}
                    aria-label={`${resultFieldLabel(item)} 필드로 이동`}
                    disabled={!onLocate}
                    onClick={() => onLocate?.(item.candidateId)}
                  >
                    <span>{resultFieldLabel(item)}</span>
                    {onLocate && <span aria-hidden="true">↗</span>}
                  </button>
                  <div className={resultStyles.valueGroup}>
                    <span className={resultStyles.previewValue}>
                      {item.previewValue}
                    </span>
                    {(item.status !== "available" ||
                      isCalendar(item) ||
                      !item.selected) &&
                      !item.disabled && (
                        <button
                          className={resultStyles.copyButton}
                          type="button"
                          aria-label={`${item.fieldLabel} ${
                            item.status === "conflict"
                              ? item.selected
                                ? "기존 값 유지하기"
                                : "프로필 값으로 바꾸기"
                              : item.selected
                                ? "제외하기"
                                : "포함하기"
                          }`}
                          onClick={() => {
                            setPickedReviewTab(reviewTab);
                            toggleReviewItem(item.candidateId);
                          }}
                        >
                          {item.status === "conflict"
                            ? item.selected
                              ? "기존 값 유지"
                              : "프로필 값으로 바꾸기"
                            : item.selected
                              ? "제외"
                              : "포함"}
                        </button>
                      )}
                  </div>
                </div>
                {reasonFor(item) &&
                  reasonFor(item) !== DEFAULT_CONDITIONAL_REVIEW_REASON && (
                    <p className={resultStyles.guidance}>{reasonFor(item)}</p>
                  )}
                {item.genericGrade
                  ? item.genericGrade !== "AUTO" && (
                      <small
                        className={resultStyles.writtenTag}
                        data-generic-grade={item.genericGrade}
                      >
                        {item.genericGrade === "REVIEW"
                          ? "확인 필요"
                          : "입력 불가"}
                      </small>
                    )
                  : item.status !== "needs-review" && (
                      <small className={resultStyles.writtenTag}>
                        {statusLabel(item)}
                      </small>
                    )}
              </article>
            );
          })}
        </section>
        <div className={styles.act}>
          <button
            className={styles.primary}
            type="button"
            onClick={() => void executeWrites()}
          >
            {selectedCount > 0
              ? `${selectedCount}개 항목 기입하기`
              : "선택하지 않고 계속"}
          </button>
        </div>
      </div>
    );
  }

  if (stage === "entry-review" && entryPlan) {
    return (
      <div className={styles.screen}>
        <style>{resultCss}</style>
        {!inPanel && <Header step="2 / 2" title="기입 확인" />}
        <p className={styles.lead}>
          항목마다 입력 창을 열어 채우고 저장하기를 눌러요.
        </p>
        <div role="list" aria-label="추가할 줄">
          {entryPlan.sections.map(({ title, count }) => (
            <div role="listitem" className={resultStyles.row} key={title}>
              <div className={resultStyles.heading} data-has-values="true">
                <span>{title}</span>
                <strong>
                  {count === undefined ? "선택지에 있는 자격만" : `${count}줄`}
                </strong>
              </div>
            </div>
          ))}
        </div>
        <div className={styles.act}>
          <button
            className={styles.primary}
            type="button"
            onClick={() => void fillEntryRows?.()}
          >
            {entryPlan.total > 0
              ? `${entryPlan.total}줄 기입하기`
              : "줄 기입하기"}
          </button>
          <button
            className={styles.grayButton}
            type="button"
            onClick={declineEntryRows}
          >
            줄 추가하지 않기
          </button>
        </div>
      </div>
    );
  }

  if (stage === "result" || interrupted) {
    return (
      <div className={`${styles.screen} ${styles.resultScreen}`}>
        {!inPanel && <h2 className={styles.resultTitle}>기입 결과</h2>}
        {interrupted && (
          <StopNotice
            reason={exceptionTitle}
            detail={exceptionDetail}
            developerMode={developerMode}
          />
        )}
        {entryReport?.waiting && (
          <div role="status" aria-label="이어서 채울 항목">
            <strong>막힌 항목 {entryReport.waiting.remaining}개 남음</strong>
            <p className={styles.lead}>
              {entryReport.waiting.missing?.length
                ? `빈 필수 칸: ${entryReport.waiting.missing.join(", ")}`
                : "열린 창을 확인해 주세요."}
            </p>
            <p className={styles.lead}>저장하거나 닫으면 다음 항목이 열려요.</p>
          </div>
        )}
        <WorkflowResults
          wasWritten={wasWritten}
          progressIdFor={progressIdFor}
          progressStateFor={progressStateFor}
          progress={progress}
          fieldStateFor={fieldStateFor}
          profile={profile}
          optionsFor={optionsFor}
          results={results}
          reviewItems={reviewItems}
          onLocate={onLocate}
          onLocateSection={onLocateSection}
          attachments={attachments}
          onLocateAttachments={onLocateAttachments}
          operatedCategories={operatedCategories}
          onSummary={onResultSummary}
          {...(savedRowKeys ? { savedRowKeys } : {})}
          entryReport={entryReport}
          emptyRequired={emptyRequired}
        />
        {attachmentSection}
        {manualRevealedLabels.length > 0 && (
          <section aria-label="직접 확인할 새 칸">
            <h3>직접 확인할 새 칸</h3>
            <ul>
              {manualRevealedLabels.map((label, index) => (
                <li key={index}>{label}</li>
              ))}
            </ul>
          </section>
        )}
        {rowSave && rowSave.manual.length > 0 && (
          <section aria-label="직접 저장할 줄">
            <h3>직접 저장할 줄</h3>
            {rowSave.stopped.length > 0 && (
              <p>등록을 확인하지 못해 같은 영역의 이후 줄 저장을 멈췄어요.</p>
            )}
            <ul>
              {rowSave.manual.map((row) => (
                <li key={row.recordKey}>
                  {row.recordLabel}: {ROW_SAVE_REASON[row.reason]}
                </li>
              ))}
            </ul>
          </section>
        )}
        {addressResult && addressResult.status !== "written" && (
          <details className={styles.addressResult}>
            <summary>주소 확인 필요</summary>
            <p>주소 직접 확인 필요: {addressResult.reason}</p>
          </details>
        )}
        {inPanel && onRestart ? (
          // The panel's title row already goes back; one action is left here.
          <div className={styles.act}>
            <button
              className={`${styles.grayButton} ${styles.restartButton}`}
              type="button"
              onClick={onRestart}
            >
              다시 자동 기입
            </button>
          </div>
        ) : (
          (inPanel || !exitInToolbar) && (
            <div className={styles.act}>
              <button
                className={styles.grayButton}
                type="button"
                aria-label={inPanel ? undefined : "수동 복사로 돌아가기"}
                onClick={onExit}
              >
                돌아가기
              </button>
            </div>
          )
        )}
      </div>
    );
  }

  if (stage === "unsupported") {
    return (
      <div className={`${styles.screen} ${styles.unsupportedScreen}`}>
        {unsupportedImageUrl && (
          <img
            className={styles.unsupportedImage}
            src={unsupportedImageUrl}
            alt="안전모를 쓰고 X 표시를 든 카피바라"
          />
        )}
        <h2 className={styles.unsupportedTitle}>아직 지원하지 않아요</h2>
        <p className={styles.lead}>
          이 지원서 페이지는 아직 자동 기입을 지원하지 않아요. 수동 복사는 계속
          사용할 수 있어요.
        </p>
        {unsupportedKind && (
          <p className={styles.lead}>
            이 채용 사이트의 지원서 방식(
            {unsupportedKind === "v1" ? "신형 지원자 앱" : "경력 빌더형"})은
            아직 지원하지 않아요.
          </p>
        )}
        {!exitInToolbar && (
          <button className={styles.grayButton} type="button" onClick={onExit}>
            수동 복사로 돌아가기
          </button>
        )}
      </div>
    );
  }

  return (
    <WorkflowError
      kind={exceptionKind}
      developerMode={developerMode}
      detail={exceptionDetail}
      onRetry={onRetry}
      onBack={exitInToolbar ? undefined : onExit}
    />
  );
}
