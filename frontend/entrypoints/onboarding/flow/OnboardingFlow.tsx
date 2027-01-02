import { useEffect, useRef, useState } from "react";
import type { TrackEvent } from "../../../src/analytics/events";
import { useProfileSaveTracking } from "../../../src/analytics/use-profile-save-tracking";
import type { PushClient } from "../../../src/job-postings/push-client";
import { useProfileEditor } from "../../../src/profile/hooks/use-profile-editor";
import {
  RESUME_FILE_ACCEPT,
  resumeFileType,
  type ResumeText,
} from "../../../src/profile/resume-import/resume-file";
import type { ResumeDraftResult } from "../../../src/profile/resume-import/resume-import-client";
import {
  countCompletedCategories,
  type ProfileRepository,
} from "../../../src/profile/profile-repository";
import logo from "../../../site/landing/assets/logo.webp";
import { FinalStep } from "./FinalStep";
import { IntroStep } from "./IntroStep";
import { ManualStep } from "./ManualStep";
import { PasteStep } from "./PasteStep";
import { ProgressRail } from "./ProgressRail";
import { ResumeStep } from "./ResumeStep";
import { ReviewStep } from "./ReviewStep";
import { lastSchool, withSchool, type School } from "./school";
import {
  isFinished,
  type OnboardingPath,
  type OnboardingStep,
  type StepStore,
} from "./steps";
import { UnreadableStep, type Rejection } from "./UnreadableStep";
import styles from "./Flow.module.css";

const surface = "extension_onboarding";

export interface OnboardingFlowProps {
  repository: ProfileRepository;
  pushClient: PushClient;
  track: TrackEvent;
  stepStore: StepStore;
  onOpenProfile(): void;
  onOpenTrial(): void;
  onOpenPostings(): void;
  onOpenAlerts(): void;
  /** Resume import seams for tests; production uses the bundled reader and API relay. */
  readResumeText?: (file: File) => Promise<ResumeText>;
  requestResumeDraft?: (text: string) => Promise<ResumeDraftResult>;
}

/**
 * The first-install flow: a resume (file or pasted text) or five typed basics,
 * then where to use them. It resumes from the stored step.
 */
