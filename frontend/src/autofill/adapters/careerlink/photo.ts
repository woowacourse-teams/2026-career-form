import { UNVERIFIED_ATTACH_REASON } from "../../attachments/attach-file";
import type { AttachmentFieldHint } from "../../attachments/file-fields";
import { isDisplayed } from "../../dom/write-target";
import { waitFor } from "../hplace/v1-basic-write";
import { isCareerlinkDocument } from "./fingerprint";

export const photoBlockId = "center-PHOTO";
/** 파일을 고르면 화면이 바로 서버에 올리고, 받아들여지면 그림을 보여 준다. */
const uploadMs = 15_000;

/** 올라간 사진. 거절된 파일은 입력에 남을 수 있어 그림만 믿는다. */
export const hasPhoto = (block: Element) => block.querySelector("img") !== null;

const photoBlock = (input: HTMLInputElement) =>
  input.name === "PHOTO" && isCareerlinkDocument(input.ownerDocument)
    ? input.closest(`#${photoBlockId}`)
    : null;

/** 입력은 감싼 요소째 숨어 있고 올리는 자리만 보인다. 이미 있는 사진은 바꾸지 않는다. */
export const careerlinkPhotoHint: AttachmentFieldHint = (input) => {
  const block = photoBlock(input);
  return block && isDisplayed(block) && !hasPhoto(block)
    ? { kind: "photo", label: "사진", hidden: true }
    : undefined;
};

/** 확장이 넣었지만 그림이 나타나지 않은 파일. */
const unconfirmed = new WeakMap<HTMLInputElement, File>();

/**
 * 파일을 넣기 직전에 불린다. 거절된 파일이 입력에 남아 있으면 다시 첨부할 수 없으므로, 확장이
 * 넣은 파일이고 사진이 아직 없을 때만 비운다.
 */
export function careerlinkPhotoFollowUp(
  input: HTMLInputElement,
): (() => Promise<string | undefined>) | undefined {
  const block = photoBlock(input);
  if (!block) return undefined;
  const rejected = unconfirmed.get(input);
  if (rejected && input.files?.[0] === rejected && !hasPhoto(block))
    input.value = "";
  const document = input.ownerDocument;
  const url = document.URL;
  return async () => {
    const file = input.files?.[0];
    const shown = await waitFor(
      () => hasPhoto(document.getElementById(photoBlockId) ?? block),
      () => document.URL === url,
      uploadMs,
    );
    if (shown) return undefined;
    if (file) unconfirmed.set(input, file);
    return UNVERIFIED_ATTACH_REASON;
  };
}
