import { runKakaoAddress } from "../../address/kakao-executor";
import type {
  AddressExecutionOptions,
  AddressResult,
  GenericAddressTargets,
} from "../../address/types";
import { waitFor } from "../hplace/v1-basic-write";
import { v1Text } from "../hplace/v1-dialog";
import { dismissDialog, openDialogs } from "./entry-dialog";

/** 창이 닫힌 뒤 화면이 본문을 되돌리는 데 걸리는 시간의 한도. */
const pageReturnMs = 3000;

/** 비어 있는 주소 칸과 찾기 버튼. 우편번호와 주소는 화면이 disabled로 잠가 둔다. */
function emptyAddress(
  document: Document,
): { button: HTMLButtonElement; targets: GenericAddressTargets } | undefined {
  const wrapper = document.getElementById("center-ADR");
  const input = (name: string) =>
    wrapper?.querySelector<HTMLInputElement>(`input[name="${name}"]`);
  const buttons = [...(wrapper?.querySelectorAll("button") ?? [])].filter(
    (button) => v1Text(button) === "찾기",
  );
  const postalCode = input("zip_no");
  const address = input("adr");
  const detail = input("adr_ptc");
  return buttons.length === 1 &&
    postalCode?.value === "" &&
    address?.value === "" &&
    detail
    ? {
        button: buttons[0],
        targets: { postalCode, address, detail, disabledBehindDialog: true },
      }
    : undefined;
}

/**
 * 우편번호 찾기로 주소를 고른다. 결과를 정하지 못해 창이 남으면 닫는다. 창이 열려 있거나
 * 화면이 본문을 아직 가려 두면 다른 칸을 쓸 수 없다. 찾을 것이 없으면 undefined.
 */
export async function searchCareerlinkAddress(
  options: Omit<AddressExecutionOptions, "button" | "targets">,
): Promise<AddressResult | undefined> {
  const { document, expected } = options;
  const located = emptyAddress(document);
  if (
    !located ||
    !expected.address ||
    !expected.postalCode ||
    openDialogs(document).length
  )
    return undefined;
  const result = await runKakaoAddress({ ...options, ...located });
  const search = openDialogs(document).find((dialog) =>
    dialog.querySelector("iframe"),
  );
  if (search) await dismissDialog(search);
  await waitFor(
    () => !located.button.closest('[aria-hidden="true"]'),
    () => !options.signal.aborted,
    pageReturnMs,
  );
  return result;
}
