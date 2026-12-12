import { useEffect, useState, type RefObject } from "react";
import { usePrefersReducedMotion } from "../../../site/landing/scroll";
import type { TrackEvent } from "../../../src/analytics/events";
import type { PushClient } from "../../../src/job-postings/push-client";
import logo from "../../../site/landing/assets/logo.webp";
import { AlertTest } from "./AlertTest";
import { StepBar } from "./StepBar";
import styles from "./Flow.module.css";

const guides = [
  {
    label: "새 공고 알림",
    title: "새 공고가 뜨면 알려드려요",
    body: "알림을 누르면 공고가 브라우저의 새 탭에서 열려요. 놓친 공고는 확장 아이콘의 숫자와 관리 페이지 ‘지원 공고’의 새 공고 목록에서 볼 수 있어요.",
  },
  {
    label: "마감 알림",
    title: "마감 전에 다시 알려드려요",
    body: "새 공고 목록의 ‘저장’이나 알림의 ‘마감 알림 저장’을 눌러 둔 공고는 마감 24시간 전과 2시간 전에 다시 알려드려요.",
  },
  {
    label: "지원 완료",
    title: "지원을 마치면 알림이 멈춰요",
    body: "지원한 공고에서 ‘지원 완료’를 누르면 남은 알림이 취소되고 지원 완료 탭으로 옮겨져요.",
  },
] as const;

/** How long one guide stays before the next takes its place. */
export const GUIDE_INTERVAL_MS = 4000;

// Illustrations only: the company and posting are made up.
function Figure({ index }: { index: number }) {
  if (index === 0)
    return (
      <div className={styles.toast}>
        <img src={logo} alt="" />
        <div>
          <small>Career Form · 지금</small>
          <b>하늘상사 · 백엔드 개발자</b>
          <span>접수 11/13 10:00 ~ 11/20 18:00 (한국 시간)</span>
        </div>
      </div>
    );
  const done = index === 2;
  return (
    <div className={styles.post}>
      <div>
        <b>하늘상사</b>
        <span>
          {done
            ? "백엔드 개발자 · 지원을 마쳤어요"
            : "백엔드 개발자 · 11/20 18:00 마감"}
        </span>
      </div>
      <span className={done ? `${styles.mark} ${styles.ok}` : styles.mark}>
        {done ? "지원 완료" : "✓ 저장됨"}
      </span>
      <div className={styles.tags}>
        {["24시간 전 알림", "2시간 전 알림"].map((tag) => (
          <span
            key={tag}
            className={done ? `${styles.tg} ${styles.off}` : styles.tg}
          >
            {tag}
          </span>
        ))}
      </div>
    </div>
  );
}

/** Step 5: how alerts are used. Three guides turn by themselves and the side
 *  list jumps between them; 이전 and 다음 leave the step. */
export function AlertsGuideStep({
  client,
  track,
  heading,
  onBack,
  onNext,
}: {
  client: PushClient;
  track: TrackEvent;
  heading: RefObject<HTMLHeadingElement | null>;
  onBack: () => void;
  onNext: () => void;
}) {
  const [index, setIndex] = useState(0);
  // The guides turn by themselves until the reader picks one or moves the
  // keyboard into the step; they wait while the pointer rests on them.
  const [auto, setAuto] = useState(true);
  const [held, setHeld] = useState(false);
  const reduced = usePrefersReducedMotion();
  useEffect(() => {
    if (!auto || held || reduced) return;
    const timer = setTimeout(
      () => setIndex((current) => (current + 1) % guides.length),
      GUIDE_INTERVAL_MS,
    );
    return () => clearTimeout(timer);
  }, [auto, held, reduced, index]);
  const guide = guides[index];
  return (
    <div
      className={`${styles.stage} ${styles.one}`}
      // The heading is focused by the flow on arrival, not by the reader.
      onFocus={(event) => {
        if (event.target !== heading.current) setAuto(false);
      }}
    >
      <section className={styles.card}>
        <div className={styles.hg}>
          <p className={styles.eye}>
            알림 안내 {index + 1} / {guides.length}
          </p>
          <h1 ref={heading} tabIndex={-1}>
            {guide.title}
          </h1>
          <p className={styles.lead}>{guide.body}</p>
        </div>
        <div
          className={styles.tut}
          onMouseEnter={() => setHeld(true)}
          onMouseLeave={() => setHeld(false)}
        >
          <ol className={styles.nav} aria-label="알림 안내 단계">
            {guides.map((item, i) => (
              <li key={item.label}>
                <button
                  type="button"
                  className={
                    i === index ? `${styles.navb} ${styles.on}` : styles.navb
                  }
                  aria-current={i === index ? "step" : undefined}
                  onClick={() => {
                    setAuto(false);
                    setIndex(i);
                  }}
                >
                  <span>0{i + 1}</span>
                  {item.label}
                </button>
              </li>
            ))}
          </ol>
          <div className={styles.col}>
            <figure className={styles.fig} aria-hidden="true">
              <Figure index={index} />
            </figure>
            <p className={styles.sm}>
              예시 화면이에요. 번호나 글을 누르면 그 안내에 머물러요.
            </p>
          </div>
        </div>
        <AlertTest client={client} track={track} />
      </section>
      <StepBar>
        <button
          type="button"
          className={`${styles.btn} ${styles.ghost} ${styles.back}`}
          onClick={onBack}
        >
          이전
        </button>
        <button
          type="button"
          className={`${styles.btn} ${styles.pri}`}
          onClick={onNext}
        >
          다음
        </button>
      </StepBar>
    </div>
  );
}
