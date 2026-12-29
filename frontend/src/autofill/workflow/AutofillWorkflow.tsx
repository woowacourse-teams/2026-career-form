import { browser } from "wxt/browser";
import { storedAttachmentKinds } from "../../attachments/model";
import {
  debugRunBuild,
  debugStageCounts,
} from "../debug/structural-diagnostics";
import { runtimeRules } from "../policy/runtime-rules";
import {
  nativePolicyRequired,
  installExecutionPolicy,
  executionPolicy,
} from "./execution-policy";
import {
  createStaticFieldsSession,
  type AnalyzeFieldsSnapshot,
  type StaticFieldsSession,
} from "./static-fields-session";
import { componentBasicControls } from "../policy/components/fingerprint";
import {
  resolveDocumentCompany,
  requiresAdapterAnswer,
  isUnsupportedHplace,
  unsupportedHplaceKind,
} from "../adapters/company";
import {
  createPreparationOptions,
  prepareApprovedPlans,
  preparationExceptionTitle,
} from "./preparation-options";
import { useWriteProgress } from "./use-write-progress";
import { useReviewDiagnostics } from "./use-review-diagnostics";
import { useOperatedFields } from "./use-operated-fields";
import { resultFieldOptions, resultFieldState } from "./result-field-state";
import { emitResultDiagnostics } from "../generic/result-diagnostics";
import {
  buildResultModel,
  profileGroups,
  unfilledCandidateIds,
} from "./result-model";
import {
  captureComponentResultTargets,
  recollectComponentResultRegistry,
} from "./component-result-registry";
import {
  retainedDriverCandidates,
  retainedDriverReviewResults,
} from "./retained-drivers";
import { useEffect, useMemo, useReducer, useRef, useState } from "react";
import { candidateElements } from "../write/outline-overlays";
import { toResultRecord, type ResultSummary } from "./result-summary";
import { createFieldPresentation } from "../write/field-presentation";
import { createUnfilledPresentation } from "../write/unfilled-presentation";
import { progressCategory, type WorkflowActivity } from "./progress-model";
import type { CandidateRegistry } from "../dom/candidate-registry";
import type { AddressResult } from "../address/types";
import {
  getWorkflowAdapter,
  type WorkflowDiagnostic,
} from "../adapters/workflow";
import type { PreparationPlan } from "../api/types";
import type { Profile } from "../../profile/model";
import {
  collectFieldsSnapshot,
  collectPreparationSnapshot,
  type CollectedSnapshot,
} from "../dom/collect";
import { executeApprovedPreparationPlans } from "../preparation/executor";
import { preparationFailureMessage } from "../preparation/failure-message";
import {
  buildReviewPlan,
  resolveProfileFieldValue,
  type ReviewPlanItem,
} from "../review/review-plan";
import {
  executeApprovedWritesAfterPageSettles,
  type ApprovedWriteResult,
  type WriteResultListener,
} from "../write/executor";
import { WorkflowScreens } from "./WorkflowScreens";
import { WorkflowError, type WorkflowErrorKind } from "./WorkflowError";
import loadingStyles from "./WorkflowLoading.module.css";
import {
  errorDetail,
  interruptedStopReason,
  startErrorKind,
} from "./start-error";
import { observeQuality } from "../quality/safe-observation";
import {
  createAnalyzeFields,
  type DeferredDriverFailures,
  type CompletedGenericStateDriver,
  type ComponentStateDriverReceipt,
  type GenericSearchFollowUp,
} from "./workflow-analysis";
import { createWriteRevealedFields } from "./revealed-fields";
import { fillableControls, newlyRevealedControls } from "./generic-follow-up";
import {
  appearableProfileItems,
  isPreApprovedItem,
  preApprovalKeyOf,
  preApprovalScope,
} from "./pre-approval";
import { watchRevealedFields } from "./reveal-watch";
import { saveWrittenRows, type RowSaveManual } from "../generic/row-save";
import {
  hasUnsavedEntries,
  isNextBoxEntry,
  savedEntryOffsets,
} from "./single-box-entries";
import { recordOf, rowSaveFields } from "./row-save-fields";
import { useEntryRows } from "./use-entry-rows";
import { createReviewActions, sensitiveValueApproved } from "./review-actions";
import {
  createSearchFollowUpRecorder,
  takeWrittenSearchFollowUp,
} from "./search-follow-up-state";
import { completedSearchFollowUpsRefIsCurrent } from "./search-follow-up-analysis";
import { collectRevealDiagnostics } from "./reveal-diagnostics";
import { approvedReviewExecution } from "./workflow-write-items";
import {
  preparationItem,
  safeErrorTitle,
  type PreparationItem,
  type Stage,
  runtimeAddressSearch,
  type WorkflowProps,
} from "./workflow-model";
import { prepareMixedSectionRows } from "./mixed-section-preparation";
import {
  runGenericStructureLoop,
  type StructureLoopAction,
} from "../generic/structure-loop";
import {
  collectGenericStructureSnapshot,
  type GenericStructureContext,
} from "../generic/structure-context";

import {
  createStructureDiagnostics,
  structureConsoleLine,
  type StructureDiagnostics,
} from "../generic/structure-diagnostics";
import { debugWarn } from "../debug/autofill-debug";
import {
  AttachmentSection,
  type AttachedFile,
} from "../attachments/AttachmentSection";
import { careerlinkPhotoFollowUp } from "../adapters/careerlink/photo";
import { v1PhotoAttachFollowUp } from "../adapters/hplace/v1-photo-dialog";
import {
  isV1HistoryPage,
  ownedV1HistoryAddAction,
} from "../adapters/hplace/v1-history-controls";
import {
  isV1ExtraPage,
  ownedV1ExtraAddAction,
} from "../adapters/hplace/v1-extra-controls";
import { useDeveloperMode } from "../debug/developer-mode";
import { localWorkflowLog } from "../debug/local-workflow";

export { localItemCount, shouldRunRevealPlan } from "./workflow-model";

const MAX_REVEAL_WATCH_ROUNDS = 5;
const MAX_ENTRY_PASSES = 10;

export function AutofillWorkflow(props: WorkflowProps) {
  const [loaded, setLoaded] = useState(false);
  const [error, setError] = useState<{
    kind: WorkflowErrorKind;
    detail: string;
  }>();
  // Retry only runs from the user's click and reloads the policy afresh.
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    let active = true;
    const url = props.pageDocument.URL;
    void debugRunBuild(() =>
      browser.runtime.sendMessage({ type: "AUTOFILL_GET_INSTALLED_BUILD" }),
    );
    setLoaded(false);
    setError(undefined);
    const siteUrl = new URL(url);
    Promise.resolve(
      props.apiClient.loadExecutionPolicy?.({
        host: siteUrl.host,
        pathPattern: siteUrl.pathname,
      }),
    )
      .then((policy) => {
        if (!active || props.pageDocument.URL !== url) return;
        installExecutionPolicy(props.pageDocument, policy);
        setLoaded(true);
      })
      .catch((error: unknown) => {
        if (!active) return;
        setError({ kind: startErrorKind(error), detail: errorDetail(error) });
      });
    return () => {
      active = false;
    };
  }, [props.apiClient, props.pageDocument, attempt]);
  const [developerMode] = useDeveloperMode();
  if (error)
    return (
      <WorkflowError
        kind={error.kind}
        developerMode={developerMode}
        detail={error.detail}
        onRetry={() => setAttempt((count) => count + 1)}
        onBack={props.onExit}
      />
    );
  if (!loaded)
    return (
      <div className={loadingStyles.container}>
        <p className={loadingStyles.status} role="status">
          사이트 입력 정책을 확인하고 있어요
        </p>
      </div>
    );
  return (
    <PolicyReadyWorkflow
      key={attempt}
      {...props}
      onRetry={() => setAttempt((count) => count + 1)}
    />
  );
}