export function OnboardingFlow({
  repository,
  pushClient,
  track: injectedTrack,
  stepStore,
  onOpenProfile,
  onOpenTrial,
  onOpenPostings,
  onOpenAlerts,
  readResumeText,
  requestResumeDraft,
}: OnboardingFlowProps) {
  const { repository: trackedRepository, track } = useProfileSaveTracking(
    repository,
    injectedTrack,
    surface,
  );
  const editor = useProfileEditor(trackedRepository);
  const [step, setStep] = useState<OnboardingStep>();
  const [path, setPath] = useState<OnboardingPath>("resume");
  const [pending, setPending] = useState(false);
  const heading = useRef<HTMLHeadingElement>(null);
  const content = useRef<HTMLElement>(null);
  const moved = useRef(false);
  const viewed = useRef<OnboardingStep | undefined>(undefined);
  const transition = useRef(false);
  const fileInput = useRef<HTMLInputElement>(null);
  // The chosen resume stays in this tab's memory only.
  const [file, setFile] = useState<File>();
  const [text, setText] = useState("");
  const [pasted, setPasted] = useState<File>();
  const [rejection, setRejection] = useState<Rejection>();
  // Typed apart from the editor, which cannot create a school with its name.
  const [school, setSchool] = useState<School>();

  useEffect(() => {
    let active = true;
    void stepStore.read().then((stored) => {
      if (!active) return;
      if (stored === "manual") setPath("manual");
      setStep(stored ?? "intro");
    });
    return () => {
      active = false;
    };
  }, [stepStore]);
  useEffect(() => {
    if (!step || viewed.current === step) return;
    viewed.current = step;
    track("onboarding_step_viewed", { surface, step });
  }, [step, track]);
  const ready = editor.loadStatus === "ready" && step !== undefined;
  useEffect(() => {
    if (!ready || !moved.current) return;
    (
      content.current?.querySelector<HTMLElement>("input, textarea") ??
      heading.current
    )?.focus();
  }, [step, ready]);

  function go(next: OnboardingStep) {
    moved.current = true;
    if (!isFinished(next)) setPath(next === "manual" ? "manual" : "resume");
    if (next === "done") track("onboarding_completed", { surface });
    setStep(next);
    void stepStore.write(next);
    window.scrollTo?.({ top: 0, behavior: "instant" });
  }
  const edited = school ? withSchool(editor.profile, school) : editor.profile;
  // A pending edit is saved before leaving the step or the page.
  async function leave(action: () => void) {
    if (transition.current || editor.isReloading) return;
    transition.current = true;
    setPending(true);
    try {
      if (
        (edited !== editor.profile ||
          (editor.saveStatus !== "idle" && editor.saveStatus !== "saved")) &&
        !(await editor.replaceProfile(edited))
      )
        return;
      setSchool(undefined);
      action();
    } finally {
      transition.current = false;
      setPending(false);
    }
  }
  const move = (next: OnboardingStep) => void leave(() => go(next));

  if (!ready)
    return (
      <main className={styles.flow}>
        <p
          className={styles.message}
          role={editor.loadStatus === "error" ? "alert" : "status"}
        >
          {editor.loadStatus === "error"
            ? "프로필을 불러오지 못했어요. 페이지를 새로 열어 다시 시도해 주세요."
            : "프로필을 불러오는 중이에요."}
        </p>
      </main>
    );
  const busy = pending || editor.isReloading;
  const empty = countCompletedCategories(edited) === 0;
  const resume = pasted ?? file;
  const pickFile = () => fileInput.current?.click();
  function choose(next: File) {
    setFile(next);
    setPasted(undefined);
    // A type that can never be read is answered at once by the same import.
    go(resumeFileType(next) ? "resume" : "review");
  }
  const skip = () => move("skipped");
  const common = { heading, busy, onSkip: skip };
  return (
    <div className={styles.flow}>
      <input
        ref={fileInput}
        type="file"
        accept={RESUME_FILE_ACCEPT}
        hidden
        tabIndex={-1}
        aria-label="이력서 파일 선택"
        onChange={(event) => {
          const input = event.currentTarget;
          const next = input.files?.[0];
          input.value = "";
          if (next) choose(next);
        }}
      />
      <header className={styles.hd}>
        <span className={styles.logo}>
          <img src={logo} alt="" />
          Career Form
        </span>
        <ProgressRail step={step} path={path} />
      </header>
      <main
        id="main"
        ref={content}
        className={styles.wrap}
        data-bar={step !== "intro" && !isFinished(step)}
      >
        {step === "intro" ? (
          <IntroStep
            heading={heading}
            onResume={() => move("resume")}
            onManual={() => move("manual")}
          />
        ) : step === "paste" ? (
          <PasteStep
            {...common}
            text={text}
            onText={setText}
            onBack={() => move("resume")}
            onNext={() => {
              setPasted(new File([text], "붙여넣은 글.txt"));
              move("review");
            }}
          />
        ) : step === "unreadable" && rejection ? (
          <UnreadableStep
            {...common}
            rejection={rejection}
            onPickFile={pickFile}
            onPaste={() => move("paste")}
            onBack={() => move("resume")}
          />
        ) : step === "review" && resume ? (
          <ReviewStep
            key={`${resume.name}:${resume.lastModified}`}
            heading={heading}
            file={resume}
            repository={repository}
            track={track}
            readText={readResumeText}
            requestDraft={requestResumeDraft}
            onPickFile={pickFile}
            onRejected={(reason, fileType) => {
              setRejection({ name: resume.name, reason, fileType });
              setFile(undefined);
              setPasted(undefined);
              go("unreadable");
            }}
            onBack={() => go(pasted ? "paste" : "resume")}
            onSaved={() => {
              void editor.reloadLatest().then(() => {
                setFile(undefined);
                setPasted(undefined);
                setText("");
                go("done");
              });
            }}
          />
        ) : step === "manual" ? (
          <ManualStep
            {...common}
            profile={editor.profile}
            school={school ?? lastSchool(editor.profile)}
            updateSingle={editor.updateSingle}
            onSchool={setSchool}
            onBack={() => move("intro")}
            onNext={() => move(empty ? "skipped" : "done")}
          />
        ) : isFinished(step) ? (
          <FinalStep
            heading={heading}
            empty={empty || step === "skipped"}
            pushClient={pushClient}
            onManual={() => move("manual")}
            onOpenProfile={onOpenProfile}
            onOpenTrial={onOpenTrial}
            onOpenPostings={onOpenPostings}
            onOpenAlerts={onOpenAlerts}
          />
        ) : (
          <ResumeStep
            {...common}
            file={file}
            onFile={choose}
            onPickFile={pickFile}
            onPaste={() => move("paste")}
            onBack={() => move("intro")}
            onNext={() => {
              setPasted(undefined);
              move("review");
            }}
          />
        )}
        {editor.saveStatus === "error" && (
          <p role="alert" className={styles.error}>
            저장하지 못했어요. 입력한 내용은 유지되니 다시 시도해 주세요.
          </p>
        )}
        {editor.saveStatus === "conflict" && (
          <div role="alert" className={styles.error}>
            <p>
              다른 화면에서 프로필이 변경되었습니다. 최신 프로필을 다시 불러온
              뒤 편집해 주세요.
            </p>
            <button
              type="button"
              className={styles.btn}
              disabled={busy}
              onClick={() => void editor.reloadLatest()}
            >
              최신 프로필 다시 불러오기
            </button>
          </div>
        )}
      </main>
    </div>
  );
}
