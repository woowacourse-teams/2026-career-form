import { useEffect, useMemo, useState } from "react";

import type { ResultRecord } from "../autofill/workflow/result-summary";
import { createFieldPresentation } from "../autofill/write/field-presentation";
import styles from "./ResultRecordView.module.css";
import { formatResultTime } from "./result-time";

interface ResultRecordViewProps {
  at: number;
  record: ResultRecord;
  pageDocument: Document;
}

/**
 * An earlier run as it ended: what was entered and what was left to check.
 * It has no checkboxes, because a later run may have written over it; a row
 * still leads to its field as long as that field is on the page.
 */
export function ResultRecordView({
  at,
  record,
  pageDocument,
}: ResultRecordViewProps) {
  const presentation = useMemo(
    () => createFieldPresentation(pageDocument),
    [pageDocument],
  );
  // Leaving the record leaves no mark on the page.
  useEffect(() => () => presentation.clear(), [presentation]);
  const [unreachable, setUnreachable] = useState<readonly string[]>([]);
  const locate = (key: string, element: HTMLElement | undefined) => {
    if (!presentation.showElement(element))
      setUnreachable((current) => [...current, key]);
  };
  return (
    <section className={styles.record} aria-label="지난 기입 결과">
      <h2 className={styles.title}>{formatResultTime(at)} 결과</h2>
      <p className={styles.counts}>
        <span className={styles.completed}>입력 완료 {record.completed}</span>
        {" · "}
        <span className={styles.pending}>확인 필요 {record.pending}</span>
      </p>
      {unreachable.length > 0 && (
        <p className={styles.notice} role="status">
          이 구역으로 이동할 수 없어요. 지원서에서 직접 확인해 주세요.
        </p>
      )}
      {record.sections.map((section) => {
        const sectionKey = `section:${section.label}`;
        const first = section.rows.find(({ element }) => element)?.element;
        return (
          <section
            key={section.label}
            className={styles.section}
            aria-label={section.label}
          >
            <h3>
              {first ? (
                <button
                  type="button"
                  className={styles.sectionName}
                  aria-label={`${section.label} 구역 보기`}
                  disabled={unreachable.includes(sectionKey)}
                  onClick={() => locate(sectionKey, first)}
                >
                  {section.label}
                </button>
              ) : (
                section.label
              )}
            </h3>
            <ul aria-label={`${section.label} 입력 항목`}>
              {section.rows.map((row) => {
                const content = (
                  <>
                    <span className={styles.rowName}>{row.label}</span>
                    <span className={styles.rowValues}>
                      {row.values.map((value, index) => (
                        <span key={index}>{value}</span>
                      ))}
                    </span>
                  </>
                );
                return (
                  <li key={row.id}>
                    {row.element ? (
                      <button
                        type="button"
                        className={styles.row}
                        aria-label={`${row.label} ${row.values.join(", ")} 칸 보기`}
                        disabled={unreachable.includes(row.id)}
                        onClick={() => locate(row.id, row.element)}
                      >
                        {content}
                      </button>
                    ) : (
                      <div className={styles.row}>{content}</div>
                    )}
                  </li>
                );
              })}
            </ul>
          </section>
        );
      })}
      {record.pendingLabels.length > 0 && (
        <section className={styles.section} aria-label="확인 필요한 항목">
          <h3>확인 필요</h3>
          <ul>
            {record.pendingLabels.map((label, index) => (
              <li key={index} className={styles.row}>
                <span className={styles.rowName}>{label}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
    </section>
  );
}
