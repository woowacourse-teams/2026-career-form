import type { RefObject } from "react";
import type { Profile } from "../../../src/profile/model";
import clipboardArt from "../../../site/landing/assets/C1.webp";
import pointerArt from "../../../site/landing/assets/C3.webp";
import { Coach } from "./Coach";
import {
  FORM_PHASES,
  FORM_STILL,
  FormScene,
  RESUME_PHASES,
  RESUME_STILL,
  ResumeScene,
  ScenePlayer,
} from "./scenes";
import { StepBar } from "./StepBar";
import styles from "./Flow.module.css";

type UpdateSingle = (
  category: "personal" | "contact",
  field: string,
  value: string,
) => void;

/** Steps 1 and 2: one question each, saved through the shared profile editor. */
export function BasicStep({
  step,
  profile,
  updateSingle,
  heading,
  busy,
  onBack,
  onNext,
  onImportResume,
}: {
  step: "name" | "email";
  profile: Profile;
  updateSingle: UpdateSingle;
  heading: RefObject<HTMLHeadingElement | null>;
  busy: boolean;
  onBack?: () => void;
  onNext: () => void;
  /** Name step only: opens the OS file dialog for a resume (#470). */
  onImportResume?: () => void;
}) {
  const family = profile.personal.koreanFamilyName ?? "";
  const given = profile.personal.koreanGivenName ?? "";
  const email = profile.contact.email ?? "";
  const filled =
    step === "name" ? Boolean(family.trim() || given.trim()) : !!email.trim();
  return (
    <div className={styles.stage}>
      <section className={styles.card}>
        <div className={styles.hg}>
          <p className={styles.eye}>
            {step === "name" ? "설치가 끝났어요" : "기본 정보"}
          </p>
          <h1 ref={heading} tabIndex={-1}>
            {step === "name" ? "이름부터 알려 주세요" : "이메일"}
          </h1>
          <p className={styles.lead}>
            {step === "name"
              ? "지원서의 이름 칸에 그대로 들어가요. 나중에 입력해도 돼요."
              : "지원서의 이메일 칸에 들어갈 주소예요."}
          </p>
        </div>
        <form
          className={styles.col}
          noValidate
          onSubmit={(event) => {
            event.preventDefault();
            if (!busy) onNext();
          }}
        >
          {step === "name" ? (
            <div className={styles.fields}>
              <label className={styles.fld}>
                성
                <input
                  autoComplete="family-name"
                  placeholder="예: 홍"
                  value={family}
                  onChange={(event) =>
                    updateSingle(
                      "personal",
                      "koreanFamilyName",
                      event.target.value,
                    )
                  }
                />
              </label>
              <label className={styles.fld}>
                이름
                <input
                  autoComplete="given-name"
                  placeholder="예: 길동"
                  value={given}
                  onChange={(event) =>
                    updateSingle(
                      "personal",
                      "koreanGivenName",
                      event.target.value,
                    )
                  }
                />
              </label>
            </div>
          ) : (
            <div className={styles.fields}>
              <label className={styles.fld}>
                이메일
                <input
                  type="email"
                  inputMode="email"
                  autoComplete="email"
                  placeholder="name@example.com"
                  value={email}
                  onChange={(event) =>
                    updateSingle("contact", "email", event.target.value)
                  }
                />
              </label>
            </div>
          )}
          {!filled && (
            <button
              type="button"
              className={styles.skip}
              disabled={busy}
              onClick={onNext}
            >
              나중에 입력할게요
            </button>
          )}
          {/* Inside the form, so Enter in a field still moves on. */}
          <StepBar>
            {onBack && (
              <button
                type="button"
                className={`${styles.btn} ${styles.ghost} ${styles.back}`}
                disabled={busy}
                onClick={onBack}
              >
                이전
              </button>
            )}
            <button
              type="submit"
              className={`${styles.btn} ${styles.pri}`}
              disabled={busy}
            >
              다음
            </button>
          </StepBar>
        </form>
      </section>
      {step === "email" ? (
        <Coach art={pointerArt} flip label="입력 안내">
          <b>지원서에서는 버튼 한 번으로 채워져요</b>
          <ScenePlayer
            phases={FORM_PHASES}
            still={FORM_STILL}
            caption="이해를 돕는 그림이에요."
          >
            {(phase) => (
              <FormScene
                phase={phase}
                name={`${family}${given}`}
                email={email}
              />
            )}
          </ScenePlayer>
          <p className={styles.sm}>
            지원서 옆에 뜨는 Career Form 창에서 ‘자동 기입’을 누르면 여기서 적은
            값이 지원서 칸에 들어가요.
          </p>
        </Coach>
      ) : (
        onImportResume && (
          <Coach art={clipboardArt} label="이력서로 채우기">
            <b>이력서 파일이 있으면 한 번에 채워져요</b>
            <ScenePlayer
              phases={RESUME_PHASES}
              still={RESUME_STILL}
              caption="이해를 돕는 그림이에요."
            >
              {(phase) => <ResumeScene phase={phase} />}
            </ScenePlayer>
            <p className={styles.sm}>
              PDF, Markdown, TXT 파일을 고르면 이름, 학력, 경력을 읽어 프로필을
              채워요. 글자를 읽을 수 없는 스캔한 PDF는 가져올 수 없어요.
              저장하기 전에 내용을 확인할 수 있어요.
            </p>
            <button
              type="button"
              className={`${styles.btn} ${styles.soft} ${styles.small}`}
              disabled={busy}
              onClick={onImportResume}
            >
              이력서 파일로 가져오기
            </button>
          </Coach>
        )
      )}
    </div>
  );
}
