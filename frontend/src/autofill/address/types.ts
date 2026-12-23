import type { AddressIdentity } from "./match";
export interface AddressValue extends AddressIdentity {
  detail: string;
}
// Reports the first selected result so callers verify the site callback against it.
export type AddressSearch = (
  expected: AddressIdentity,
  maySelect: () => Promise<boolean>,
  signal: AbortSignal,
  onSelected?: (selected: AddressIdentity) => void,
) => Promise<boolean>;
/** Generic pages without an address policy pass the resolved controls themselves. */
export interface GenericAddressTargets {
  postalCode?: HTMLInputElement;
  address: HTMLInputElement;
  /** Absent when the form has no detail-address field at all. */
  detail?: HTMLInputElement;
  /**
   * The site disables the postcode and address instead of making them
   * read-only, and covers the page with aria-hidden while its search is open.
   */
  disabledBehindDialog?: true;
}
export interface AddressExecutionOptions {
  document: Document;
  button: Element;
  expected: AddressValue;
  loadCurrent: () => Promise<AddressValue>;
  signal: AbortSignal;
  search: AddressSearch;
  targets?: GenericAddressTargets;
}
export interface AddressResult {
  status: "written" | "manual";
  reason: string;
}
