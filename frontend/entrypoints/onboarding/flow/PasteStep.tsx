import { useId, type RefObject } from "react";
import { RESUME_MAX_CHARS } from "../../../src/profile/resume-import/resume-file";
import {
  EXTRACT_PHASES,
  EXTRACT_STILL,
  ExtractScene,
  ScenePlayer,
} from "./scenes";
import { StepBar } from "./StepBar";
import styles from "./Flow.module.css";

const EXAMPLE = `# 홍길동

## 학력
- 한빛대학교 컴퓨터공학과 졸업

하늘상사에서 백엔드 개발자로 일했고
정보처리기사를 땄습니다.`;

/** Step 2 without a file: any text about the reader, beside what happens to it. */
export function PasteStep({
  heading,
  text,
  busy,
  onText,
  onBack,
  onSkip,
  onNext,
}: {
  heading: RefObject<HTMLHeadingElement | null>;
  text: string;
  busy: boolean;
  onText: (text: string) => void;
  onBack: () => void;
  onSkip: () => void;
  onNext: () => void;
}) {
  const id = useId();
  const length = text.trim().length;
  const tooLong = length > RESUME_MAX_CHARS;
  return (
    <>
      <div className={`${styles.body} ${styles.wide}`}>
        <h1 ref={heading} tabIndex={-1}>
          글을 붙여넣어 주세요
        </h1>
        <div className={styles.pair}>
          <div className={styles.pane}>
            <label htmlFor={id}>마크다운도, 일반 글도 괜찮아요</label>
            <textarea
              id={id}
              value={text}
              placeholder={EXAMPLE}
              spellCheck={false}
              aria-invalid={tooLong}
              aria-describedby={`${id}-note`}
              onChange={(event) => onText(event.target.value)}
            />
            <p
              id={`${id}-note`}
              className={tooLong ? styles.error : styles.small}
              role={tooLong ? "alert" : undefined}
            >
              {tooLong
                ? `${RESUME_MAX_CHARS.toLocaleString("ko-KR")}자까지 넣을 수 있어요. 지금 ${length.toLocaleString("ko-KR")}자예요.`
                : "글자만 전송 · 서버 저장 안 함"}
            </p>
          </div>
          <div className={styles.pane}>
            <b>글에서 찾아 프로필에 넣어요</b>
            <ScenePlayer
              phases={EXTRACT_PHASES}
              still={EXTRACT_STILL}
              caption="예시 그림"
            >
              {(phase) => <ExtractScene phase={phase} />}
            </ScenePlayer>
          </div>
        </div>
      </div>
      <StepBar disabled={busy} onBack={onBack} onSkip={onSkip}>
        <button
          type="button"
          className={`${styles.btn} ${styles.pri}`}
          disabled={!length || tooLong || busy}
          onClick={onNext}
        >
          프로필 만들기
        </button>
      </StepBar>
    </>
  );
}
