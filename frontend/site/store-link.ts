import { useSyncExternalStore } from "react";

const STORE_PAGE =
  "https://chromewebstore.google.com/detail/career-form/lneeceajpkjfffibjoajdkfelhoojbam";

/** The campaign parameters the Chrome Web Store reports in its Analytics. */
const CAMPAIGN_KEYS = [
  "utm_source",
  "utm_medium",
  "utm_campaign",
  "utm_content",
  "utm_term",
];

/** The campaign part of an address; every other parameter is dropped. */
export function campaignOf(search: string) {
  const arrived = new URLSearchParams(search);
  const campaign = new URLSearchParams();
  for (const key of CAMPAIGN_KEYS) {
    const value = arrived.get(key);
    if (value) campaign.set(key, value);
  }
  return campaign;
}

/** The store page, credited to the post that brought the visitor here. */
export function storeUrl(search: string) {
  const campaign = campaignOf(search);
  if (!campaign.has("utm_source")) {
    campaign.set("utm_source", "careerform_site");
    campaign.set("utm_medium", "referral");
  }
  return `${STORE_PAGE}?hl=ko&${campaign}`;
}

// The address only changes with a page load, so there is nothing to watch.
const subscribe = () => () => {};

/** Prerendered pages have no visitor yet and start from the site's own link. */
export const useStoreUrl = () =>
  useSyncExternalStore(
    subscribe,
    () => storeUrl(window.location.search),
    () => storeUrl(""),
  );
