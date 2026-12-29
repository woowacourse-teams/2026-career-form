/** Arrow into a tray (import) or out of it (export), for the file buttons. */
export function TransferIcon({ kind }: { kind: "import" | "export" }) {
  return (
    <svg
      width="16"
      height="16"
      viewBox="0 0 16 16"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.6"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d="M2.5 10.5v2a1 1 0 0 0 1 1h9a1 1 0 0 0 1-1v-2" />
      {kind === "import" ? (
        <path d="M8 2.5v7.5M5 7l3 3 3-3" />
      ) : (
        <path d="M8 10V2.5M5 5.5l3-3 3 3" />
      )}
    </svg>
  );
}