function PolicyReadyWorkflow({
  exitInToolbar = false,
  followFields = false,
  apiClient,
  repository,
  attachmentStore,
  pageDocument,
  onExit,
  unsupportedImageUrl,
  writingImageUrl,
  addressSearch = runtimeAddressSearch,
  hidden = false,
  onResultReady,
  onRestart,
  onResultRecord,
  onRetry,
}: WorkflowProps & { onRetry(): void }) {
  const companyId = resolveDocumentCompany(pageDocument);
  // Analysis may replace the installed policy mid-run. The structure loop
  // stays tied to the policy present when the workflow started, so a document
  // that began with site-specific policy never falls back to it.
  const siteSpecificPolicyAtStart = useMemo(() => {
    const policy = executionPolicy(pageDocument);
    return (
      !!policy &&
      (!!policy.browserPolicy ||
        !!policy.componentPolicy ||
        policy.searches.length > 0 ||
        policy.failureScopes.length > 0 ||
        !!policy.address)
    );
  }, [pageDocument]);
  const staticFieldsSession = useRef<StaticFieldsSession | undefined>(
    undefined,
  );
  const analyzeFieldsSnapshot: AnalyzeFieldsSnapshot = (snapshot) =>
    staticFieldsSession.current
      ? staticFieldsSession.current(snapshot)
      : apiClient.analyzeFields(snapshot.request);
  const adapter = getWorkflowAdapter(pageDocument);
  const presentation = useMemo(
    () => createFieldPresentation(pageDocument),
    [pageDocument],
  );
  const unfilledPresentation = useMemo(
    () => createUnfilledPresentation(pageDocument),
    [pageDocument],
  );
  const [currentCategory, setCurrentCategory] = useState<string>();
  const [developerMode] = useDeveloperMode();
  // 진행 항목은 기입 묶음을 가로질러 누적되므로 묶음별 처리 수를 따로 센다.
  const batchDoneIds = useRef(new Set<string>());
  // 범용 재확인 뒤의 묶음은 앞 묶음의 처리 수에 이어서 센다.
  const batchBase = useRef(0);
  const [writeBatch, setWriteBatch] = useState({ total: 0, done: 0 });
  const [activity, setActivity] = useState<WorkflowActivity>("matching");
  const { operated, operatedCategories, recordOperation } =
    useOperatedFields(pageDocument);
  const {
    progressTracker,
    progress,
    onWriteResult: recordWriteResult,
  } = useWriteProgress(
    pageDocument,
    () => mounted.current && !addressRun.current.controller.signal.aborted,
    recordOperation,
  );
  const onWriteResult: WriteResultListener = (item, result, registry) => {
    recordWriteResult(item, result, registry);
    batchDoneIds.current.add(item.candidateId);
    setWriteBatch((batch) => ({
      ...batch,
      done: batchBase.current + batchDoneIds.current.size,
    }));
    observeQuality(() => apiClient.quality?.write(item, result, registry));
  };
  const presentField = async (
    registry: CandidateRegistry,
    item: ReviewPlanItem,
  ) => {
    if (!mounted.current || addressRun.current.controller.signal.aborted)
      return;
    setCurrentCategory(progressCategory(item));
    if (!followFields) return;
    presentation.show(registry, item.candidateId);
    await new Promise<void>((resolve) => setTimeout(resolve, 0));
  };
  const addressRun = useRef<{
    controller: AbortController;
    button?: Element;
    task?: Promise<AddressResult>;
  }>({ controller: new AbortController() });
  const [addressResult, setAddressResult] = useState<AddressResult>();
  const executionPending = useRef(false);
  const structureActions = useRef<StructureLoopAction[]>([]);
  const structureDiagnostics = useRef<StructureDiagnostics | undefined>(
    undefined,
  );
  const genericStructure = useRef<GenericStructureContext | undefined>(
    undefined,
  );
  const genericCollector =
    useRef<Parameters<typeof createAnalyzeFields>[0]["collectFields"]>(
      undefined,
    );
  const writeController = useRef(new AbortController());
  const mounted = useRef(true);
  const [fieldStage, setStage] = useState<Stage>("analyzing");
  const [profile, setProfile] = useState<Profile>();
  const entryRows = useEntryRows({
    stage: fieldStage,
    adapter,
    pageDocument,
    profile,
  });
  const { stage } = entryRows;
  const [attachedFiles, setAttachedFiles] = useState<readonly AttachedFile[]>(
    [],
  );
  const [preparationSnapshot, setPreparationSnapshot] =
    useState<ReturnType<typeof collectPreparationSnapshot>>();
  const [preparationItems, setPreparationItems] = useState<PreparationItem[]>(
    [],
  );
  const [preparationExecutionPending, setPreparationExecutionPending] =
    useState(false);
  const [reviewItems, setReviewItems] = useState<ReviewPlanItem[]>([]);
  const approvedSensitiveValues = useRef(new Map<string, string>());
  const consideredSensitiveValues = useRef(new Map<string, string>());
  const freshDefaultControls = useRef(new WeakSet<Element>());
  // Generic pages that reveal new fields after a write get a bounded number
  // of extra review passes (observed reveal, no aria-controls needed).
  const revealPasses = useRef(0);
  // Revealed fields approved in advance by the first pass (#358): written in
  // their reveal pass. The fields a reveal pass does not write are listed in
  // the result.
  const preApprovedScope = useRef<ReadonlySet<string>>(new Set());
  const firstReviewKeys = useRef<ReadonlySet<string>>(new Set());
  const [revealReview, setRevealReview] = useState(false);
  const lastPassResults = useRef<ApprovedWriteResult[]>([]);
  const [autoExecutePending, setAutoExecutePending] = useState(false);
  const [autoWrittenLabels, setAutoWrittenLabels] = useState<string[]>([]);
  const [manualRevealedLabels, setManualRevealedLabels] = useState<string[]>(
    [],
  );
  const autoWrittenKeys = useRef(new Set<string>());
  const revealWatchRounds = useRef(0);
  // Row saves (#370): the rows the extension saved, and whether a save it
  // could not confirm stopped the later rows of its category.
  const savedRowKeys = useRef(new Set<string>());
  const rowSaveStopped = useRef(new Set<string>());
  // A single entry box is refilled with the next stored entry after each
  // confirmed save; entry passes are capped apart from reveal passes.
  const singleRowEntryOffsets = useRef<ReadonlyMap<string, number>>(new Map());
  const entryPasses = useRef(0);
  const writtenBefore = (
    item: Parameters<typeof isNextBoxEntry>[0],
    registry: Parameters<typeof progressTracker.wasWritten>[1],
  ) =>
    progressTracker.wasWritten(item.candidateId, registry) &&
    !isNextBoxEntry(item, singleRowEntryOffsets.current, savedRowKeys.current);
  const [rowSave, setRowSave] = useState<{
    saved: number;
    manual: RowSaveManual[];
    stopped: string[];
  }>({ saved: 0, manual: [], stopped: [] });
  const completedDriverKeys = useRef<ReadonlySet<string>>(new Set());
  const completedGenericStateDrivers = useRef<
    ReadonlyMap<string, CompletedGenericStateDriver>
  >(new Map());
  const completedComponentStateDrivers = useRef<
    Map<string, ComponentStateDriverReceipt>
  >(new Map());
  const searchFollowUp = useRef<GenericSearchFollowUp | undefined>(undefined);
  const completedSearchFollowUps = useRef<readonly GenericSearchFollowUp[]>([]);
  const deferredDriverGroups = useRef<ReadonlySet<Element>>(new Set());
  const deferredDriverFailures = useRef<DeferredDriverFailures>(new WeakMap());
  const [revealedPreparationKeys, setRevealedPreparationKeys] = useState<
    ReadonlySet<string>
  >(new Set());
  const [selectedPreparationKeys, setSelectedPreparationKeys] = useState<
    ReadonlySet<string>
  >(new Set());
  const [fieldsSnapshot, setFieldsSnapshot] =
    useState<
      CollectedSnapshot<ReturnType<typeof collectFieldsSnapshot>["request"]>
    >();
  const onGenericGrades = useReviewDiagnostics(
    stage,
    companyId,
    reviewItems,
    fieldsSnapshot,
    pageDocument,
    profile,
  );
  const [resultRegistry, setResultRegistry] = useState<CandidateRegistry>();
  const [partial, setPartial] = useState(false);
  const [warnings, setWarnings] = useState<string[]>([]);
  const [exceptionTitle, setExceptionTitle] =
    useState("분석을 완료하지 못했습니다");
  // A caught error can carry server or contract text. It never becomes the
  // reason on screen; developer mode shows it in the error details.
  const [caughtText, setCaughtText] = useState<string>();
  // Set only when the first analysis fails; later exceptions are interruptions.
  const [startError, setStartError] = useState<{
    kind: WorkflowErrorKind;
    detail: string;
  }>();
  const [results, setResults] = useState<ApprovedWriteResult[]>([]);
  const [analysisSummary, setAnalysisSummary] = useState<{
    mode: "ADAPTER" | "GENERIC";
    durationMs: number;
    fieldCount: number;
    matchedCount: number;
  }>();
  const appearableItems = useMemo(
    () =>
      stage === "review" &&
      revealPasses.current === 0 &&
      analysisSummary?.mode === "GENERIC" &&
      profile
        ? appearableProfileItems(profile, reviewItems)
        : [],
    [stage, reviewItems, profile, analysisSummary],
  );
  const [workflowDiagnostics, setWorkflowDiagnostics] = useState<
    WorkflowDiagnostic[]
  >([]);

  const onSearchFollowUp = createSearchFollowUpRecorder(
    pageDocument,
    searchFollowUp,
  );

  const analyzeFields: ReturnType<typeof createAnalyzeFields> = (...args) =>
    createAnalyzeFields({
      onActivity: setActivity,
      onWriteResult,
      onSearchFollowUp,
      searchFollowUp,
      completedSearchFollowUps,
      onAddressOperation: (element) =>
        recordOperation(element, "연락처와 주소"),
      onAnalysis: setAnalysisSummary,
      onGenericGrades,
      adapter: getWorkflowAdapter(pageDocument),
      addressRun,
      addressSearch,
      apiClient,
      analyzeFieldsSnapshot,
      collectFields: genericCollector.current,
      genericStructure: genericStructure.current,
      refreshFieldsAfterPass: (snapshot, eligible) =>
        staticFieldsSession.current?.refreshAfterPass(snapshot, eligible) ??
        Promise.resolve(false),
      pageDocument,
      repository,
      approvedSensitiveValues,
      consideredSensitiveValues,
      freshDefaultControls,
      singleRowEntryOffsets,
      completedDriverKeys,
      completedGenericStateDrivers,
      completedComponentStateDrivers,
      deferredDriverGroups,
      deferredDriverFailures,
      setAddressResult,
      setExceptionTitle,
      setStage,
      setFieldsSnapshot,
      setResultRegistry,
      rebindResultProgress: (items, originalRegistry, currentRegistry) => {
        items.forEach((item) =>
          progressTracker.rebindWritten(
            item,
            originalRegistry,
            currentRegistry,
          ),
        );
      },
      setReviewItems,
      setPartial,
      setWarnings,
      setResults,
      presentField,
    })(...args);

  useEffect(() => () => presentation.clear(), [presentation]);
  useEffect(() => {
    if (stage !== "writing") {
      presentation.clear();
      setCurrentCategory(undefined);
    }
  }, [stage, presentation]);
  // Out of view, a field located from the result keeps no highlight.
  useEffect(() => {
    if (hidden) presentation.clear();
  }, [hidden, presentation]);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
      writeController.current.abort();
    };
  }, []);

  useEffect(() => {
    let active = true;
    staticFieldsSession.current =
      executionPolicy(pageDocument)?.browserPolicy?.refreshAfterPass ||
      executionPolicy(pageDocument)?.componentPolicy?.workflow.refreshAfterPass
        ? createStaticFieldsSession(apiClient, {
            rebindComponentElements:
              executionPolicy(pageDocument)?.componentPolicy?.workflow
                .rebindReplacedControls === true,
          })
        : undefined;
    observeQuality(() => apiClient.quality?.begin());
    apiClient.beginFill?.();
    const run: {
      controller: AbortController;
      button?: Element;
      task?: Promise<AddressResult>;
    } = { controller: new AbortController() };
    addressRun.current = run;
    revealPasses.current = 0;
    entryPasses.current = 0;
    const start = async () => {
      try {
        if (isUnsupportedHplace(pageDocument)) {
          setStage("unsupported");
          return;
        }
        const loadedProfile = await repository.load();
        if (!active) return;
        if (isUnsupportedHplace(pageDocument)) {
          setStage("unsupported");
          return;
        }
        setProfile(loadedProfile);
        completedComponentStateDrivers.current.clear();
        // Generic documents prepare themselves: the loop decides each
        // structural action locally and asks only for interaction decisions.
        // Documents with site-specific policy and clients without these
        // endpoints keep the approved preparation flow below. The common
        // provider policy alone declares no structure, so it does not block
        // the loop.
        if (
          companyId === "generic" &&
          !siteSpecificPolicyAtStart &&
          apiClient.decideInteractions &&
          apiClient.classifySections &&
          apiClient.analyzeGenericFields
        ) {
          structureActions.current = [];
          setActivity("preparing");
          const structure = await runGenericStructureLoop({
            document: pageDocument,
            profile: loadedProfile,
            apiClient,
            signal: run.controller.signal,
            onAction: (action) => structureActions.current.push(action),
          });
          if (!active) return;
          structureDiagnostics.current = createStructureDiagnostics(
            true,
            structureActions.current,
          );
          debugWarn(structureConsoleLine(structureDiagnostics.current));
          genericStructure.current = structure.context;
          genericCollector.current = (document, signal) =>
            collectGenericStructureSnapshot(
              document,
              signal,
              structure.context,
            );
          await analyzeFields(loadedProfile);
          return;
        }
        if (companyId === "generic") {
          structureDiagnostics.current = createStructureDiagnostics(false, []);
          debugWarn(structureConsoleLine(structureDiagnostics.current));
        }
        const snapshot = collectPreparationSnapshot(pageDocument);
        const analysis = await apiClient.analyzePreparation(snapshot.request);
        debugStageCounts(
          "preparation-plan",
          analysis.preparationPlans.length,
          0,
        );
        if (!active) return;
        if (isUnsupportedHplace(pageDocument)) {
          setStage("unsupported");
          return;
        }
        if (
          companyId === "generic" &&
          analysis.mode === "ADAPTER" &&
          componentBasicControls(pageDocument)
        )
          throw new Error("Unverified Component forms page structure");
        if (
          (runtimeRules(pageDocument)?.components?.workflow
            .requireAdapterResponse ||
            requiresAdapterAnswer(pageDocument) ||
            nativePolicyRequired(pageDocument)) &&
          analysis.mode !== "ADAPTER"
        )
          throw new Error("Unexpected generic response for registered adapter");
        if (
          resolveDocumentCompany(pageDocument) === "hplace" &&
          analysis.preparationPlans.length > 0 &&
          // v1 steps 2 and 3 (CF-509, CF-510): only their verified add actions.
          !(
            (isV1HistoryPage(pageDocument) || isV1ExtraPage(pageDocument)) &&
            analysis.preparationPlans.every((plan) => {
              const action = snapshot.registry.lookupAction(
                plan.actionCandidateId,
              );
              return (
                plan.command === "ADD_REPEATABLE_GROUP" &&
                action.status === "ready" &&
                (ownedV1HistoryAddAction(action.handle) !== undefined ||
                  ownedV1ExtraAddAction(action.handle) !== undefined)
              );
            })
          )
        )
          throw new Error(
            "Unexpected preparation action for Hplace registration",
          );
        const adapter = getWorkflowAdapter(pageDocument);

        if (!active) return;
        if (
          analysis.mode === "GENERIC" &&
          analysis.warningCodes?.includes("LLM_UNAVAILABLE")
        ) {
          setStage("unsupported");
          return;
        }
        if (analysis.analysisStatus === "BLOCKED") {
          await analyzeFields(loadedProfile);
          return;
        }
        const searchPlans = analysis.preparationPlans.filter(
          (plan) => plan.command === "SEARCH_ADDRESS",
        );
        if (
          analysis.mode === "ADAPTER" &&
          searchPlans.length === 1 &&
          adapter.runAddress
        ) {
          const action = snapshot.registry.lookupAction(
            searchPlans[0].actionCandidateId,
          );
          if (
            action.status === "ready" ||
            (action.status === "blocked" && action.reason === "readonly")
          )
            run.button = action.handle.element;
        }
        const educationPlans = adapter.educationPreparationActionId
          ? analysis.preparationPlans.filter((plan) => {
              if (plan.command !== "ADD_REPEATABLE_GROUP") return false;
              const action = snapshot.registry.lookupAction(
                plan.actionCandidateId,
              );
              return (
                action.status === "ready" &&
                action.handle.candidate.domId ===
                  adapter.educationPreparationActionId
              );
            })
          : [];
        if (
          educationPlans.length > 0 &&
          adapter.prepareEducation &&
          analysis.mode === "ADAPTER"
        ) {
          setActivity("preparing");
          if (
            educationPlans.length !== 1 ||
            !(await adapter.prepareEducation(
              pageDocument,
              loadedProfile,
              run.controller.signal,
            ))
          ) {
            if (!active) return;
            setExceptionTitle(
              "학력 종류와 입력 행을 안전하게 준비하지 못했습니다",
            );
            setStage("exception");
            return;
          }
        }
        if (!active) return;
        const preparationPlans = analysis.preparationPlans.filter(
          (plan) =>
            plan.command !== "SEARCH_ADDRESS" && !educationPlans.includes(plan),
        );
        if (preparationPlans.length === 0) {
          await prepareMixedSectionRows({
            document: pageDocument,
            profile: loadedProfile,
            signal: run.controller.signal,
            recordOperation,
          });
          if (!active) return;
          await analyzeFields(loadedProfile);
          return;
        }
        // Stored files and links decide attachment-row adds.
        const attachmentKinds = await storedAttachmentKinds(attachmentStore);
        if (!active) return;
        setPreparationSnapshot(snapshot);
        const items = preparationPlans.map((plan) =>
          preparationItem(
            plan,
            snapshot,
            loadedProfile,
            adapter,
            attachmentKinds,
          ),
        );
        // Parent additions precede nested additions; the follow-up recollects
        // children with guards captured against the final parent topology.
        const addingParents = new Set(
          items.flatMap((item) => {
            const lookup = snapshot.registry.lookupAction(
              item.plan.actionCandidateId,
            );
            return item.runnable &&
              (item.requiredAdditions ?? 0) > 0 &&
              "handle" in lookup &&
              lookup.handle.owner === "native" &&
              !lookup.handle.itemId
              ? [lookup.handle.sectionId]
              : [];
          }),
        );
        setPreparationItems(
          items.filter((item) => {
            const lookup = snapshot.registry.lookupAction(
              item.plan.actionCandidateId,
            );
            return !(
              "handle" in lookup &&
              lookup.handle.owner === "native" &&
              lookup.handle.itemId &&
              addingParents.has(lookup.handle.sectionId)
            );
          }),
        );
        setWarnings(analysis.warningCodes ?? []);
        setPreparationExecutionPending(true);
      } catch (error) {
        if (!active) return;
        setCaughtText(safeErrorTitle(error));
        setStartError({
          kind: startErrorKind(error),
          detail: errorDetail(error),
        });
        setStage("exception");
      }
    };
    void start();
    return () => {
      active = false;
      run.controller.abort();
      observeQuality(() => apiClient.quality?.finish("CANCELLED"));
    };
  }, [
    apiClient,
    pageDocument,
    repository,
    companyId,
    siteSpecificPolicyAtStart,
  ]);

  useEffect(() => {
    if (stage === "result" || stage === "exception" || stage === "unsupported")
      observeQuality(() => apiClient.quality?.finish("COMPLETED"));
  }, [apiClient, stage]);

  const executePreparation = async () => {
    if (!profile || !preparationSnapshot || executionPending.current) return;
    if (isUnsupportedHplace(pageDocument)) {
      setStage("unsupported");
      return;
    }
    executionPending.current = true;
    try {
      const { runnablePlans, isApprovedPreparation } = prepareApprovedPlans({
        stage,
        profile,
        preparationItems,
        selectedPreparationKeys,
        consideredSensitiveValues: consideredSensitiveValues.current,
        approvedSensitiveValues: approvedSensitiveValues.current,
      });

      setStage("analyzing");
      setActivity("preparing");
      if (runnablePlans.length === 0) {
        const addedRowsToEmptyForm = adapter.hasFreshRows(runnablePlans);
        await analyzeFields(profile, addedRowsToEmptyForm);
        return;
      }
      const preparationOptions = createPreparationOptions({
        adapter,
        pageDocument,
        profile,
        repository,
        freshDefaultControls,
        writeController,
        mounted,
        recordOperation,
      });
      const result = await executeApprovedPreparationPlans({
        approvedPlans: runnablePlans,
        ...preparationOptions(preparationSnapshot),
        diagnosticsStage: "preparation-initial",
      });

      if (result.status !== "completed") {
        setExceptionTitle(
          preparationExceptionTitle(result, runnablePlans, preparationSnapshot),
        );
        setStage("exception");
        return;
      }
      try {
        setStage("analyzing");
        const addedRowsToEmptyForm = adapter.hasFreshRows(runnablePlans);
        setWorkflowDiagnostics(
          collectRevealDiagnostics({
            adapter,
            document: pageDocument,
            profile,
            approvedSensitiveValues: approvedSensitiveValues.current,
            recordOperation,
          }),
        );
        await prepareMixedSectionRows({
          document: pageDocument,
          profile,
          signal: writeController.current.signal,
          recordOperation,
        });
        // Newly created school rows can reveal their own major add action.
        // Only an adapter-opted-in action may run here, with its live row count.
        const followUpSnapshot = collectPreparationSnapshot(pageDocument);
        setActivity("matching");
        const followUpAnalysis = await apiClient.analyzePreparation(
          followUpSnapshot.request,
        );
        if (
          followUpAnalysis.analysisStatus === "BLOCKED" ||
          ((runtimeRules(pageDocument)?.components?.workflow
            .requireAdapterResponse ||
            requiresAdapterAnswer(pageDocument) ||
            nativePolicyRequired(pageDocument)) &&
            followUpAnalysis.mode !== "ADAPTER")
        )
          throw new Error("Unexpected adapter response");

        if (adapter.diagnosticsTitle) {
          setWorkflowDiagnostics((previous) => [
            ...previous,
            {
              code: "FOLLOW_UP_PLANS",
              count: followUpAnalysis.preparationPlans.filter(
                (plan) => plan.command === "SELECT_OPTION_TO_REVEAL",
              ).length,
            },
          ]);
        }
        const followUpPlans = followUpAnalysis.preparationPlans
          .filter((plan) => {
            if (plan.command === "SELECT_OPTION_TO_REVEAL") return true;
            if (plan.command !== "ADD_REPEATABLE_GROUP") return false;
            const action = followUpSnapshot.registry.lookupAction(
              plan.actionCandidateId,
            );
            return (
              action.status === "ready" &&
              adapter.followUpRepeatableAction?.(
                action.handle.candidate.domId,
              ) === true
            );
          })
          .map((plan) => ({
            ...preparationItem(plan, followUpSnapshot, profile, adapter),
            approved: true,
          }))
          .filter(isApprovedPreparation)
          .filter(
            (item) =>
              item.plan.command !== "ADD_REPEATABLE_GROUP" ||
              (item.requiredAdditions ?? 0) > 0,
          );
        if (followUpPlans.length > 0) {
          setActivity("preparing");
          const followUpResult = await executeApprovedPreparationPlans({
            approvedPlans: followUpPlans,
            ...preparationOptions(followUpSnapshot),
            diagnosticsStage: "preparation-follow-up",
          });

          if (followUpResult.status !== "completed") {
            setExceptionTitle(
              followUpResult.status === "failed"
                ? preparationFailureMessage(followUpResult.reason)
                : "준비 동작을 안전하게 완료하지 못했습니다",
            );
            setStage("exception");
            return;
          }
          await writeRevealedFields(profile, followUpPlans);
        }
        await analyzeFields(profile, addedRowsToEmptyForm);
      } catch (error) {
        if (mounted.current) {
          setCaughtText(safeErrorTitle(error));
          setExceptionTitle(interruptedStopReason(error));
          setStage("exception");
        }
      }
    } catch (error) {
      if (mounted.current) {
        setCaughtText(safeErrorTitle(error));
        setExceptionTitle(interruptedStopReason(error));
        setStage("exception");
      }
    } finally {
      executionPending.current = false;
    }
  };

  const writeRevealedFields = createWriteRevealedFields({
    onActivity: setActivity,
    onWriteResult,
    adapter,
    apiClient,
    analyzeFieldsSnapshot,
    pageDocument,
    setWorkflowDiagnostics,
    presentField: async (registry, item) => {
      setStage("writing");
      await presentField(registry, item);
    },
    signal: addressRun.current.controller.signal,
  });

  const { toggleReviewItem } = createReviewActions(setReviewItems);

  const executeWrites = async () => {
    if (!fieldsSnapshot || executionPending.current) return;
    executionPending.current = true;
    if (revealPasses.current === 0) {
      preApprovedScope.current = preApprovalScope(appearableItems);
      firstReviewKeys.current = new Set(
        reviewItems.flatMap((item) => {
          const key =
            item.hiddenFromReview || item.disabled
              ? undefined
              : preApprovalKeyOf(item);
          return key ? [key] : [];
        }),
      );
    }
    setResultRegistry(undefined);
    try {
      const retainedDrivers = retainedDriverReviewResults(
        retainedDriverCandidates(
          reviewItems,
          fieldsSnapshot.registry,
          completedGenericStateDrivers.current,
        ),
        completedGenericStateDrivers.current,
      );
      if (
        retainedDrivers.unmatched ||
        retainedDrivers.results.some((result) => result.status === "skipped")
      ) {
        if (retainedDrivers.unmatched) {
          setWarnings((current) => [
            ...current,
            "자동으로 적용한 조건부 선택을 재분석에서 확인하지 못했습니다. 직접 확인해 주세요.",
          ]);
        }
        setResults(retainedDrivers.results);
        setStage("result");
        return;
      }
      const retainedCandidateIds = new Set([
        ...retainedDrivers.results.map((result) => result.candidateId),
        // A later generic pass never re-executes a field an earlier pass wrote.
        ...(analysisSummary?.mode === "GENERIC"
          ? reviewItems
              .filter((item) => writtenBefore(item, fieldsSnapshot.registry))
              .map((item) => item.candidateId)
          : []),
      ]);
      const { executableReviewItems, approvedCandidateIds } =
        approvedReviewExecution(reviewItems, retainedCandidateIds);
      if (
        profile &&
        JSON.stringify(await repository.load()) !== JSON.stringify(profile)
      ) {
        setExceptionTitle(
          "확인 후 프로필이 변경되었습니다. 다시 시작해 주세요",
        );
        setStage("exception");
        return;
      }
      if (
        !completedSearchFollowUpsRefIsCurrent(
          completedSearchFollowUps,
          profile!,
          pageDocument,
        )
      ) {
        setExceptionTitle("검색 후 입력 항목이 변경되어 다시 확인해야 합니다");
        setStage("exception");
        return;
      }
      batchBase.current =
        revealPasses.current > 0 && analysisSummary?.mode === "GENERIC"
          ? batchBase.current + batchDoneIds.current.size
          : 0;
      batchDoneIds.current = new Set();
      setWriteBatch({
        total: batchBase.current + approvedCandidateIds.size,
        done: batchBase.current,
      });
      setStage("writing");
      localWorkflowLog("writes-start", {
        passes: revealPasses.current,
        approved: approvedCandidateIds.size,
      });
      writeController.current.abort();
      writeController.current = new AbortController();
      const approvedProfile = JSON.stringify(profile);
      const controlsBefore =
        analysisSummary?.mode === "GENERIC"
          ? fillableControls(pageDocument)
          : undefined;
      const componentTargets = executionPolicy(pageDocument)?.componentPolicy
        ?.workflow.captureDriverResults
        ? captureComponentResultTargets(fieldsSnapshot.registry, reviewItems)
        : undefined;
      let settledComponentRegistry: CandidateRegistry | undefined;
      const nextResults = await executeApprovedWritesAfterPageSettles({
        ...(componentTargets
          ? {
              settledRegistry: () => {
                settledComponentRegistry = recollectComponentResultRegistry(
                  pageDocument,
                  componentTargets,
                  reviewItems,
                );
                return settledComponentRegistry;
              },
            }
          : {}),
        onResult: onWriteResult,
        beforeWrite: (item) => presentField(fieldsSnapshot.registry, item),
        onSearchFollowUp: (item, controls) =>
          onSearchFollowUp(item, controls, fieldsSnapshot.registry),
        items: executableReviewItems,
        approvedCandidateIds,
        registry: fieldsSnapshot.registry,
        ...(analysisSummary?.mode === "GENERIC"
          ? { followUpHaltScope: "row" as const }
          : {}),
        ...(analysisSummary?.mode === "GENERIC" && apiClient.decideInteractions
          ? {
              interactionDecisionProvider:
                apiClient.decideInteractions.bind(apiClient),
            }
          : {}),
        assertCurrent: () =>
          mounted.current && !writeController.current.signal.aborted,
        signal: writeController.current.signal,
        document: pageDocument,
        beforeMutation: async () =>
          mounted.current &&
          JSON.stringify(await repository.load()) === approvedProfile &&
          completedSearchFollowUpsRefIsCurrent(
            completedSearchFollowUps,
            profile!,
            pageDocument,
          ),
      });
      if (!mounted.current) return;
      if (settledComponentRegistry) {
        [...retainedDrivers.results, ...nextResults].forEach((result) => {
          if (result.status !== "written") return;
          const item = reviewItems.find(
            (candidate) => candidate.candidateId === result.candidateId,
          );
          if (item)
            progressTracker.rebindWritten(
              item,
              fieldsSnapshot.registry,
              settledComponentRegistry!,
            );
        });
        setResultRegistry(settledComponentRegistry);
      }
      const pendingFollowUp = takeWrittenSearchFollowUp(
        searchFollowUp,
        nextResults,
      );
      if (pendingFollowUp) {
        if (
          profile &&
          JSON.stringify(await repository.load()) !== JSON.stringify(profile)
        ) {
          setExceptionTitle(
            "검색 후 프로필이 변경되었습니다. 다시 시작해 주세요",
          );
          setStage("exception");
          return;
        }
        if (!writeController.current.signal.aborted)
          await analyzeFields(
            profile!,
            false,
            completedDriverKeys.current,
            deferredDriverGroups.current,
            0,
            { reviewOnly: true, searchFollowUp: pendingFollowUp },
          );
        return;
      }
      let nextEntryPass = false;
      if (
        analysisSummary?.mode === "GENERIC" &&
        !writeController.current.signal.aborted
      ) {
        const rows = await saveWrittenRows({
          document: pageDocument,
          fields: rowSaveFields({
            items: reviewItems,
            approvedIds: approvedCandidateIds,
            passResults: nextResults,
            registry: fieldsSnapshot.registry,
            wasWritten: (id) =>
              progressTracker.wasWritten(id, fieldsSnapshot.registry),
          }),
          savedKeys: savedRowKeys.current,
          stopped: rowSaveStopped.current,
          signal: writeController.current.signal,
        });
        if (!mounted.current) return;
        rows.saved.forEach((key) => savedRowKeys.current.add(key));
        singleRowEntryOffsets.current = savedEntryOffsets(savedRowKeys.current);
        nextEntryPass =
          rows.saved.length > 0 &&
          preApprovedScope.current.size > 0 &&
          entryPasses.current < MAX_ENTRY_PASSES &&
          profile !== undefined &&
          hasUnsavedEntries(profile, singleRowEntryOffsets.current);
        rows.stopped.forEach((category) =>
          rowSaveStopped.current.add(category),
        );
        localWorkflowLog("row-save", {
          saved: rows.saved.length,
          manual: rows.manual.length,
          stopped: rows.stopped.length,
        });
        if (rows.saved.length > 0 || rows.manual.length > 0)
          setRowSave((current) => ({
            saved: current.saved + rows.saved.length,
            manual: [
              ...current.manual.filter(
                (row) =>
                  !rows.saved.includes(row.recordKey) &&
                  !rows.manual.some((next) => next.recordKey === row.recordKey),
              ),
              ...rows.manual,
            ],
            stopped: rows.stopped,
          }));
      }
      const revealed = controlsBefore
        ? newlyRevealedControls(pageDocument, controlsBefore)
        : [];
      localWorkflowLog("reveal-check", {
        revealed: revealed.length,
        passes: revealPasses.current,
        written: nextResults.filter((result) => result.status === "written")
          .length,
        aborted: writeController.current.signal.aborted,
      });
      if (
        ((revealed.length > 0 &&
          revealPasses.current - entryPasses.current <
            (preApprovedScope.current.size > 0 ? 4 : 2) &&
          nextResults.some((result) => result.status === "written")) ||
          nextEntryPass) &&
        !writeController.current.signal.aborted
      ) {
        if (
          profile &&
          JSON.stringify(await repository.load()) !== JSON.stringify(profile)
        ) {
          setExceptionTitle(
            "입력 중 프로필이 변경되었습니다. 다시 시작해 주세요",
          );
          setStage("exception");
          return;
        }
        revealPasses.current += 1;
        if (nextEntryPass) entryPasses.current += 1;
        lastPassResults.current = [...retainedDrivers.results, ...nextResults];
        setRevealReview(true);
        await analyzeFields(
          profile!,
          false,
          completedDriverKeys.current,
          deferredDriverGroups.current,
        );
        if (revealed.length > 0)
          setWarnings((current) => [
            ...current,
            `값을 넣은 뒤 새 입력칸 ${revealed.length}개가 나타나 다시 확인했어요.`,
          ]);
        return;
      }
      setResults([...retainedDrivers.results, ...nextResults]);
      setStage("result");
    } catch (error) {
      if (mounted.current) {
        setCaughtText(safeErrorTitle(error));
        setExceptionTitle(interruptedStopReason(error));
        setStage("exception");
      }
    } finally {
      executionPending.current = false;
    }
  };

  const fillEntryRows = async () => {
    try {
      if (JSON.stringify(await repository.load()) !== JSON.stringify(profile)) {
        setExceptionTitle(
          "확인 후 프로필이 변경되었습니다. 다시 시작해 주세요",
        );
        setStage("exception");
        return;
      }
      await entryRows.fill();
    } catch (error) {
      if (!mounted.current) return;
      setCaughtText(safeErrorTitle(error));
      setExceptionTitle(interruptedStopReason(error));
      setStage("exception");
    }
  };

  // In a reveal pass, fields an earlier pass already wrote stay visible as
  // done instead of being offered (and counted) again.
  useEffect(() => {
    if (stage !== "review" || revealPasses.current === 0 || !fieldsSnapshot)
      return;
    setReviewItems((items) => {
      let changed = false;
      const next = items.map((item) => {
        if (item.disabled || !writtenBefore(item, fieldsSnapshot.registry))
          return item;
        changed = true;
        return {
          ...item,
          selected: false,
          disabled: true,
          reason: "앞 단계에서 이미 기입했어요.",
        };
      });
      return changed ? next : items;
    });
  }, [stage, fieldsSnapshot]);

  // A generic page never stops at the review screen: the analysis hands over
  // its items and the selected ones are written at once.
  useEffect(() => {
    if (
      stage !== "review" ||
      revealReview ||
      analysisSummary?.mode !== "GENERIC" ||
      !fieldsSnapshot
    )
      return;
    setAutoExecutePending(true);
  }, [stage, revealReview]);

  // A reveal pass writes the approved revealed fields at once and lists the
  // other new fields in the result.
  useEffect(() => {
    if (stage !== "review" || !revealReview || !fieldsSnapshot) return;
    setRevealReview(false);
    const unwritten = reviewItems.filter(
      (item) => !item.disabled && !writtenBefore(item, fieldsSnapshot.registry),
    );
    // A saved row is registered; its entry is never written again into the
    // emptied entry area.
    const approved = unwritten.filter(
      (item) =>
        (item.includedByDeveloper ||
          isPreApprovedItem(item, preApprovedScope.current)) &&
        !savedRowKeys.current.has(recordOf(item)?.key ?? ""),
    );
    const approvedIds = new Set(approved.map((item) => item.candidateId));
    const manual = unwritten.filter((item) => {
      const key = preApprovalKeyOf(item);
      return (
        !approvedIds.has(item.candidateId) &&
        !item.hiddenFromReview &&
        key !== undefined &&
        !firstReviewKeys.current.has(key) &&
        !autoWrittenKeys.current.has(key)
      );
    });
    setManualRevealedLabels((labels) => [
      ...new Set([...labels, ...manual.map((item) => item.fieldLabel)]),
    ]);
    if (approved.length === 0) {
      setResults(lastPassResults.current);
      setStage("result");
      return;
    }
    setAutoWrittenLabels((labels) => [
      ...labels,
      ...approved.map((item) => item.fieldLabel),
    ]);
    approved.forEach((item) => {
      const key = preApprovalKeyOf(item);
      if (key) autoWrittenKeys.current.add(key);
    });
    setReviewItems((items) =>
      items.map((item) =>
        approvedIds.has(item.candidateId) ? item : { ...item, selected: false },
      ),
    );
    setStage("writing");
    setAutoExecutePending(true);
  }, [stage, revealReview, reviewItems, fieldsSnapshot]);

  // After the run, the page may reveal approved fields once the user saves a
  // section. The watch presses nothing; only row saves (#370) press a save.
  useEffect(() => {
    const scope = preApprovedScope.current;
    if (
      stage !== "result" ||
      // Nothing is analyzed or written while the result is out of view.
      hidden ||
      !profile ||
      scope.size === 0 ||
      revealWatchRounds.current >= MAX_REVEAL_WATCH_ROUNDS ||
      [...scope].every((key) => autoWrittenKeys.current.has(key))
    )
      return;
    const approvedProfile = JSON.stringify(profile);
    return watchRevealedFields({
      document: pageDocument,
      baseline: fillableControls(pageDocument),
      onReveal: () =>
        void (async () => {
          if (
            !mounted.current ||
            JSON.stringify(await repository.load()) !== approvedProfile
          )
            return;
          revealWatchRounds.current += 1;
          revealPasses.current += 1;
          lastPassResults.current = results;
          setRevealReview(true);
          await analyzeFields(
            profile,
            false,
            completedDriverKeys.current,
            deferredDriverGroups.current,
          );
          setWarnings((current) => [
            ...current,
            "저장 뒤 새 입력칸이 나타나 다시 확인했어요.",
          ]);
        })(),
    });
  }, [stage, hidden]);

  useEffect(() => {
    if (!autoExecutePending) return;
    setAutoExecutePending(false);
    void executeWrites();
  }, [autoExecutePending]);

  useEffect(() => {
    if (!preparationExecutionPending) return;
    setPreparationExecutionPending(false);
    void executePreparation();
  }, [preparationExecutionPending]);

  const visibleRegistry =
    stage === "result" &&
    executionPolicy(pageDocument)?.componentPolicy?.workflow
      .captureDriverResults
      ? (resultRegistry ?? fieldsSnapshot?.registry)
      : fieldsSnapshot?.registry;

  // Red borders stay until the user fills a field, the panel closes or the page changes.
  useEffect(() => () => unfilledPresentation.clear(), [unfilledPresentation]);
  useEffect(() => {
    onResultReady?.(stage === "result");
  }, [stage, onResultReady]);
  const [resultSummary, setResultSummary] = useState<ResultSummary>();
  // Read when the summary changes: a host that re-renders on each record
  // must not be handed the same one again.
  const reportRecord = useRef(onResultRecord);
  useEffect(() => {
    reportRecord.current = onResultRecord;
  });
  useEffect(() => {
    if (stage !== "result" || !resultSummary) return;
    reportRecord.current?.(
      toResultRecord(resultSummary, (id) =>
        visibleRegistry
          ? candidateElements(visibleRegistry, [id])[0]
          : undefined,
      ),
    );
  }, [stage, resultSummary, visibleRegistry]);
  useEffect(() => {
    // Out of view, the page keeps no red borders; they return with the result.
    if (stage !== "result" || !visibleRegistry || hidden) {
      unfilledPresentation.clear();
      return;
    }
    const fieldStateFor = (id: string) =>
      resultFieldState(visibleRegistry, pageDocument, id);
    const model = buildResultModel({
      reviewItems,
      results,
      progress,
      profile,
      wasWritten: (id) => progressTracker.wasWritten(id, visibleRegistry),
      progressIdFor: (id) => progressTracker.progressIdFor(id, visibleRegistry),
      progressStateFor: progressTracker.progressStateFor,
      fieldStateFor,
      savedRowKeys: savedRowKeys.current,
    });
    // On a generic page only fields to check get a red border; the ones with
    // no saved value are listed in gray instead.
    const generic = analysisSummary?.mode === "GENERIC";
    unfilledPresentation.mark(
      visibleRegistry,
      unfilledCandidateIds(
        model,
        (id) => fieldStateFor(id)?.value,
        generic ? { pendingOnly: true } : undefined,
      ),
    );
    if (generic)
      emitResultDiagnostics(model, profileGroups(model, fieldStateFor));
  }, [
    stage,
    results,
    progress,
    visibleRegistry,
    analysisSummary?.mode,
    hidden,
  ]);

  // The required fields are read from the page, so a field the user fills by
  // hand leaves the list only when the page is read again.
  const [, rereadPage] = useReducer((count: number) => count + 1, 0);
  useEffect(() => {
    const read = adapter.emptyRequiredFields;
    if (stage !== "result" || hidden || !read || !profile) return;
    const labels = () =>
      JSON.stringify(read(pageDocument, profile).map(({ label }) => label));
    let shown = labels();
    let timer: ReturnType<typeof setTimeout> | undefined;
    const check = () => {
      timer ??= setTimeout(() => {
        timer = undefined;
        const now = labels();
        if (now === shown) return;
        shown = now;
        rereadPage();
      }, 200);
    };
    // Chosen options and pressed buttons change the page without an input event.
    const observer = new MutationObserver(check);
    observer.observe(pageDocument.body, {
      childList: true,
      subtree: true,
      characterData: true,
      attributes: true,
      attributeFilter: ["aria-pressed", "class", "style"],
    });
    const events = ["input", "change"] as const;
    events.forEach((name) => pageDocument.addEventListener(name, check, true));
    return () => {
      observer.disconnect();
      clearTimeout(timer);
      events.forEach((name) =>
        pageDocument.removeEventListener(name, check, true),
      );
    };
  }, [stage, hidden, pageDocument, profile]);

  return (
    <WorkflowScreens
      progress={progress}
      developerMode={developerMode}
      writeTotal={entryRows.progress?.total ?? writeBatch.total}
      writeDone={entryRows.progress?.done ?? writeBatch.done}
      activity={
        revealReview &&
        analysisSummary?.mode === "GENERIC" &&
        activity !== "address"
          ? "rechecking"
          : activity
      }
      progressStateFor={progressTracker.progressStateFor}
      progressIdFor={(id) =>
        visibleRegistry
          ? progressTracker.progressIdFor(id, visibleRegistry)
          : undefined
      }
      wasWritten={(id) =>
        !!visibleRegistry && progressTracker.wasWritten(id, visibleRegistry)
      }
      fieldStateFor={(id) =>
        resultFieldState(visibleRegistry, pageDocument, id)
      }
      profile={profile}
      optionsFor={(id) => resultFieldOptions(visibleRegistry, id)}
      stage={
        stage === "review" && analysisSummary?.mode === "GENERIC"
          ? "writing"
          : stage
      }
      preparationItems={preparationItems}
      warnings={warnings}
      revealedPreparationKeys={revealedPreparationKeys}
      selectedPreparationKeys={selectedPreparationKeys}
      setRevealedPreparationKeys={setRevealedPreparationKeys}
      setSelectedPreparationKeys={setSelectedPreparationKeys}
      executePreparation={executePreparation}
      reviewItems={reviewItems}
      partial={partial}
      toggleReviewItem={toggleReviewItem}
      executeWrites={executeWrites}
      results={results}
      analysisSummary={analysisSummary}
      addressResult={addressResult}
      adapter={adapter}
      workflowDiagnostics={workflowDiagnostics}
      exceptionTitle={exceptionTitle}
      exceptionKind={startError?.kind ?? "interrupted"}
      exceptionDetail={startError?.detail ?? caughtText}
      onRetry={onRetry}
      unsupportedImageUrl={unsupportedImageUrl}
      writingImageUrl={writingImageUrl}
      unsupportedKind={
        stage === "unsupported"
          ? unsupportedHplaceKind(pageDocument)
          : undefined
      }
      onExit={onExit}
      onRestart={onRestart}
      onResultSummary={setResultSummary}
      exitInToolbar={exitInToolbar}
      currentCategory={entryRows.progress?.section ?? currentCategory}
      entryPlan={entryRows.plan}
      entryReport={entryRows.report}
      emptyRequired={
        stage === "result" && profile
          ? adapter.emptyRequiredFields?.(pageDocument, profile)
          : undefined
      }
      fillEntryRows={fillEntryRows}
      declineEntryRows={entryRows.decline}
      operatedCategories={operatedCategories}
      onLocateSection={(candidateIds, category) =>
        !!visibleRegistry &&
        presentation.showSection(
          visibleRegistry,
          candidateIds,
          category ? [...(operated.get(category) ?? [])] : [],
        )
      }
      onLocate={(candidateId) =>
        !!visibleRegistry && presentation.show(visibleRegistry, candidateId)
      }
      manualRevealedLabels={manualRevealedLabels}
      rowSave={rowSave}
      savedRowKeys={savedRowKeys.current}
      attachments={attachedFiles.map(({ fileName, fieldLabel }) => ({
        fileName,
        fieldLabel,
      }))}
      onLocateAttachments={() => {
        const target = attachedFiles.find(
          ({ element }) => element.isConnected,
        )?.element;
        if (!target) return false;
        const rect = target.getBoundingClientRect();
        const scrollTarget =
          rect.width === 0 && rect.height === 0
            ? (target.parentElement ?? target)
            : target;
        scrollTarget.scrollIntoView({ block: "center" });
        return true;
      }}
      attachmentSection={
        attachmentStore ? (
          <AttachmentSection
            pageDocument={pageDocument}
            store={attachmentStore}
            profile={profile}
            onAttachedChange={setAttachedFiles}
            attachFollowUp={(input) =>
              v1PhotoAttachFollowUp(input) ?? careerlinkPhotoFollowUp(input)
            }
          />
        ) : undefined
      }
    />
  );
}
