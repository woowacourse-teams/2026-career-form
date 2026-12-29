import { createContext, useContext } from "react";

/**
 * Whether a completed section lists its written items. Only the extension
 * panel turns it on; the public demo keeps the summary it always had.
 */
const SectionDetailsContext = createContext(false);

export const SectionDetailsProvider = SectionDetailsContext.Provider;

export function useSectionDetails(): boolean {
  return useContext(SectionDetailsContext);
}
