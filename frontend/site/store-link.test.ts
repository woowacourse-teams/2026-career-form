import { describe, expect, it } from "vitest";
import { storeUrl } from "./store-link";

const params = (search: string) =>
  Object.fromEntries(new URL(storeUrl(search)).searchParams);

describe("storeUrl", () => {
  it("keeps every campaign value the visitor arrived with", () => {
    expect(
      params(
        "?utm_source=threads&utm_medium=social&utm_campaign=12%EC%9B%94&utm_content=a&utm_term=b",
      ),
    ).toEqual({
      hl: "ko",
      utm_source: "threads",
      utm_medium: "social",
      utm_campaign: "12월",
      utm_content: "a",
      utm_term: "b",
    });
  });

  it("names the site as the source when the visitor brought none", () => {
    expect(params("")).toEqual({
      hl: "ko",
      utm_source: "careerform_site",
      utm_medium: "referral",
    });
  });

  it("passes nothing but campaign values to the store", () => {
    expect(params("?utm_source=threads&fbclid=x&email=y&utm_term=")).toEqual({
      hl: "ko",
      utm_source: "threads",
    });
  });
});
