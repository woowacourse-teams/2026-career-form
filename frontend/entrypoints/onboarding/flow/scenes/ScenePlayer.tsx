import { useState, type ReactNode } from "react";
import { usePrefersReducedMotion } from "../../../../site/landing/scroll";
import { PauseButton } from "./PauseButton";
import { useLoopTimeline } from "./timeline";
import styles from "./Scene.module.css";

/**
 * Loops a small scene with a caption and a pause control. With reduced motion
 * it shows the `still` phase only and offers no control.
 */
export function ScenePlayer({
  phases,
  still,
  caption,
  children,
}: {
  /** A module-level array, so its identity stays stable across renders. */
  phases: readonly number[];
  still: number;
  caption: string;
  children: (phase: number) => ReactNode;
}) {
  const reduced = usePrefersReducedMotion();
  const [paused, setPaused] = useState(false);
  const phase = useLoopTimeline(phases, {
    paused,
    still: reduced ? still : undefined,
  });
  return (
    <div className={styles.player}>
      {children(phase)}
      <div className={styles.sceneFoot}>
        <p className={styles.caption}>{caption}</p>
        {!reduced && (
          <PauseButton
            paused={paused}
            onToggle={() => setPaused((value) => !value)}
          />
        )}
      </div>
    </div>
  );
}
