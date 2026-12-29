import type { ReviewPlanItem } from "../review/review-plan";
import type { ApprovedWriteResult } from "../write/executor";
import { useEffect, useId, useRef, useState } from "react";
import styles from "./WorkflowResults.module.css";
import resultCss from "./WorkflowResults.module.css?inline";
import type { Profile } from "../../profile/model";
import type {
  EmptyRequiredField,
  EntryIssue,
  EntryReport,
} from "../adapters/workflow";
import type { WriteProgress } from "./progress-model";
import { buildResultModel } from "./result-model";
import { CompletedReview } from "./CompletedReview";
import { completedSections } from "./completed-section-rows";
import { summarySignature, type ResultSummary } from "./result-summary";
import { PendingResultRow } from "./PendingResultRow";
import { pendingResultPresentation } from "./pending-result-presentation";

export interface WorkflowResultsProps {
  progress?: readonly WriteProgress[];
  /** Rows the extension registered with the site's row save button. */
  savedRowKeys?: ReadonlySet<string>;
  wasWritten?(candidateId: string): boolean;
  progressIdFor?(candidateId: string): string | undefined;
  progressStateFor?(progressId: string): boolean;
  reviewItems: readonly ReviewPlanItem[];
  results: readonly ApprovedWriteResult[];
  profile?: Profile;
  fieldStateFor?(
    candidateId: string,
  ): { visible: boolean; value: string } | undefined;
  optionsFor?(candidateId: string): readonly string[];
  onLocate?(candidateId: string): boolean;
  operatedCategories?: readonly string[];
  onLocateSection?(candidateIds: readonly string[], category?: string): boolean;
  /** Files attached to the site's upload fields (names and field labels only). */
  attachments?: readonly { fileName: string; fieldLabel: string }[];
  onLocateAttachments?(): boolean;
  copyText?(value: string): Promise<void>;
  /** Reports what the result shows, for a summary the host keeps in memory. */
  onSummary?(summary: ResultSummary): void;
  /** Rows added in the page's own dialogs and the entries left to the user. */
  entryReport?: EntryReport;
  emptyRequired?: readonly EmptyRequiredField[];
}
export function WorkflowResults({
  progress,
  wasWritten,
  progressIdFor,
  progressStateFor,
  reviewItems,
  results,
  profile,
  fieldStateFor,
  optionsFor,
  onLocate,
  onLocateSection,
  attachments,
  onLocateAttachments,
  operatedCategories,
  copyText = (value) => navigator.clipboard.writeText(value),
  savedRowKeys,
  onSummary,
  entryReport,
  emptyRequired,
}: WorkflowResultsProps) {
  const tabsId = useId();
  const [selectedTab, setSelectedTab] = useState<
    "pending" | "completed" | null
  >(null);
  const model = buildResultModel({
    reviewItems,
    results,
    progress,
    profile,
    wasWritten,
    progressIdFor,
    progressStateFor,
    fieldStateFor,
    ...(savedRowKeys ? { savedRowKeys } : {}),
    ...(emptyRequired ? { emptyRequired } : {}),
  });
  const { completed, pending } = model;
  const savedRows = entryReport?.saved ?? [];
  const entryIssues = entryReport?.issues ?? [];
  const completedCount = savedRows.reduce(
    (sum, { count }) => sum + count,
    completed.length,
  );
  const pendingCount = pending.length + entryIssues.length;
  const summary: ResultSummary = {
    completed: completedCount,
    pending: pendingCount,
    sections: [
      // Rows the site saved are counted as entered, so the record lists them too.
      ...savedRows.map(({ section, count }) => ({
        label: section,
        rows: [
          { id: `saved:${section}`, label: `${count}줄 저장`, values: [] },
        ],
      })),
      ...completedSections(completed, reviewItems, profile, progressIdFor),
    ],
    pendingLabels: [
      ...entryIssues.map(({ entry, section }) => entry ?? section),
      ...pending.map(({ item }) => pendingResultPresentation(item).label),
    ],
  };
  const signature = summarySignature(summary);
  // The latest of both, read when the signature changes: a host that
  // re-renders on each report must not be reported to again.
  const report = useRef({ onSummary, summary });
  useEffect(() => {
    report.current = { onSummary, summary };
  });
  useEffect(() => {
    report.current.onSummary?.(report.current.summary);
  }, [signature]);
  const pendingGroups = new Map<string, typeof pending>();
  for (const entry of pending) {
    const category =
      progress
        ?.find((step) => `progress:${step.id}` === entry.id)
        ?.category.replaceAll("·", "/") ??
      pendingResultPresentation(entry.item).category;
    pendingGroups.set(category, [
      ...(pendingGroups.get(category) ?? []),
      entry,
    ]);
  }
  const activeTab = selectedTab ?? (pendingCount > 0 ? "pending" : "completed");
  const noFieldResults = completedCount === 0 && pendingCount === 0;
  return (
    <section className={styles.results}>
      {/* Keep scoped selectors with their markup when entry CSS is fetched later. */}
      <style>{resultCss}</style>
      <div
        className={`${styles.summary} ${noFieldResults ? "" : styles.visuallyHidden}`}
      >
        <div className={styles.summaryText} role="status" aria-atomic="true">
          <h3>
            {noFieldResults
              ? operatedCategories?.length
                ? "선택·검색 결과를 확인해 주세요"
                : "자동 기입으로 바뀐 값이 없어요"
              : "자동 기입을 마쳤어요"}
          </h3>
        </div>
      </div>
      <div className={styles.tiles} role="tablist" aria-label="기입 결과 구분">
        {(["pending", "completed"] as const).map((tab, index) => (
          <button
            key={tab}
            type="button"
            role="tab"
            data-state={tab}
            data-count={tab === "pending" ? pendingCount : completedCount}
            id={`${tabsId}-${tab}-tab`}
            aria-controls={`${tabsId}-${tab}-panel`}
            aria-selected={activeTab === tab}
            tabIndex={activeTab === tab ? 0 : -1}
            aria-label={`${tab === "pending" ? "확인 필요" : "입력 완료"} ${tab === "pending" ? pendingCount : completedCount}개`}
            onClick={() => setSelectedTab(tab)}
            onKeyDown={(event) => {
              if (
                !["ArrowLeft", "ArrowRight", "Home", "End"].includes(event.key)
              )
                return;
              event.preventDefault();
              const nextIndex =
                event.key === "Home" ? 0 : event.key === "End" ? 1 : 1 - index;
              const next = nextIndex === 0 ? "pending" : "completed";
              setSelectedTab(next);
              event.currentTarget.parentElement
                ?.querySelectorAll<HTMLButtonElement>('[role="tab"]')
                [nextIndex]?.focus();
            }}
          >
            {tab === "pending" ? "확인 필요" : "입력 완료"}{" "}
            <strong>{tab === "pending" ? pendingCount : completedCount}</strong>
          </button>
        ))}
      </div>
      <div
        role="tabpanel"
        id={`${tabsId}-pending-panel`}
        aria-labelledby={`${tabsId}-pending-tab`}
        tabIndex={0}
        hidden={activeTab !== "pending"}
      >
        <EntryIssues issues={entryIssues} />
        {pending.length > 0 ? (
          <section className={styles.review} aria-label="확인 필요한 항목">
            <p className={styles.reviewHint}>
              항목명으로 입력칸을 찾고, 값을 복사해 채워 주세요.
            </p>
            <div className={styles.reviewList}>
              {[...pendingGroups].map(([category, entries]) => (
                <section
                  key={category}
                  className={styles.pendingGroup}
                  aria-label={category}
                >
                  <h4 className={styles.pendingCategory}>{category}</h4>
                  {entries.map((entry) => {
                    const name = pendingResultPresentation(entry.item).label;
                    const same = entries.filter(
                      ({ item }) =>
                        pendingResultPresentation(item).label === name,
                    );
                    return (
                      <PendingResultRow
                        key={entry.id}
                        entry={entry}
                        profile={profile}
                        options={optionsFor?.(entry.id)}
                        onLocate={onLocate}
                        copyText={copyText}
                        position={
                          same.length > 1
                            ? {
                                index: same.indexOf(entry) + 1,
                                total: same.length,
                              }
                            : undefined
                        }
                      />
                    );
                  })}
                </section>
              ))}
            </div>
          </section>
        ) : (
          entryIssues.length === 0 && (
            <p className={styles.empty}>확인할 항목이 없어요.</p>
          )
        )}
      </div>
      <div
        role="tabpanel"
        id={`${tabsId}-completed-panel`}
        aria-labelledby={`${tabsId}-completed-tab`}
        tabIndex={0}
        hidden={activeTab !== "completed"}
      >
        {savedRows.map(({ section, count }) => (
          <div className={styles.row} key={section}>
            <div className={styles.heading} data-has-values="true">
              <span>{section}</span>
              <strong>{count}줄 저장</strong>
            </div>
          </div>
        ))}
        {completed.length > 0 ||
        !!operatedCategories?.length ||
        !!attachments?.length ? (
          <CompletedReview
            entries={completed}
            reviewItems={reviewItems}
            profile={profile}
            onLocate={onLocate}
            fieldStateFor={fieldStateFor}
            progressIdFor={progressIdFor}
            onLocateSection={onLocateSection}
            operatedCategories={operatedCategories}
            attachments={attachments}
            onLocateAttachments={onLocateAttachments}
          />
        ) : savedRows.length > 0 ? null : (
          <p className={styles.empty}>
            {noFieldResults
              ? "수동 복사로 돌아가 필요한 값을 복사해 주세요."
              : "입력 완료된 항목이 없어요."}
          </p>
        )}
      </div>
    </section>
  );
}

/** Entries of the page's own dialogs that need the user, grouped by section. */
function EntryIssues({ issues }: { issues: readonly EntryIssue[] }) {
  return [...new Set(issues.map(({ section }) => section))].map((section) => (
    <section key={section} className={styles.pendingGroup} aria-label={section}>
      <h4 className={styles.pendingCategory}>{section}</h4>
      {issues
        .filter((issue) => issue.section === section)
        .map(({ entry, reason, missing }, index) => (
          <article className={styles.row} key={index}>
            {entry && <strong>{entry}</strong>}
            <p className={styles.guidance}>{reason}</p>
            {missing && (
              <p className={styles.guidance}>
                빈 필수 칸: {missing.join(", ")}
              </p>
            )}
          </article>
        ))}
    </section>
  ));
}
