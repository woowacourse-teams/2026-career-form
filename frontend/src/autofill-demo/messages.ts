export const OPEN_AUTOFILL_OVERLAY_MESSAGE = {
  type: "career-form:open-autofill-overlay",
} as const;

export const OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE = {
  type: "career-form:open-in-page-profile-panel",
} as const;

/** Toolbar icon and panel shortcut: open the in-page panel, or close it if open. */
export const TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE = {
  type: "career-form:toggle-in-page-profile-panel",
} as const;

export const OPEN_OPTIONS_PAGE_MESSAGE = {
  type: "career-form:open-options-page",
} as const;

export const OPEN_SIDE_PANEL_MESSAGE = {
  type: "career-form:open-side-panel",
} as const;

export function isOpenAutofillOverlayMessage(
  message: unknown,
): message is typeof OPEN_AUTOFILL_OVERLAY_MESSAGE {
  if (typeof message !== "object" || message === null) return false;
  return (
    "type" in message && message.type === OPEN_AUTOFILL_OVERLAY_MESSAGE.type
  );
}

export function isOpenInPageProfilePanelMessage(
  message: unknown,
): message is typeof OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE {
  return (
    typeof message === "object" &&
    message !== null &&
    "type" in message &&
    message.type === OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE.type
  );
}

export function isToggleInPageProfilePanelMessage(
  message: unknown,
): message is typeof TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE {
  return (
    typeof message === "object" &&
    message !== null &&
    "type" in message &&
    message.type === TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE.type
  );
}

export function isOpenOptionsPageMessage(
  message: unknown,
): message is typeof OPEN_OPTIONS_PAGE_MESSAGE {
  return (
    typeof message === "object" &&
    message !== null &&
    "type" in message &&
    message.type === OPEN_OPTIONS_PAGE_MESSAGE.type
  );
}

export function isOpenSidePanelMessage(
  message: unknown,
): message is typeof OPEN_SIDE_PANEL_MESSAGE {
  if (typeof message !== "object" || message === null) return false;
  return "type" in message && message.type === OPEN_SIDE_PANEL_MESSAGE.type;
}

export type PanelCommand = "open" | "toggle" | "autofill";

const PANEL_MESSAGES = {
  open: OPEN_IN_PAGE_PROFILE_PANEL_MESSAGE,
  toggle: TOGGLE_IN_PAGE_PROFILE_PANEL_MESSAGE,
  autofill: OPEN_AUTOFILL_OVERLAY_MESSAGE,
} as const;

export function panelCommandOf(message: unknown): PanelCommand | undefined {
  if (isOpenAutofillOverlayMessage(message)) return "autofill";
  if (isOpenInPageProfilePanelMessage(message)) return "open";
  if (isToggleInPageProfilePanelMessage(message)) return "toggle";
  return undefined;
}

/** A panel message the top frame handles even while a frame holds the application. */
export function topFramePanelMessage(command: PanelCommand) {
  return { ...PANEL_MESSAGES[command], topFrame: true } as const;
}

export function isTopFramePanelMessage(message: unknown): boolean {
  return (
    typeof message === "object" &&
    message !== null &&
    "topFrame" in message &&
    message.topFrame === true
  );
}

/** The selected frame handed its launcher back: the top frame shows its own. */
export const TOP_FRAME_LAUNCHER_MESSAGE = {
  type: "career-form:show-top-frame-launcher",
} as const;

export function isTopFrameLauncherMessage(
  message: unknown,
): message is typeof TOP_FRAME_LAUNCHER_MESSAGE {
  return (
    typeof message === "object" &&
    message !== null &&
    "type" in message &&
    message.type === TOP_FRAME_LAUNCHER_MESSAGE.type
  );
}

const FRAME_DECLINED_PANEL_COMMAND_TYPE =
  "career-form:frame-declined-panel-command";

export type DeclinedCommand = PanelCommand | "launcher";

/** Sent by the selected frame when a company adapter, not the frame, must handle the page. */
export function frameDeclinedPanelCommand(command: DeclinedCommand) {
  return { type: FRAME_DECLINED_PANEL_COMMAND_TYPE, command } as const;
}

export function isFrameDeclinedPanelCommand(
  message: unknown,
): message is ReturnType<typeof frameDeclinedPanelCommand> {
  return (
    typeof message === "object" &&
    message !== null &&
    "type" in message &&
    message.type === FRAME_DECLINED_PANEL_COMMAND_TYPE &&
    "command" in message &&
    typeof message.command === "string" &&
    (message.command === "launcher" ||
      Object.hasOwn(PANEL_MESSAGES, message.command))
  );
}
