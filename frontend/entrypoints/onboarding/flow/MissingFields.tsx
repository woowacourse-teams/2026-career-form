import { useState } from "react";
import type { ImportSelection } from "../../../src/profile/page-import/merge";
import type { ReviewFooterState } from "../../../src/profile/resume-import/ResumeImport";
import styles from "./Flow.module.css";

// What nearly every application asks for and a resume often leaves out.
const FIELDS = [
  { category: "contact", id: "phoneNumber", label: "휴대전화", type: "tel" },
  { category: "contact", id: "email", label: "이메일", type: "email" },
  { category: "personal", id: "birthDate", label: "생년월일", type: "date" },
] as const;
const PLACEHOLDERS = {
  tel: "01012345678",
  email: "name@example.com",
  date: undefined,
};

export type Extra = NonNullable<ImportSelection["single"]>;

/** The basics found neither in the resume nor in the profile, typed in place. */
export function MissingFields({
  review,
  extra,
  onExtra,
}: {
  review: ReviewFooterState;
  extra: Extra;
  onExtra: (extra: Extra) => void;
}) {
  const [open, setOpen] = useState<readonly string[]>([]);
  const missing = FIELDS.filter(
    ({ category, id }) =>
      !review.profile[category][id] &&
      !review.rows.some(
        (row) => row.categoryId === category && row.fieldId === id,
      ),
  );
  if (!missing.length) return null;
  const change = (
    category: "contact" | "personal",
    id: string,
    text: string,
  ) => {
    const values = { ...extra[category], [id]: text };
    if (!text) delete values[id];
    const next = { ...extra, [category]: values };
    if (!Object.keys(values).length) delete next[category];
    onExtra(next);
  };
  return (
    <ul className={styles.missing} aria-label="이력서에 없는 정보">
      {missing.map(({ category, id, label, type }) => (
        <li key={id}>
          <b>{label}</b>
          {open.includes(id) ? (
            <input
              autoFocus
              type={type}
              aria-label={label}
              placeholder={PLACEHOLDERS[type]}
              disabled={review.saving}
              value={extra[category]?.[id] ?? ""}
              onChange={(event) =>
                change(
                  category,
                  id,
                  type === "tel"
                    ? event.target.value.replace(/\D/g, "")
                    : event.target.value.trim(),
                )
              }
            />
          ) : (
            <>
              <span>비어 있음</span>
              <button
                type="button"
                className={`${styles.btn} ${styles.tiny}`}
                aria-label={`${label} 입력`}
                onClick={() => setOpen([...open, id])}
              >
                입력
              </button>
            </>
          )}
        </li>
      ))}
    </ul>
  );
}
