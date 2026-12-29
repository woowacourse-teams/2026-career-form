import { formatResultTime } from "../../src/extension/result-time";
import {
  useEffect,
  useMemo,
  useRef,
  useState,
  type KeyboardEvent,
  type ReactNode,
} from "react";

import {
  openAutofillOverlay,
  openOptionsPage,
  openPostingsPage,
} from "../../src/extension/navigation";
import type { TrackEvent } from "../../src/analytics/events";
import { trackExtensionEvent } from "../../src/analytics/extension-tracker";
import type { Profile, ProfileCategoryId } from "../../src/profile/model";
import type { ProfileRepository } from "../../src/profile/profile-repository";
import {
  buildSearchItems,
  searchProfileItems,
  type ProfileSearchItem,
} from "../../src/profile/profile-search";
import { ChromeProfileStorage } from "../../src/storage/chrome-profile-storage";
import {
  PanelHeadingProvider,
  type PanelHeading,
} from "../../src/autofill/workflow/panel-heading";
import {
  savedPostingsReader,
  type SavedPostingsReader,
} from "../../src/job-postings/saved-postings";
import {
  pushClient as defaultPushClient,
  type PushClient,
} from "../../src/job-postings/push-client";
import {
  unreadPostingsReader,
  type UnreadReader,
} from "../../src/job-postings/unread-postings";
import { usePushState } from "../../src/job-postings/use-push-state";
import styles from "./App.module.css";
import panelCss from "./App.module.css?inline";
import { DeadlinePostingList, useDeadlinePostings } from "./DeadlinePostings";
import { ProfileManagementButton } from "./ProfileManagementButton";
import { closeLabel, usePanelShortcut } from "./panel-shortcut-hint";
import {
  guidanceFor,
  PostingsEmptyGuidance,
  PostingsNotice,
} from "./PostingsGuidance";
import { ProfileValueList } from "./ProfileValueList";

/** A finished run on the panel's first screen. */
export interface KeptResultCard {
  run: number;
  /** When the run finished, in epoch milliseconds. */
  at: number;
  completed: number;
  pending: number;
  /** Its result screen is still mounted, so it opens as it was left. */
  live: boolean;
}

interface AppProps {
  track?: TrackEvent;
  repository?: ProfileRepository;
  copyText?: (value: string) => Promise<void>;
  closePanel?: () => void;
  openOptions?: () => Promise<void> | void;
  openPostings?: (create: boolean) => Promise<void>;
  /** Opens posting management with the 알림 설정 dialog showing. */
  openPostingSettings?: () => Promise<void>;
  openAutofill?: () => Promise<void>;
  inPage?: boolean;
  logoUrl?: string;
  /** The sparkle on the 자동 기입 button; surfaces without the file omit it. */
  sparkleUrl?: string;
  autofillView?: ReactNode;
  /** The view stays mounted but out of sight, keeping a finished result. */
  autofillHidden?: boolean;
  /** Finished runs kept in memory, newest first: one card each. */
  keptResults?: readonly KeptResultCard[];
  /** Shows a kept run again without a new run. */
  openResult?: (run: number) => void;
  /** Names the view when what it shows publishes no heading of its own. */
  autofillTitle?: string;
  returnToProfile?: () => void;
  showPostings?: boolean;
  unreadPostings?: UnreadReader;
  savedPostings?: SavedPostingsReader;
  /** New posting alert state; the 마감 공고 tab explains why it may be empty. */
  pushClient?: PushClient;
  now?: () => number;
  /** The in-page panel shrinks to its tabs' content; other surfaces keep their height. */
  fitContent?: boolean;
  /** Only the in-page panel, which the shortcut opens, passes this. */
  readPanelShortcut?: () => Promise<string | undefined>;
}

type LoadStatus = "loading" | "ready" | "error";
type PanelTabId = "autofill" | "postings" | "profile";
type PanelGroupId =
  | "personal"
  | "contact"
  | "education"
  | "experience"
  | "credentials"
  | "additional";

interface PanelGroup {
  id: PanelGroupId;
  label: string;
  categoryIds: readonly ProfileCategoryId[];
  defaultOpen?: boolean;
  showRecordCount?: boolean;
  description?: string;
}

