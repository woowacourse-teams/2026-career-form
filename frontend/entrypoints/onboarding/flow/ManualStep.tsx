import { useId, type ReactNode, type RefObject } from "react";
import { CatalogNameInput } from "../../../src/profile/components/CatalogNameInput";
import type { Profile } from "../../../src/profile/model";
import { SCHOOLS, schoolOf, type School, type SchoolKind } from "./school";
import { StepBar } from "./StepBar";
import styles from "./Flow.module.css";

const Field = ({ label, children }: { label: string; children: ReactNode }) => (
  <label className={styles.fld}>
    {label}
    {children}
  </label>
);

/** Step 2 without a resume: the five things most applications ask for. */
export function ManualStep({
  heading,
  profile,
  school,
  busy,
  updateSingle,
  onSchool,
  onBack,
  onSkip,
  onNext,
}: {
  heading: RefObject<HTMLHeadingElement | null>;
  profile: Profile;
  school: School;
  busy: boolean;
  updateSingle: (
    category: "personal" | "contact",
    field: string,
    value: string,
  ) => void;
  onSchool: (school: School) => void;
  onBack: () => void;
  onSkip: () => void;
  onNext: () => void;
}) {
  const formId = useId();
  const schoolId = useId();
  const { personal, contact } = profile;
  return (
    <>
      <div className={styles.body}>
        <h1 ref={heading} tabIndex={-1}>
          5칸만 채워 주세요
        </h1>
        <form
          id={formId}
          className={`${styles.card} ${styles.fields}`}
          noValidate
          onSubmit={(event) => {
            event.preventDefault();
            if (!busy) onNext();
          }}
        >
          <div className={styles.name}>
            <Field label="성">
              <input
                autoComplete="family-name"
                placeholder="홍"
                value={personal.koreanFamilyName ?? ""}
                onChange={(event) =>
                  updateSingle(
                    "personal",
                    "koreanFamilyName",
                    event.target.value,
                  )
                }
              />
            </Field>
            <Field label="이름">
              <input
                autoComplete="given-name"
                placeholder="길동"
                value={personal.koreanGivenName ?? ""}
                onChange={(event) =>
                  updateSingle(
                    "personal",
                    "koreanGivenName",
                    event.target.value,
                  )
                }
              />
            </Field>
          </div>
          <Field label="휴대전화">
            <input
              type="tel"
              autoComplete="tel-national"
              placeholder="01012345678"
              value={contact.phoneNumber ?? ""}
              onChange={(event) =>
                updateSingle(
                  "contact",
                  "phoneNumber",
                  event.target.value.replace(/\D/g, ""),
                )
              }
            />
          </Field>
          <Field label="이메일">
            <input
              type="email"
              autoComplete="email"
              placeholder="name@example.com"
              value={contact.email ?? ""}
              onChange={(event) =>
                updateSingle("contact", "email", event.target.value)
              }
            />
          </Field>
          <Field label="생년월일">
            <input
              type="date"
              autoComplete="bday"
              value={personal.birthDate ?? ""}
              onChange={(event) =>
                updateSingle("personal", "birthDate", event.target.value)
              }
            />
          </Field>
          <div
            className={`${styles.fld} ${styles.school}`}
            // Enter picks a search result here; it must not save the form.
            onKeyDown={(event) => {
              if (event.key === "Enter") event.preventDefault();
            }}
          >
            <label htmlFor={schoolId}>최종 학교</label>
            <div>
              <select
                aria-label="학교 구분"
                value={school.kind}
                onChange={(event) =>
                  onSchool(schoolOf(profile, event.target.value as SchoolKind))
                }
              >
                {SCHOOLS.toReversed().map(([kind, label]) => (
                  <option key={kind} value={kind}>
                    {label}
                  </option>
                ))}
              </select>
              <CatalogNameInput
                id={schoolId}
                label="최종 학교"
                kind={school.kind}
                value={school.name}
                identity={school.identity}
                onChange={(name, identity) =>
                  onSchool({ kind: school.kind, name, identity })
                }
              />
            </div>
          </div>
        </form>
        <p className={styles.note}>이 브라우저에만 저장</p>
      </div>
      <StepBar disabled={busy} onBack={onBack} onSkip={onSkip}>
        <button
          type="submit"
          form={formId}
          className={`${styles.btn} ${styles.pri}`}
          disabled={busy}
        >
          저장
        </button>
      </StepBar>
    </>
  );
}
