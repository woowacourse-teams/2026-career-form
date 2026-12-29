import { useEffect, useId, useMemo, useRef, useState } from "react";

import type { ResultRecord } from "../autofill/workflow/result-summary";
import { SectionRows } from "../autofill/workflow/SectionRows";
import resultStyles from "../autofill/workflow/WorkflowResults.module.css";
import resultCss from "../autofill/workflow/WorkflowResults.module.css?inline";
import { createFieldPresentation } from "../autofill/write/field-presentation";
import styles from "./ResultRecordView.module.css";
import { formatResultTime } from "./result-time";

interface ResultRecordViewProps {
  at: number;
  record: ResultRecord;
  pageDocument: Document;
}

type Tab = "pending" | "completed";
type Locate = (key: string, element: HTMLElement | undefined) => void;

/** A section as on the result screen, without the checkbox that confirms it. */
function RecordSection({
  section,
  unreachable,
  locate,
}: {
  section: ResultRecord["sections"][number];
  unreachable: readonly string[];
  locate: Locate;
}) {
  const contentId = useId();
  // Collapsed first, as on the result screen: values show once asked for.
  const [collapsed, setCollapsed] = useState(true);
  const sectionKey = `section:${section.label}`;
  const canLocate =
    section.rows.some(({ element }) => element) &&
    !unreachable.includes(sectionKey);
  return (
    <li className={resultStyles.summaryCategory}>
      <div className={resultStyles.categoryHeading}>
        <h4>
          <button
            type="button"
            className={resultStyles.categoryLocate}
            aria-label={`${section.label} 구역 보기`}
            disabled={!canLocate}
            onClick={() =>
              // The first field still on the page, looked up when asked.
              locate(
                sectionKey,
                section.rows.find(({ element }) => element?.isConnected)
                  ?.element,
              )
            }
          >
            {section.label}
            <span aria-hidden="true">{canLocate ? "↗" : ""}</span>
          </button>
        </h4>
        <button
          type="button"
          className={resultStyles.toggleSummary}
          data-detail="true"
          aria-label={`${section.label} 요약 ${collapsed ? "펼치기" : "접기"}`}
          aria-expanded={!collapsed}
          aria-controls={contentId}
          onClick={() => setCollapsed(!collapsed)}
        >
          {section.rows.length}개 입력{" "}
          <span aria-hidden="true">{collapsed ? "⌄" : "⌃"}</span>
        </button>
      </div>
      <div id={contentId} hidden={collapsed}>
        <SectionRows
          section={section.label}
          rows={section.rows.map(({ id, label, values, element }) => ({
            id,
            label,
            values,
            locatable: !!element,
          }))}
          unreachable={unreachable}
          onLocate={(rowId) =>
            locate(rowId, section.rows.find((row) => row.id === rowId)?.element)
          }
        />
      </div>
    </li>
  );
}

/**
 * An earlier run, shown as the result screen showed it: the two counts and
 * the sections with what was entered. It has no checkboxes, because a later
 * run may have written over it; a row still leads to its field as long as
 * that field is on the page.
 */
export function ResultRecordView({
  at,
  record,
  pageDocument,
}: ResultRecordViewProps) {
  const tabsId = useId();
  const region = useRef<HTMLElement>(null);
  // The card that opened this is gone, so the record takes the focus.
  useEffect(() => region.current?.focus(), []);
  const presentation = useMemo(
    () => createFieldPresentation(pageDocument),
    [pageDocument],
  );
  // Leaving the record leaves no mark on the page.
  useEffect(() => () => presentation.clear(), [presentation]);
  const [unreachable, setUnreachable] = useState<readonly string[]>([]);
  const locate: Locate = (key, element) => {
    if (!presentation.showElement(element))
      setUnreachable((current) => [...current, key]);
  };
  const [picked, setPicked] = useState<Tab | null>(null);
  const tab = picked ?? (record.pending > 0 ? "pending" : "completed");
  const tabs: readonly { id: Tab; name: string; count: number }[] = [
    { id: "pending", name: "확인 필요", count: record.pending },
    { id: "completed", name: "입력 완료", count: record.completed },
  ];
  return (
    <section
      ref={region}
      className={styles.record}
      aria-label="지난 기입 결과"
      tabIndex={-1}
    >
      {/* Keep scoped selectors with their markup when entry CSS is fetched later. */}
      <style>{resultCss}</style>
      <h2 className={styles.title}>{formatResultTime(at)} 결과</h2>
      <div className={resultStyles.results}>
        <div
          className={resultStyles.tiles}
          role="tablist"
          aria-label="기입 결과 구분"
        >
          {tabs.map(({ id, name, count }) => (
            <button
              key={id}
              type="button"
              role="tab"
              data-state={id}
              data-count={count}
              id={`${tabsId}-${id}-tab`}
              aria-controls={`${tabsId}-${id}-panel`}
              aria-selected={tab === id}
              aria-label={`${name} ${count}개`}
              onClick={() => setPicked(id)}
            >
              {name} <strong>{count}</strong>
            </button>
          ))}
        </div>
        <div
          role="tabpanel"
          id={`${tabsId}-pending-panel`}
          aria-labelledby={`${tabsId}-pending-tab`}
          hidden={tab !== "pending"}
        >
          {record.pendingLabels.length > 0 ? (
            <ul className={styles.pendingList} aria-label="확인 필요한 항목">
              {record.pendingLabels.map((label, index) => (
                <li key={index}>{label}</li>
              ))}
            </ul>
          ) : (
            <p className={resultStyles.empty}>확인할 항목이 없어요.</p>
          )}
        </div>
        <div
          role="tabpanel"
          id={`${tabsId}-completed-panel`}
          aria-labelledby={`${tabsId}-completed-tab`}
          hidden={tab !== "completed"}
        >
          {unreachable.length > 0 && (
            <p className={resultStyles.completedUnavailable} role="status">
              이 구역으로 이동할 수 없어요. 지원서에서 직접 확인해 주세요.
            </p>
          )}
          {record.sections.length > 0 ? (
            <ul
              className={resultStyles.categories}
              aria-label="범주별 입력 결과"
            >
              {record.sections.map((section) => (
                <RecordSection
                  key={section.label}
                  section={section}
                  unreachable={unreachable}
                  locate={locate}
                />
              ))}
            </ul>
          ) : (
            <p className={resultStyles.empty}>입력 완료된 항목이 없어요.</p>
          )}
        </div>
      </div>
    </section>
  );
}
