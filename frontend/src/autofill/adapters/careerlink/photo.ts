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

export function careerlinkPhotoFollowUp(
  input: HTMLInputElement,
): (() => Promise<string | undefined>) | undefined {
  const block = photoBlock(input);
  if (!block) return undefined;
  const document = input.ownerDocument;
  const url = document.URL;
  return async () =>
    (await waitFor(
      () => hasPhoto(document.getElementById(photoBlockId) ?? block),
      () => document.URL === url,
      uploadMs,
    ))
      ? undefined
      : UNVERIFIED_ATTACH_REASON;
}
