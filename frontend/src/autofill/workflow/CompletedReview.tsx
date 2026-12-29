import { useId, useState } from "react";
import type { WorkflowResultsProps } from "./WorkflowResults";
import type { WriteProgress } from "./progress-model";
import { sectionRow, type SectionRow } from "./completed-section-rows";
import { useSectionDetails } from "./section-details";
import styles from "./WorkflowResults.module.css";

type Props = Pick<
  WorkflowResultsProps,
  | "reviewItems"
  | "profile"
  | "onLocate"
  | "fieldStateFor"
  | "onLocateSection"
  | "progressIdFor"
  | "operatedCategories"
  | "attachments"
  | "onLocateAttachments"
> & { entries: readonly WriteProgress[] };
interface SummaryCategory {
  label: string;
  targets: string[];
  count: number;
  /** The written items, listed when the section is expanded. */
  rows: SectionRow[];
  signature: string;
  operated?: boolean;
  /** Attached files listed in the category body (names and labels only). */
  files?: NonNullable<Props["attachments"]>;
}

const ATTACHMENT_CATEGORY = "첨부 파일";

function summarize({
  entries,
  reviewItems,
  profile,
  fieldStateFor,
  progressIdFor,
  operatedCategories,
  attachments,
}: Props): SummaryCategory[] {
  const groups = new Map<string, SummaryCategory>();
  for (const entry of entries) {
    // Never bind an earlier scan's candidate ID to a new field.
    const item = reviewItems.find(
      (item) =>
        item.candidateId === entry.candidateId &&
        (!progressIdFor || progressIdFor(item.candidateId) === entry.id),
    );
    const category = entry.category.replaceAll("·", "/");
    const group = groups.get(category) ?? {
      label: category,
      targets: [],
      count: 0,
      rows: [],
      signature: "",
    };
    if (item) group.targets.push(item.candidateId);
    group.count++;
    group.rows.push(sectionRow(entry, item, profile));
    const live = item ? fieldStateFor?.(item.candidateId) : undefined;
    // The live value only invalidates a previous check; it is never rendered or persisted.
    group.signature += JSON.stringify([
      entry.id,
      item?.candidateId,
      item?.analysis?.valueBinding?.profileFieldKey ?? item?.profileFieldKey,
      item?.itemIndex,
      item?.profileEntryId,
      live?.visible,
      live?.value,
    ]);
    groups.set(category, group);
  }
  for (const label of operatedCategories ?? []) {
    const group = groups.get(label) ?? {
      label,
      targets: [],
      count: 0,
      rows: [],
      signature: "operation",
    };
    group.operated = true;
    groups.set(label, group);
  }
  if (attachments?.length)
    groups.set(ATTACHMENT_CATEGORY, {
      label: ATTACHMENT_CATEGORY,
      targets: [],
      count: attachments.length,
      rows: [],
      // Only names and labels invalidate a check; nothing else is rendered.
      signature: JSON.stringify(
        attachments.map(({ fileName, fieldLabel }) => [fileName, fieldLabel]),
      ),
      files: attachments,
    });
  return [...groups.values()];
}