const PANEL_GROUPS: readonly PanelGroup[] = [
  {
    id: "personal",
    label: "기본 인적사항",
    categoryIds: ["personal"],
    defaultOpen: true,
  },
  {
    id: "contact",
    label: "연락처와 주소",
    categoryIds: ["contact"],
    defaultOpen: true,
  },
  {
    id: "education",
    label: "학력",
    categoryIds: ["education"],
    showRecordCount: true,
  },
  {
    id: "experience",
    label: "직장경력, 논문·특허, 처우",
    categoryIds: ["careers", "publications", "compensation"],
  },
  {
    id: "credentials",
    label: "어학, 자격증, 프로젝트",
    categoryIds: ["languages", "certifications", "projects"],
    showRecordCount: true,
  },
  {
    id: "additional",
    label: "병역, 보훈, 장애와 건강",
    categoryIds: ["military", "veteran", "disability", "health"],
  },
];

const DEFAULT_OPEN_GROUPS = new Set(
  PANEL_GROUPS.filter((group) => group.defaultOpen).map((group) => group.id),
);

function countGroupRecords(profile: Profile, group: PanelGroup) {
  return group.categoryIds.reduce((count, categoryId) => {
    const value = profile[categoryId];
    return count + (Array.isArray(value) ? value.length : 0);
  }, 0);
}

function itemsForGroup(items: readonly ProfileSearchItem[], group: PanelGroup) {
  return items.filter((item) => group.categoryIds.includes(item.categoryId));
}

