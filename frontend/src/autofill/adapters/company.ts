import { nativeDocument } from "../policy/native-form-collection";
import {
  nativePolicyRequired,
  executionPolicy,
} from "../workflow/execution-policy";
import { detailControls } from "./hplace/detail";
import { hplaceDocumentKind, isHplaceDocument } from "./hplace/fingerprint";
import { registrationControls } from "./hplace/registration";
import { v1BasicControls } from "./hplace/v1-basic-controls";
import { isV1HistoryPage } from "./hplace/v1-history-controls";
import { isV1ExtraPage } from "./hplace/v1-extra-controls";
import { isLotteDocument } from "./lotte/fingerprint";
import { isCareerlinkDocument } from "./careerlink/fingerprint";
import { isSamsungDocument } from "./samsung/fingerprint";

export type CompanyId =
  | "policy"
  | "generic"
  | "components"
  | "hplace"
  | "lotte"
  | "careerlink"
  | "samsung";

export function resolveCompany(_host: string): CompanyId {
  return "generic";
}

export function isUnsupportedHplace(document: Document): boolean {
  if (nativePolicyRequired(document))
    return (
      !nativeDocument(document) &&
      !registrationControls(document) &&
      !detailControls(document)
    );
  return (
    resolveDocumentCompany(document) === "hplace" &&
    !registrationControls(document) &&
    !detailControls(document) &&
    // v1 resume form steps 1, 2 and 3 only; other v1 screens stay unsupported.
    v1BasicControls(document).length === 0 &&
    // Step 2 starts without cards: its sections and add controls decide.
    !isV1HistoryPage(document) &&
    // Step 3 too: its section headers and in-scope blocks decide (CF-510).
    !isV1ExtraPage(document)
  );
}

/**
 * Why a recognized Hplace page is unsupported, when its application type is
 * known to be outside the MRS2 flow. Informational only: routing still uses
 * isUnsupportedHplace.
 */
export function unsupportedHplaceKind(
  document: Document,
): "v1" | "builder" | undefined {
  if (!isUnsupportedHplace(document)) return undefined;
  const kind = hplaceDocumentKind(document);
  return kind === "v1" || kind === "builder" ? kind : undefined;
}

const hplaceDocuments = new WeakMap<Document, { url: string; host: string }>();

export function resolveDocumentCompany(document: Document): CompanyId {
  if (executionPolicy(document)?.browserPolicy) return "policy";
  if (executionPolicy(document)?.componentPolicy) return "components";
  if (nativePolicyRequired(document)) return "hplace";
  if (isLotteDocument(document)) return "lotte";
  if (isCareerlinkDocument(document)) return "careerlink";
  if (isSamsungDocument(document)) return "samsung";
  const identity = { url: document.URL, host: document.location?.host ?? "" };
  if (isHplaceDocument(document)) {
    hplaceDocuments.set(document, identity);
    return "hplace";
  }
  const established = hplaceDocuments.get(document);
  if (established?.url === identity.url && established.host === identity.host)
    return "hplace";
  hplaceDocuments.delete(document);
  return "generic";
}

/** Companies whose own module runs only on the server's ADAPTER answer. */
const adapterOnlyCompanies: ReadonlySet<CompanyId> = new Set([
  "hplace",
  "lotte",
  "careerlink",
  "samsung",
]);

export function requiresAdapterAnswer(document: Document): boolean {
  return adapterOnlyCompanies.has(resolveDocumentCompany(document));
}