function CategorySummary({
  category,
  confirmed,
  onConfirm,
  onLocateSection,
  onLocateAttachments,
  onLocate,
}: {
  category: SummaryCategory;
  confirmed: boolean;
  onConfirm(): void;
  onLocateSection?: Props["onLocateSection"];
  onLocateAttachments?: Props["onLocateAttachments"];
  onLocate?: Props["onLocate"];
}) {
  const contentId = useId();
  // With details the section opens only from its count button.
  const details = useSectionDetails();
  const [collapsed, setCollapsed] = useState(details);
  const [previousConfirmed, setPreviousConfirmed] = useState(confirmed);
  const [unavailable, setUnavailable] = useState(false);
  const [unreachable, setUnreachable] = useState<readonly string[]>([]);
  if (previousConfirmed !== confirmed) {
    setPreviousConfirmed(confirmed);
    if (confirmed || !details) setCollapsed(confirmed);
  }
  // In the heading with details, so it shows while the section is collapsed.
  const notice = (unavailable || unreachable.length > 0) && (
    <p className={styles.completedUnavailable} role="status">
      이 구역으로 이동할 수 없어요. 지원서에서 직접 확인해 주세요.
    </p>
  );
  const countLabel = confirmed
    ? "확인 완료"
    : category.count
      ? `${category.count}개 ${category.files ? "첨부" : "입력"}`
      : "선택·검색 확인";
  const locateSection = () => {
    if (
      !(category.files
        ? onLocateAttachments?.()
        : onLocateSection?.(targets, category.label))
    )
      setUnavailable(true);
  };
  const targets = category.targets;
  const canLocate =
    (category.files
      ? !!onLocateAttachments
      : !!onLocateSection && (targets.length > 0 || category.operated)) &&
    !unavailable;
  return (
    <li className={styles.summaryCategory} data-reviewed={confirmed}>
      <div className={styles.categoryHeading}>
        {/* Stays in the heading, so a section can be unchecked while collapsed. */}
        <input
          type="checkbox"
          className={styles.sectionCheck}
          checked={confirmed}
          aria-label={`${category.label} 확인했어요`}
          title="이 구역 확인했어요"
          onChange={onConfirm}
        />
        <h4>
          <button
            type="button"
            className={styles.categoryLocate}
            aria-label={
              collapsed && !details
                ? `${category.label} ${confirmed ? "확인 완료, " : ""}요약 펼치기`
                : `${category.label} 구역 보기`
            }
            disabled={(details || !collapsed) && !canLocate}
            onClick={() => {
              if (collapsed && !details) setCollapsed(false);
              else locateSection();
            }}
          >
            {category.label}
            <span aria-hidden="true">
              {confirmed
                ? "✓"
                : (details || !collapsed) && canLocate
                  ? "↗"
                  : ""}
            </span>
          </button>
        </h4>
        {details && category.count === 0 ? (
          // Nothing to list, so nothing to expand.
          <span className={styles.toggleSummary} data-static="true">
            {countLabel}
          </span>
        ) : (
          <button
            type="button"
            className={styles.toggleSummary}
            data-detail={details || undefined}
            aria-label={`${category.label} 요약 ${collapsed ? "펼치기" : "접기"}`}
            aria-expanded={!collapsed}
            aria-controls={contentId}
            onClick={() => setCollapsed(!collapsed)}
          >
            {countLabel} <span aria-hidden="true">{collapsed ? "⌄" : "⌃"}</span>
          </button>
        )}
      </div>
      {details && notice}
      <div id={contentId} hidden={collapsed}>
        {!details && notice}
        {details && category.rows.length > 0 && (
          <ul
            className={styles.sectionRows}
            aria-label={`${category.label} 입력 항목`}
          >
            {category.rows.map((row) => {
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
              const candidateId = row.candidateId;
              return (
                <li key={row.id}>
                  {candidateId && onLocate ? (
                    <button
                      type="button"
                      className={styles.sectionRow}
                      aria-label={`${row.label} ${row.values.join(", ")} 칸 보기`}
                      disabled={unreachable.includes(row.id)}
                      onClick={() => {
                        if (!onLocate(candidateId))
                          setUnreachable([...unreachable, row.id]);
                      }}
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
        )}
        {category.files && (
          <ul className={styles.attachedFiles}>
            {category.files.map((file, index) => (
              <li key={index}>
                <span className={styles.attachedFileName}>
                  <span aria-hidden="true">✓ </span>
                  {file.fileName}
                </span>
                <span className={styles.attachedFieldLabel}>
                  {file.fieldLabel}
                </span>
              </li>
            ))}
          </ul>
        )}
      </div>
    </li>
  );
}

export function CompletedReview(props: Props) {
  const categories = summarize(props);
  const signatures = Object.fromEntries(
    categories.map((category) => [category.label, category.signature]),
  );
  const snapshot = JSON.stringify(signatures);
  const [review, setReview] = useState<{
    snapshot: string;
    signatures: Record<string, string>;
    checked: string[];
  }>({ snapshot, signatures, checked: [] });
  const checked = review.checked.filter(
    (label) => signatures[label] === review.signatures[label],
  );
  // Reset changed/removed sections, including changes later reverted, without persisting private values.
  if (snapshot !== review.snapshot)
    setReview({ snapshot, signatures, checked });
  return (
    <section className={styles.completed} aria-label="입력 완료 내역">
      <div className={styles.completedIntro}>
        <span className={styles.visuallyHidden}>
          {checked.length === categories.length
            ? "입력한 내용을 모두 살펴봤어요"
            : "입력은 끝났고, 검토가 남았어요"}
        </span>
        <h4 className={styles.visuallyHidden}>
          제출 전, 입력한 내용을 살펴보세요
        </h4>
        <p className={styles.visuallyHidden}>
          구역을 눌러 지원서에서 내용을 살펴보세요. 확인했어요를 누르면 해당
          구역이 접혀요.
        </p>
        <div className={styles.reviewProgress}>
          <span role="status">
            {checked.length} / {categories.length}개 구역 확인
          </span>
          <span
            className={
              checked.length === categories.length
                ? undefined
                : styles.visuallyHidden
            }
          >
            {checked.length === categories.length
              ? "모두 살펴봤어요"
              : "직접 확인한 구역만 표시돼요"}
          </span>
        </div>
        <div className={styles.reviewTrack} aria-hidden="true">
          {categories.map((category) => (
            <span
              key={category.label}
              data-checked={checked.includes(category.label)}
            />
          ))}
        </div>
      </div>
      <ul className={styles.categories} aria-label="범주별 입력 결과">
        {categories.map((category) => {
          const confirmed = checked.includes(category.label);
          return (
            <CategorySummary
              key={category.label}
              category={category}
              confirmed={confirmed}
              onLocateSection={props.onLocateSection}
              onLocateAttachments={props.onLocateAttachments}
              onLocate={props.onLocate}
              onConfirm={() =>
                setReview({
                  snapshot,
                  signatures,
                  checked: confirmed
                    ? checked.filter((label) => label !== category.label)
                    : [...checked, category.label],
                })
              }
            />
          );
        })}
      </ul>
      <p className={styles.visuallyHidden}>
        이 표시는 이번 입력 내용의 검토용이에요. 저장과 제출은 지원서에서 직접
        진행해 주세요.
      </p>
    </section>
  );
}