export function App({
  track = trackExtensionEvent,
  repository: injectedRepository,
  copyText = (value) => navigator.clipboard.writeText(value),
  closePanel = () => window.close(),
  openOptions = openOptionsPage,
  openPostings = () => openPostingsPage(),
  openPostingSettings = () => openPostingsPage({ settings: true }),
  openAutofill = openAutofillOverlay,
  inPage = false,
  logoUrl = "/side-panel-launcher-logo.png",
  sparkleUrl,
  autofillView,
  autofillHidden = false,
  keptResults = [],
  openResult,
  autofillTitle,
  returnToProfile,
  showPostings = true,
  unreadPostings = unreadPostingsReader,
  savedPostings = savedPostingsReader,
  pushClient = defaultPushClient,
  now = Date.now,
  fitContent = false,
  readPanelShortcut,
}: AppProps) {
  const repository = useMemo(
    () => injectedRepository ?? new ChromeProfileStorage(),
    [injectedRepository],
  );
  const [profile, setProfile] = useState<Profile>();
  const [selectedTab, setSelectedTab] = useState<PanelTabId>("autofill");
  const tabButtons = useRef(new Map<PanelTabId, HTMLButtonElement>());
  const deadlinePostings = useDeadlinePostings(savedPostings, now);
  const push = usePushState(pushClient);
  const profileLoadGeneration = useRef(0);
  const shortcut = usePanelShortcut(readPanelShortcut);
  const [heading, setHeading] = useState<PanelHeading>({});
  const [loadStatus, setLoadStatus] = useState<LoadStatus>("loading");
  const [query, setQuery] = useState("");
  const [revealed, setRevealed] = useState<Set<string>>(() => new Set());
  const [copiedId, setCopiedId] = useState<string>();
  const [copyFailed, setCopyFailed] = useState(false);
  const [copyCount, setCopyCount] = useState(0);
  const [navigationFailed, setNavigationFailed] = useState(false);
  const [postingsFailed, setPostingsFailed] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);
  useEffect(() => {
    let active = true;
    void unreadPostings.count().then((count) => {
      if (active) setUnreadCount(count);
    });
    const unsubscribe = unreadPostings.subscribe((count) => {
      if (active) setUnreadCount(count);
    });
    return () => {
      active = false;
      unsubscribe();
    };
  }, [unreadPostings]);
  const [autofillFailed, setAutofillFailed] = useState(false);
  const [autofillPending, setAutofillPending] = useState(false);
  const startPending = useRef(false);
  const startButton = useRef<HTMLButtonElement>(null);
  const resumeButton = useRef<HTMLButtonElement>(null);
  // Leaving a kept result returns focus to the card it was opened from.
  const [lastOpened, setLastOpened] = useState<number>();
  const focusRun = keptResults.some(({ run }) => run === lastOpened)
    ? lastOpened
    : keptResults[0]?.run;
  const autofillActive = Boolean(autofillView) && !autofillHidden;
  const previouslyActive = useRef(autofillActive);

  useEffect(() => {
    if (!autofillActive) return;
    // Leaving the workflow returns focus to the start button on this tab.
    setSelectedTab("autofill");
  }, [autofillActive]);

  useEffect(() => {
    if (previouslyActive.current && !autofillActive)
      (resumeButton.current ?? startButton.current)?.focus();
    previouslyActive.current = autofillActive;
  }, [autofillActive]);
  const [openGroups, setOpenGroups] = useState<Set<PanelGroupId>>(
    () => new Set(DEFAULT_OPEN_GROUPS),
  );

  useEffect(() => {
    const generation = ++profileLoadGeneration.current;
    repository
      .load()
      .then((loadedProfile) => {
        if (generation !== profileLoadGeneration.current) return;
        setProfile(loadedProfile);
        setLoadStatus("ready");
      })
      .catch(() => {
        if (generation === profileLoadGeneration.current)
          setLoadStatus("error");
      });
    return () => {
      ++profileLoadGeneration.current;
    };
  }, [repository]);

  const items = profile ? buildSearchItems(profile) : [];
  const results = searchProfileItems(items, query);
  const hasQuery = Boolean(query.trim());
  const visibleGroups = PANEL_GROUPS.filter(
    (group) => !hasQuery || itemsForGroup(results, group).length > 0,
  );

  const analyticsProperties = inPage
    ? { surface: "in_page_panel" as const, page_host: window.location.hostname }
    : { surface: "side_panel" as const };

  const copy = async (id: string, value: string) => {
    track("profile_copy_clicked", analyticsProperties);
    try {
      setCopyFailed(false);
      await copyText(value);
      setCopiedId(id);
      setCopyCount((count) => count + 1);
    } catch {
      setCopyCount(0);
      setCopyFailed(true);
    }
  };

  const toggleGroup = (groupId: PanelGroupId) => {
    setOpenGroups((current) => {
      const next = new Set(current);
      if (next.has(groupId)) next.delete(groupId);
      else next.add(groupId);
      return next;
    });
  };

  const openProfileManagement = async () => {
    track("profile_management_clicked", analyticsProperties);
    try {
      setNavigationFailed(false);
      await openOptions();
    } catch {
      setNavigationFailed(true);
    }
  };

  const startAutofill = async () => {
    if (startPending.current) return;
    track("autofill_start_clicked", analyticsProperties);
    startPending.current = true;
    setAutofillPending(true);
    try {
      setAutofillFailed(false);
      await openAutofill();
      track("autofill_open_succeeded", analyticsProperties);
    } catch {
      track("autofill_open_failed", analyticsProperties);
      setAutofillFailed(true);
    } finally {
      startPending.current = false;
      setAutofillPending(false);
    }
  };

  const homeView = !autofillActive;
  const tabs: readonly { id: PanelTabId; label: string }[] = [
    { id: "autofill", label: "자동 기입" },
    ...(showPostings ? [{ id: "postings" as const, label: "마감 공고" }] : []),
    { id: "profile", label: "내 정보" },
  ];
  const activeTab =
    selectedTab === "postings" && !showPostings ? "autofill" : selectedTab;

  const guidance = push.failed ? undefined : guidanceFor(push.state);
  const enableAlerts = async () => {
    await push.setEnabled(true);
    track("push_subscription_enabled", analyticsProperties);
  };
  const openManagement = (settings: boolean) => {
    setPostingsFailed(false);
    void (settings ? openPostingSettings() : openPostings(false)).catch(() =>
      setPostingsFailed(true),
    );
  };

  const moveTab = (event: KeyboardEvent, from: PanelTabId) => {
    if (event.key !== "ArrowRight" && event.key !== "ArrowLeft") return;
    event.preventDefault();
    const step = event.key === "ArrowRight" ? 1 : -1;
    const position = tabs.findIndex((tab) => tab.id === from);
    const next = tabs[(position + step + tabs.length) % tabs.length].id;
    setSelectedTab(next);
    tabButtons.current.get(next)?.focus();
  };

  return (
    <div
      className={`${styles.panel} ${inPage ? styles.inPagePanel : ""} ${styles.homePanel} ${fitContent ? styles.fitContent : ""}`}
      data-panel-fit={fitContent ? "content" : undefined}
    >
      <style>{panelCss}</style>
      <header className={`${styles.header} ${styles.homeHeader}`}>
        <div className={styles.brandRow}>
          <div className={styles.brandIdentity}>
            <img
              className={styles.brandMark}
              src={logoUrl}
              alt=""
              width={28}
              height={28}
            />
            <span className={styles.brandName}>Career Form</span>
          </div>
          <div className={styles.headerActions}>
            {homeView && (
              <ProfileManagementButton
                onClick={() => void openProfileManagement()}
              />
            )}
            <button
              className={styles.closeButton}
              type="button"
              aria-label="닫기"
              title={closeLabel(shortcut)}
              onClick={closePanel}
            >
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
                aria-hidden="true"
              >
                <path d="M6 6l12 12M18 6 6 18" />
              </svg>
            </button>
          </div>
        </div>
        {homeView ? (
          <>
            {/* Keeps a document title for assistive technology and focus fallbacks. */}
            <h1 className={styles.visuallyHidden}>커리어폼 패널</h1>
            <div className={styles.tabs} role="tablist">
              {tabs.map((tab) => (
                <button
                  key={tab.id}
                  ref={(element) => {
                    if (element) tabButtons.current.set(tab.id, element);
                    else tabButtons.current.delete(tab.id);
                  }}
                  className={styles.tab}
                  id={`panel-tab-${tab.id}`}
                  type="button"
                  role="tab"
                  aria-selected={activeTab === tab.id}
                  aria-controls={
                    activeTab === tab.id
                      ? `panel-tabpanel-${tab.id}`
                      : undefined
                  }
                  tabIndex={activeTab === tab.id ? 0 : -1}
                  onClick={() => setSelectedTab(tab.id)}
                  onKeyDown={(event) => moveTab(event, tab.id)}
                >
                  <span className={styles.tabLabel}>{tab.label}</span>
                  {tab.id === "postings" &&
                    deadlinePostings.urgentCount > 0 && (
                      <>
                        {" "}
                        <span
                          className={styles.tabCount}
                          aria-label={`마감 임박 ${deadlinePostings.urgentCount}건`}
                        >
                          {deadlinePostings.urgentCount}
                        </span>
                      </>
                    )}
                </button>
              ))}
            </div>
            {navigationFailed && (
              <p className={styles.navigationError} role="alert">
                프로필 관리 화면을 열지 못했습니다. 다시 시도해 주세요.
              </p>
            )}
          </>
        ) : (
          <div className={styles.titleRow}>
            {autofillActive && returnToProfile && (
              <button
                type="button"
                className={styles.returnButton}
                aria-label="수동 복사로 돌아가기"
                title="수동 복사로 돌아가기"
                onClick={returnToProfile}
                onKeyDown={(event) => {
                  if (event.key !== "Escape") return;
                  event.preventDefault();
                  event.stopPropagation();
                  returnToProfile();
                }}
              >
                <svg
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2"
                  strokeLinecap="round"
                  aria-hidden="true"
                >
                  <path d="m15 6-6 6 6 6" />
                </svg>
              </button>
            )}
            <h1 aria-label={autofillTitle ? undefined : heading.titleLabel}>
              {autofillTitle ?? heading.title ?? "자동 기입"}
            </h1>
            {!autofillTitle && heading.step && (
              <span className={styles.stepCount}>{heading.step}</span>
            )}
          </div>
        )}
      </header>
      {/* One slot for both states, so hiding the view does not remount it. */}
      {autofillView && (
        <main
          className={styles.workflowMain}
          aria-label="지원서 작업 화면"
          hidden={!autofillActive}
        >
          <PanelHeadingProvider value={setHeading}>
            {autofillView}
          </PanelHeadingProvider>
        </main>
      )}
      {!autofillActive && (
        <div
          className={styles.tabPanel}
          id={`panel-tabpanel-${activeTab}`}
          role="tabpanel"
          aria-labelledby={`panel-tab-${activeTab}`}
        >
          {activeTab === "autofill" && (
            <div className={styles.autofillTab}>
              {openResult && keptResults.length > 0 && (
                <ul className={styles.resultCards} aria-label="기입 결과">
                  {keptResults.map((kept, index) => {
                    // The run whose result screen is still there reads 방금 결과.
                    const title = kept.live
                      ? "방금 결과"
                      : `${formatResultTime(kept.at)} 결과`;
                    const countsId = `panel-kept-result-${kept.run}`;
                    return (
                      <li key={kept.run}>
                        <button
                          className={styles.resultCard}
                          ref={focusRun === kept.run ? resumeButton : undefined}
                          type="button"
                          aria-label={`${title} 다시 보기`}
                          aria-describedby={countsId}
                          onClick={() => {
                            setLastOpened(kept.run);
                            openResult(kept.run);
                          }}
                        >
                          <span className={styles.resultCardText}>
                            <b>{title}</b>
                            <small id={countsId}>
                              <span className={styles.resultCompleted}>
                                입력 완료 {kept.completed}
                              </span>
                              {" · "}
                              <span className={styles.resultPending}>
                                확인 필요 {kept.pending}
                              </span>
                            </small>
                          </span>
                          <svg
                            viewBox="0 0 24 24"
                            fill="none"
                            stroke="currentColor"
                            strokeWidth="2"
                            strokeLinecap="round"
                            aria-hidden="true"
                          >
                            <path d="m9 6 6 6-6 6" />
                          </svg>
                        </button>
                      </li>
                    );
                  })}
                </ul>
              )}
              <button
                className={styles.startButton}
                data-autofill-start
                ref={startButton}
                type="button"
                disabled={autofillPending}
                onClick={() => void startAutofill()}
              >
                {sparkleUrl && <img src={sparkleUrl} alt="" />}
                {keptResults.length > 0 ? "다시 자동 기입" : "자동 기입"}
              </button>
              <p className={styles.resumeNote}>
                {keptResults.length > 0
                  ? "결과는 이 패널을 닫으면 사라져요"
                  : "이 페이지의 입력칸을 내 프로필 값으로 채워요."}
              </p>
              {autofillFailed && (
                <p className={styles.autofillError} role="alert">
                  현재 페이지에 자동 기입 화면을 열지 못했습니다. 지원서
                  페이지에서 다시 시도해 주세요.
                </p>
              )}
            </div>
          )}
          {activeTab === "postings" && (
            <div className={styles.postingsTab}>
              {guidance &&
                deadlinePostings.status === "ready" &&
                deadlinePostings.postings.length > 0 && (
                  <PostingsNotice
                    guidance={guidance}
                    busy={push.busy}
                    onEnable={() => void enableAlerts()}
                    onOpenSettings={() => openManagement(true)}
                  />
                )}
              <DeadlinePostingList
                status={deadlinePostings.status}
                postings={deadlinePostings.postings}
                time={deadlinePostings.time}
                onRetry={deadlinePostings.retry}
                empty={
                  guidance && push.state ? (
                    <PostingsEmptyGuidance
                      guidance={guidance}
                      state={push.state}
                      unread={unreadCount}
                      busy={push.busy}
                      onEnable={() => void enableAlerts()}
                      onOpenSettings={() => openManagement(true)}
                      onOpenPostings={() => openManagement(false)}
                    />
                  ) : undefined
                }
              />
              <div className={styles.postingsFooter}>
                {postingsFailed && (
                  <p className={styles.navigationError} role="alert">
                    공고 관리 화면을 열지 못했습니다. 다시 시도해 주세요.
                  </p>
                )}
                <button
                  className={styles.postingsManage}
                  type="button"
                  onClick={() => openManagement(false)}
                >
                  공고 관리 <span aria-hidden="true">↗</span>
                  {unreadCount > 0 && (
                    <span
                      className={styles.unreadBadge}
                      aria-label={`새 공고 ${unreadCount}건`}
                    >
                      {unreadCount}
                    </span>
                  )}
                </button>
              </div>
            </div>
          )}
          {activeTab === "profile" && (
            <main
              className={`${styles.main} ${styles.profileMain}`}
              aria-label="지원 정보 목록"
              data-panel-mode={inPage ? "in-page" : "side-panel"}
            >
              <label className={styles.search}>
                <span className={styles.visuallyHidden}>프로필 검색</span>
                <svg
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="2"
                  strokeLinecap="round"
                  aria-hidden="true"
                >
                  <circle cx="11" cy="11" r="7" />
                  <path d="m20 20-3.5-3.5" />
                </svg>
                <input
                  type="search"
                  value={query}
                  placeholder="이메일, 자격증, 학교 검색"
                  onChange={(event) => setQuery(event.target.value)}
                />
              </label>

              <section className={styles.groups} aria-label="프로필 범주">
                {loadStatus === "loading" && (
                  <p className={styles.empty}>프로필을 불러오는 중입니다.</p>
                )}
                {loadStatus === "error" && (
                  <p className={styles.empty} role="alert">
                    프로필을 불러오지 못했습니다. 프로필 관리에서 다시 시도해
                    주세요.
                  </p>
                )}
                {loadStatus === "ready" && hasQuery && results.length === 0 && (
                  <div className={styles.empty}>
                    <strong>검색 결과가 없습니다.</strong>
                    <span>
                      검색어를 지우거나 프로필 관리에서 정보를 추가하세요.
                    </span>
                  </div>
                )}
                {loadStatus === "ready" &&
                  visibleGroups.map((group) => {
                    const groupItems = itemsForGroup(results, group);
                    const isOpen = hasQuery || openGroups.has(group.id);
                    const recordCount = profile
                      ? countGroupRecords(profile, group)
                      : 0;
                    const countLabel = group.showRecordCount
                      ? `${recordCount}건 `
                      : "";
                    const actionLabel = hasQuery
                      ? "검색 결과"
                      : isOpen
                        ? "접기"
                        : "펼치기";
                    const regionId = `profile-group-${group.id}`;

                    return (
                      <section className={styles.group} key={group.id}>
                        <button
                          className={styles.groupToggle}
                          type="button"
                          aria-expanded={isOpen}
                          aria-controls={regionId}
                          aria-label={`${group.label} ${countLabel}${actionLabel}`}
                          disabled={hasQuery}
                          onClick={() => toggleGroup(group.id)}
                        >
                          <span>{group.label}</span>
                          <small>
                            {group.showRecordCount
                              ? recordCount
                              : groupItems.length}
                          </small>
                          {!hasQuery && (
                            <svg
                              viewBox="0 0 24 24"
                              fill="none"
                              stroke="currentColor"
                              strokeWidth="2"
                              strokeLinecap="round"
                              aria-hidden="true"
                            >
                              <path
                                d={isOpen ? "m6 15 6-6 6 6" : "m6 9 6 6 6-6"}
                              />
                            </svg>
                          )}
                        </button>
                        {isOpen && (
                          <div className={styles.groupValues} id={regionId}>
                            {groupItems.length === 0 && (
                              <p className={styles.groupEmpty}>
                                등록된 정보가 없습니다.
                              </p>
                            )}
                            <ProfileValueList
                              items={groupItems}
                              showCategory={group.categoryIds.length > 1}
                              revealed={revealed}
                              copiedId={copiedId}
                              onCopy={(id, value) => void copy(id, value)}
                              onReveal={(id) =>
                                setRevealed((current) =>
                                  new Set(current).add(id),
                                )
                              }
                            />
                          </div>
                        )}
                      </section>
                    );
                  })}
                {copyFailed && (
                  <p className={styles.copyError} role="alert">
                    클립보드에 복사하지 못했습니다. 브라우저 권한을 확인해
                    주세요.
                  </p>
                )}
              </section>
              <div
                className={`${styles.visuallyHidden} ${styles.copyStatus}`}
                role="status"
                aria-label="복사 상태"
              >
                {copyCount > 0 && (
                  <span key={copyCount}>클립보드에 복사했어요</span>
                )}
              </div>
            </main>
          )}
        </div>
      )}
    </div>
  );
}
