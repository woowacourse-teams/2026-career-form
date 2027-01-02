import type { RefObject } from "react";
import pointerArt from "../../../site/landing/assets/C3.webp";
import type { PushClient } from "../../../src/job-postings/push-client";
import { usePushState } from "../../../src/job-postings/use-push-state";
import { APPLY_PHASES, APPLY_STILL, ApplyScene, ScenePlayer } from "./scenes";
import styles from "./Flow.module.css";

/** The last step: where to go with the saved profile, or without one. */
export function FinalStep({
  heading,
  empty,
  pushClient,
  onManual,
  onOpenProfile,
  onOpenTrial,
  onOpenPostings,
  onOpenAlerts,
}: {
  heading: RefObject<HTMLHeadingElement | null>;
  /** Nothing was saved, so the screen must not say the profile is ready. */
  empty: boolean;
  pushClient: PushClient;
  onManual: () => void;
  onOpenProfile: () => void;
  onOpenTrial: () => void;
  onOpenPostings: () => void;
  onOpenAlerts: () => void;
}) {
  const { state } = usePushState(pushClient);
  return (
    <div className={`${styles.body} ${styles.wide}`}>
      <h1 ref={heading} tabIndex={-1}>
        {empty ? "나중에 채워도 돼요" : "프로필이 준비됐어요"}
      </h1>
      <div className={styles.ways}>
        <section className={styles.card}>
          <h2>
            {empty ? "프로필을 채우면 이렇게 돼요" : "쓰던 지원서가 있어요"}
          </h2>
          <ScenePlayer
            phases={APPLY_PHASES}
            still={APPLY_STILL}
            caption="예시 그림"
          >
            {(phase) => <ApplyScene phase={phase} />}
          </ScenePlayer>
          {empty ? (
            <button
              type="button"
              className={`${styles.btn} ${styles.outline}`}
              onClick={onManual}
            >
              5칸만 입력하기
            </button>
          ) : (
            <p className={styles.tip}>지원서 탭에서 이 아이콘을 누르세요</p>
          )}
        </section>
        <section className={styles.card}>
          <h2>{empty ? "먼저 둘러보기" : "아직 없어요"}</h2>
          <img className={styles.point} src={pointerArt} alt="" />
          <button
            type="button"
            className={`${styles.btn} ${styles.pri}`}
            onClick={onOpenTrial}
          >
            예시 지원서로 체험하기
          </button>
          <button type="button" className={styles.btn} onClick={onOpenPostings}>
            채용 중인 회사 보기
          </button>
          {state?.enabled && (
            <p className={styles.note}>
              새 공고 알림이 켜져 있어요{" "}
              <button
                type="button"
                className={`${styles.btn} ${styles.link}`}
                onClick={onOpenAlerts}
              >
                직무 고르기
              </button>
            </p>
          )}
        </section>
      </div>
      {!empty && (
        <button
          type="button"
          className={`${styles.btn} ${styles.link}`}
          onClick={onOpenProfile}
        >
          프로필 더 채우기
        </button>
      )}
    </div>
  );
}
