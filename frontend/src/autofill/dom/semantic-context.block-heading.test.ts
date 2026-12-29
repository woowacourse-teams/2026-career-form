import { afterEach, describe, expect, it } from "vitest";

import { collectSemanticContext } from "./semantic-context";

function headingsOf(selector: string): string[] {
  const element = document.querySelector<HTMLElement>(selector)!;
  return (collectSemanticContext(element, null, { generic: true }).labels ?? [])
    .filter((label) => label.source === "section-heading")
    .map((label) => label.text);
}

/** One stage block: its heading above a table whose rows hold the fields. */
function block(title: string, period = "기간") {
  return `<div><h4>${title}</h4><div><table><tbody>
    <tr><th><label for="school">학교명</label></th><td><input id="school" /></td></tr>
    <tr><th>기간</th><td><fieldset><legend>${period}</legend>
      <label for="start">입학</label><input id="start" type="month" />
    </fieldset></td>
    <th><label for="status">졸업구분</label></th><td><select id="status"><option>졸업</option></select></td></tr>
  </tbody></table></div></div>`;
}

describe("enclosing block heading in the generic context", () => {
  afterEach(() => {
    document.body.innerHTML = "";
    document.title = "";
  });

  it("adds the block heading after the nearest heading", () => {
    document.body.innerHTML = block("고등학교");

    expect(headingsOf("#start")).toEqual(["기간", "고등학교"]);
  });

  it("gives row fields without a nearest heading their block heading", () => {
    document.body.innerHTML = block("고등학교");

    expect(headingsOf("#school")).toEqual(["고등학교"]);
    expect(headingsOf("#status")).toEqual(["고등학교"]);
  });

  it("tells same-shaped fields of two blocks apart", () => {
    document.body.innerHTML = `<section><h3>학력</h3>${block("전문대학")}</section>`;
    const first = headingsOf("#start");
    document.body.innerHTML = `<section><h3>학력</h3>${block("대학교")}</section>`;

    expect(first).toEqual(["기간", "전문대학"]);
    expect(headingsOf("#start")).toEqual(["기간", "대학교"]);
  });

  it("never adds the page title as a block heading", () => {
    document.title = "합성 공고 | 합성 회사";
    document.body.innerHTML = block("합성 공고");

    expect(headingsOf("#start")).toEqual(["기간"]);
    expect(headingsOf("#school")).toEqual([]);
  });

  it("adds a block heading equal to the nearest one only once", () => {
    document.body.innerHTML = block("기간");

    expect(headingsOf("#start")).toEqual(["기간"]);
  });

  it("adds nothing when no heading encloses the row", () => {
    document.body.innerHTML = `<table><tbody><tr><th>기간</th><td><fieldset><legend>기간</legend>
      <label for="start">입학</label><input id="start" type="month" />
    </fieldset></td></tr></tbody></table>`;

    expect(headingsOf("#start")).toEqual(["기간"]);
  });

  it("leaves the static-adapter context path unchanged", () => {
    document.body.innerHTML = block("고등학교");
    const element = document.querySelector<HTMLElement>("#start")!;

    expect(
      (collectSemanticContext(element, null).labels ?? [])
        .filter((label) => label.source === "section-heading")
        .map((label) => label.text),
    ).toEqual(["기간"]);
  });
});
