import { useEffect, useState } from "react";

/**
 * The key that opens and closes the in-page panel: the assigned key, "" when
 * none is assigned, undefined while unknown or when it cannot be read.
 */
export function usePanelShortcut(
  read?: () => Promise<string | undefined>,
): string | undefined {
  const [shortcut, setShortcut] = useState<string>();
  useEffect(() => {
    if (!read) return;
    let active = true;
    read()
      .then((value) => {
        if (active) setShortcut(typeof value === "string" ? value : undefined);
      })
      .catch(() => {
        // An unreadable shortcut only leaves the plain tooltip.
      });
    return () => {
      active = false;
    };
  }, [read]);
  return shortcut;
}

/** Tooltip of the close button, which also teaches the shortcut. */
export function closeLabel(shortcut: string | undefined): string {
  if (shortcut === undefined) return "닫기";
  // Content scripts cannot open chrome:// pages, so the address is text.
  return shortcut
    ? `닫기 · ${shortcut}로 열고 닫을 수 있어요`
    : "닫기 · 단축키 없음: chrome://extensions/shortcuts";
}
