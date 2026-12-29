import { describe, expect, it } from "vitest";
import { runKakaoAddress } from "./kakao-executor";
import type { AddressSearch, GenericAddressTargets } from "./types";

const road = "제주특별자치도 제주시 첨단로 242";
const profile = { address: road, postalCode: "63309", detail: "101호" };

/** A form whose postcode and address inputs are disabled, not read-only. */
function setup(disabledBehindDialog?: true) {
  document.body.innerHTML = `<div id="page"><input id="zip" disabled><input id="road" disabled><button type="button">찾기</button><input id="detail"></div><iframe src="https://postcode.map.kakao.com/search"></iframe>`;
  const input = (id: string) =>
    document.querySelector<HTMLInputElement>(`#${id}`)!;
  const button = document.querySelector("button")!;
  let clicks = 0;
  button.addEventListener("click", () => clicks++);
  const targets: GenericAddressTargets = {
    postalCode: input("zip"),
    address: input("road"),
    detail: input("detail"),
    ...(disabledBehindDialog ? { disabledBehindDialog } : {}),
  };
  const run = (expected = profile, written = road) => {
    const search: AddressSearch = async (_expected, maySelect, _signal, on) => {
      if (!(await maySelect())) return false;
      on?.({ address: written, postalCode: "63309" });
      input("zip").value = "63309";
      input("road").value = `${written} (영평동, 합성빌딩)`;
      return true;
    };
    return runKakaoAddress({
      document,
      button,
      expected,
      loadCurrent: async () => expected,
      signal: new AbortController().signal,
      search,
      targets,
    });
  };
  const page = document.querySelector("#page")!;
  /** The open search dialog covers the page; the site may uncover it late. */
  const coverPage = (attribute: string, value: string) =>
    button.addEventListener("click", () => page.setAttribute(attribute, value));
  return { input, run, targets, coverPage, clicks: () => clicks };
}

describe("postcode and address inputs locked by the disabled attribute", () => {
  it.each([
    ["no reference", road],
    ["only the legal district", `${road} (영평동)`],
    ["another reference", `${road} (아라동, 다른빌딩)`],
  ])("writes when the profile address has %s", async (_case, address) => {
    const { input, run, clicks } = setup(true);

    expect((await run({ ...profile, address })).status).toBe("written");
    expect(input("road").value).toBe(`${road} (영평동, 합성빌딩)`);
    expect(input("detail").value).toBe("101호");
    expect(clicks()).toBe(1);
  });

  it("writes while the page stays aria-hidden behind the search dialog", async () => {
    const { input, run, coverPage } = setup(true);
    coverPage("aria-hidden", "true");

    expect((await run()).status).toBe("written");
    expect(input("detail").value).toBe("101호");
  });

  it.each([
    ["hidden", ""],
    ["inert", ""],
    ["style", "display: none"],
    ["style", "visibility: hidden"],
  ])("still stops when the page gets %s='%s'", async (attribute, value) => {
    const { input, run, coverPage } = setup(true);
    coverPage(attribute, value);

    expect((await run()).status).toBe("manual");
    expect(input("road").value).toBe("");
  });

  it("still stops at an aria-hidden page without the opt-in", async () => {
    const { input, run, targets, coverPage } = setup();
    for (const locked of [targets.postalCode!, targets.address]) {
      locked.disabled = false;
      locked.readOnly = true;
    }
    coverPage("aria-hidden", "true");

    expect((await run()).status).toBe("manual");
    expect(input("road").value).toBe("");
  });

  it("still refuses disabled inputs unless the caller names that lock", async () => {
    const { run, clicks } = setup();

    expect((await run()).status).toBe("manual");
    expect(clicks()).toBe(0);
  });

  it.each([
    ["the address is not disabled", "road", false],
    ["the detail is disabled", "detail", true],
  ])("refuses when %s", async (_case, id, disabled) => {
    const { input, run, clicks } = setup(true);
    input(id).disabled = disabled;

    expect((await run()).status).toBe("manual");
    expect(clicks()).toBe(0);
  });

  it("leaves a mismatched result on the page and says it was not undone", async () => {
    const { input, run } = setup(true);
    const other = "제주특별자치도 제주시 첨단로 300";
    const result = await run(profile, other);

    expect(result).toEqual({
      status: "manual",
      reason:
        "사이트 주소 결과가 프로필과 달라 되돌리지 못했습니다. 직접 확인해 주세요.",
    });
    expect(input("road").value).toBe(`${other} (영평동, 합성빌딩)`);
    expect(input("detail").value).toBe("");
  });
});
