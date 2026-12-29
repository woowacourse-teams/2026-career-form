import {
  TOP_FRAME_LAUNCHER_MESSAGE,
  isFrameDeclinedPanelCommand,
  topFramePanelMessage,
} from "../autofill-demo/messages";
import { isSameOriginSubFrame } from "../autofill/policy/sender-origin";

interface TabsApi {
  sendMessage(
    tabId: number,
    message: unknown,
    options: { frameId: number },
  ): Promise<unknown>;
}

interface Sender {
  id?: string;
  origin?: string;
  frameId?: number;
  tab?: { id?: number; url?: string };
}

/**
 * Background side: the selected frame declined a panel request because a
 * company adapter handles its page, so the top frame of that tab takes it.
 */
export function createFrameDeclinedPanelHandler(
  tabs: TabsApi,
  extensionId: string,
) {
  return (message: unknown, sender: Sender): Promise<unknown> | undefined => {
    if (!isFrameDeclinedPanelCommand(message)) return undefined;
    const tabId = sender.tab?.id;
    if (
      sender.id !== extensionId ||
      tabId === undefined ||
      !isSameOriginSubFrame(sender)
    )
      return Promise.resolve(null);
    const forwarded =
      message.command === "launcher"
        ? TOP_FRAME_LAUNCHER_MESSAGE
        : topFramePanelMessage(message.command);
    return tabs.sendMessage(tabId, forwarded, { frameId: 0 });
  };
}
