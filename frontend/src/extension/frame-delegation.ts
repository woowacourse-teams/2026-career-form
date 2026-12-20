// Panel commands travel between the top window's content script and the one
// running in the application frame. Both run in same-origin documents, so
// every message is bound to the page origin and to the expected window.

export const FRAME_DELEGATION_CHANNEL = "career-form/frame-delegation";

const DELEGATED_COMMANDS = ["open", "toggle", "autofill", "launcher"] as const;
export type DelegatedCommand = (typeof DELEGATED_COMMANDS)[number];

type DelegationMessage =
  | { type: "command"; id: string; command: DelegatedCommand }
  | { type: "ack"; id: string; accepted: boolean }
  | { type: "panel-state"; open: boolean };

type AutofillFrame = HTMLIFrameElement | HTMLFrameElement;

function delegationMessage(data: unknown): DelegationMessage | undefined {
  if (!data || typeof data !== "object") return undefined;
  const message = data as Record<string, unknown>;
  if (message.channel !== FRAME_DELEGATION_CHANNEL) return undefined;
  if (
    message.type === "command" &&
    typeof message.id === "string" &&
    DELEGATED_COMMANDS.includes(message.command as DelegatedCommand)
  )
    return message as DelegationMessage;
  if (
    message.type === "ack" &&
    typeof message.id === "string" &&
    typeof message.accepted === "boolean"
  )
    return message as DelegationMessage;
  if (message.type === "panel-state" && typeof message.open === "boolean")
    return message as DelegationMessage;
  return undefined;
}

function post(target: Window, message: DelegationMessage): void {
  target.postMessage(
    { channel: FRAME_DELEGATION_CHANNEL, ...message },
    location.origin,
  );
}

let lastCommandId = 0;
// crypto.randomUUID is unavailable on plain-http pages.
const nextCommandId = () =>
  `${++lastCommandId}-${Math.random().toString(36).slice(2)}`;

export function isSubFrame(): boolean {
  return window !== window.top;
}

/** The frame's answer, or `undefined` when no content script answered in time. */
function requestFrame(
  frame: AutofillFrame,
  command: DelegatedCommand,
  timeoutMs: number,
): Promise<boolean | undefined> {
  const target = frame.contentWindow;
  if (!target) return Promise.resolve(undefined);
  const id = nextCommandId();
  return new Promise((resolve) => {
    const finish = (accepted: boolean | undefined) => {
      clearTimeout(timer);
      window.removeEventListener("message", receiveAck);
      resolve(accepted);
    };
    const receiveAck = (event: MessageEvent) => {
      if (event.source !== target || event.origin !== location.origin) return;
      const message = delegationMessage(event.data);
      if (message?.type === "ack" && message.id === id)
        finish(message.accepted);
    };
    const timer = setTimeout(() => finish(undefined), timeoutMs);
    window.addEventListener("message", receiveAck);
    post(target, { type: "command", id, command });
  });
}

/** True only when the frame's content script accepted the command. */
export async function delegateToFrame(
  frame: AutofillFrame,
  command: DelegatedCommand,
  timeoutMs = 500,
): Promise<boolean> {
  return (await requestFrame(frame, command, timeoutMs)) === true;
}

/**
 * Like delegateToFrame, but keeps asking a silent frame: after a frame
 * `load`, its content script starts only once the document is idle.
 */
export async function delegateWhenReady(
  frame: AutofillFrame,
  command: DelegatedCommand,
  attempts = 6,
): Promise<boolean> {
  for (let attempt = 0; attempt < attempts; attempt++) {
    const accepted = await requestFrame(frame, command, 500);
    if (accepted !== undefined) return accepted;
  }
  return false;
}

/** Sub frame side: run commands from the top window and acknowledge them. */
export function listenForDelegation(
  handle: (command: DelegatedCommand) => boolean | Promise<boolean>,
): () => void {
  const receiveCommand = async (event: MessageEvent) => {
    const top = window.top;
    if (!top || event.source !== top || event.origin !== location.origin)
      return;
    const message = delegationMessage(event.data);
    if (message?.type !== "command") return;
    const accepted = await handle(message.command);
    post(top, { type: "ack", id: message.id, accepted });
  };
  window.addEventListener("message", receiveCommand);
  return () => window.removeEventListener("message", receiveCommand);
}

/** Sub frame side: tell the top window whether the delegated panel is open. */
export function reportPanelState(open: boolean): void {
  if (window.top) post(window.top, { type: "panel-state", open });
}

/** Top window side: panel states reported by same-origin frames. */
export function listenForPanelState(
  onState: (source: MessageEventSource, open: boolean) => void,
): () => void {
  const receiveState = (event: MessageEvent) => {
    if (!event.source || event.origin !== location.origin) return;
    const message = delegationMessage(event.data);
    if (message?.type === "panel-state") onState(event.source, message.open);
  };
  window.addEventListener("message", receiveState);
  return () => window.removeEventListener("message", receiveState);
}
