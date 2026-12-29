import styles from "./WorkflowResults.module.css";

export interface ListedRow {
  readonly id: string;
  readonly label: string;
  readonly values: readonly string[];
  /** Whether there is a field on the page to move to. */
  readonly locatable: boolean;
}

/** The written items of one section: a name on the left, its values on the right. */
export function SectionRows({
  section,
  rows,
  unreachable,
  onLocate,
}: {
  section: string;
  rows: readonly ListedRow[];
  /** Rows whose field could not be reached; they stay listed but turn off. */
  unreachable: readonly string[];
  onLocate(rowId: string): void;
}) {
  return (
    <ul className={styles.sectionRows} aria-label={`${section} 입력 항목`}>
      {rows.map((row) => {
        const content = (
          <>
            <span className={styles.sectionRowName}>{row.label}</span>
            <span className={styles.sectionRowValues}>
              {row.values.map((value, index) => (
                <span key={index}>{value}</span>
              ))}
            </span>
          </>
        );
        return (
          <li key={row.id}>
            {row.locatable ? (
              <button
                type="button"
                className={styles.sectionRow}
                aria-label={`${row.label} ${row.values.join(", ")} 칸 보기`}
                disabled={unreachable.includes(row.id)}
                onClick={() => onLocate(row.id)}
              >
                {content}
              </button>
            ) : (
              <div className={styles.sectionRow}>{content}</div>
            )}
          </li>
        );
      })}
    </ul>
  );
}
