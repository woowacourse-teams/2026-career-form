import { useState } from "react";
import type { TrackEvent } from "../../../src/analytics/events";
import type { VisibilityAnswer } from "../../../src/job-postings/notification-check";
import type { PushClient } from "../../../src/job-postings/push-client";
import { usePushState } from "../../../src/job-postings/use-push-state";
import { osGuidance } from "../../../src/job-postings/VisibilityCheck";
import styles from "./Flow.module.css";

const surface = "extension_onboarding";

/** Sends a test alert from the alerts guide and records whether it showed. */
export function AlertTest({
  client,
  track,
}: {
  client: PushClient;
  track: TrackEvent;
}) {
  const push = usePushState(client);
  const [asking, setAsking] = useState(false);
  const [answeredHere, setAnsweredHere] = useState(false);
  const { state, busy } = push;
  const off = state !== undefined && !state.enabled;
  const visibility = state?.visibility ?? { result: "unknown" as const };
  const needsGuidance =
    !asking &&
    (visibility.result === "not_seen" || state?.permission === "denied");
  const test = async () => {
    track("notification_test_sent", { surface });
    setAsking(true);
    await push.test();
  };
  const answer = async (value: VisibilityAnswer) => {
    track("notification_visibility_answered", { surface, answer: value });
    setAsking(false);
    setAnsweredHere(true);
    await push.record(value, "test");
  };
  return (
    <section className={styles.try} aria-label="테스트 알림">
      <div className={styles.foot}>
        <div>
          <h2>직접 받아 보기</h2>
          <p className={styles.sm}>
            {off
              ? "알림이 꺼져 있어요. 직무 선택 단계에서 다시 켤 수 있어요."
              : "테스트 알림은 이 컴퓨터 화면 구석에 Chrome 알림으로 떠요."}
          </p>
        </div>
        {!off && !asking && (
          <button
            type="button"
            className={`${styles.btn} ${styles.soft} ${styles.small}`}
            disabled={busy || !state}
            onClick={() => void test()}
          >
            {needsGuidance ? "다시 테스트" : "테스트 알림 보내기"}
          </button>
        )}
      </div>
      {!off && asking && (
        <div className={styles.ask} role="group" aria-label="알림 표시 확인">
          <span>방금 화면 구석에 알림이 보였나요?</span>
          <div className={styles.acts}>
            <button
              type="button"
              className={`${styles.btn} ${styles.soft} ${styles.small}`}
              disabled={busy}
              onClick={() => void answer("seen")}
            >
              보였어요
            </button>
            <button
              type="button"
              className={`${styles.btn} ${styles.soft} ${styles.small}`}
              disabled={busy}
              onClick={() => void answer("not_seen")}
            >
              안 보였어요
            </button>
          </div>
        </div>
      )}
      {!off && needsGuidance && (
        <div className={styles.col}>
          <h2>알림이 보이지 않을 때</h2>
          {state?.permission === "denied" && (
            <p className={styles.sm}>Chrome의 알림 권한이 차단되어 있어요.</p>
          )}
          <ul className={styles.dots}>
            {osGuidance(navigator.userAgent).map((line) => (
              <li key={line}>{line}</li>
            ))}
          </ul>
        </div>
      )}
      {answeredHere && visibility.result === "seen" && (
        <p className={styles.saved} role="status">
          알림 표시가 확인됐어요.
        </p>
      )}
    </section>
  );
}
