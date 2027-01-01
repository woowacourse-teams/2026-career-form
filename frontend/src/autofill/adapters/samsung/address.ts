import {
  addressWithoutRoadReference,
  type AddressIdentity,
} from "../../address/match";
import { writtenAddressMatchesProfile } from "../../address/profile-address-check";
import { waitFor } from "../hplace/v1-basic-write";
import { setNativeValue } from "../lotte/text";

/** 주소 검색은 외부 주소 서비스를 부른다. */
const searchMs = 8000;
/** 사이트는 응답이 온 뒤 1초 동안 가림막을 둔다. 그동안은 검색을 정리하지 않는다. */
const loadingMs = 3000;

interface AddressInputs {
  postalCode: HTMLInputElement;
  address: HTMLInputElement;
  results: HTMLElement;
}

function addressInputs(document: Document): AddressInputs | undefined {
  const postalCode = document.getElementById("zipcd1");
  const address = document.getElementById("addr1");
  const results = document.getElementById("addressWrap");
  const domestic = document.getElementById("locale1");
  return postalCode instanceof HTMLInputElement &&
    address instanceof HTMLInputElement &&
    results &&
    domestic instanceof HTMLInputElement &&
    domestic.checked
    ? { postalCode, address, results }
    : undefined;
}

/** 화면의 우편번호와 주소가 프로필과 같은지. */
export function showsSamsungAddress(
  document: Document,
  expected: AddressIdentity,
): boolean {
  const inputs = addressInputs(document);
  return (
    !!inputs &&
    writtenAddressMatchesProfile(
      { postalCode: inputs.postalCode.value, address: inputs.address.value },
      expected,
    )
  );
}

/**
 * 주소 칸에 검색어를 넣어 나온 목록에서 우편번호와 도로명주소가 모두 같은 것이 하나일 때만
 * 고른다. 우편번호는 사이트가 채운다. 고르지 못하면 사이트가 포커스를 잃었을 때처럼 검색어를
 * 지우게 한다. 남은 검색어는 고른 주소처럼 보인다.
 */
export async function searchSamsungAddress(
  document: Document,
  expected: AddressIdentity,
  current: () => boolean,
): Promise<boolean> {
  const inputs = addressInputs(document);
  if (!inputs || inputs.address.disabled || inputs.address.value) return false;
  const { address, results } = inputs;
  const previous = results.firstElementChild;
  setNativeValue(address, addressWithoutRoadReference(expected.address));
  for (const type of ["input", "change"])
    address.dispatchEvent(new Event(type, { bubbles: true }));
  const answered = await waitFor(
    () => !!results.firstElementChild && results.firstElementChild !== previous,
    current,
    searchMs,
  );
  const matches = answered
    ? [
        ...results.querySelectorAll<HTMLButtonElement>("button[data-zip]"),
      ].filter(({ dataset }) =>
        writtenAddressMatchesProfile(
          { postalCode: dataset.zip ?? "", address: dataset.value ?? "" },
          expected,
        ),
      )
    : [];
  if (matches.length === 1) {
    matches[0].click();
    if (await waitFor(() => showsSamsungAddress(document, expected), current))
      return true;
  }
  const loading = document.getElementById("loading");
  await waitFor(
    () => !loading || loading.style.display === "none",
    () => true,
    loadingMs,
  );
  // 사이트의 jQuery는 blur를 받아 focusout을 흉내 낸다.
  results.dispatchEvent(new FocusEvent("blur"));
  return false;
}
