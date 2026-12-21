import { fixturePolicy } from "../../test/fixtures/execution-policy";
import { installExecutionPolicy } from "../workflow/execution-policy";
import { beforeEach, describe, expect, it } from "vitest";

import {
  collectFieldsSnapshot,
  collectPreparationSnapshot,
  hasVisibleFormControl,
} from "./collect";

describe("application form DOM collection", () => {
  beforeEach(() => {
    setPageUrl("http://localhost:3000/apply/123?token=private#contact");
    document.title = "지원서";
    document.body.innerHTML = "";
  });

  function setPageUrl(url: string): void {
    (
      globalThis as unknown as {
        jsdom: { reconfigure(options: { url: string }): void };
      }
    ).jsdom.reconfigure({ url });
    const host = new URL(url).hostname;
    installExecutionPolicy(
      document,
      host === "talent.hyundai.com"
        ? fixturePolicy("hyundai")
        : host === "www.skcareers.com"
          ? fixturePolicy("sk")
          : undefined,
    );
  }

  it("separates action and field snapshots without serializing private values", () => {
    document.body.innerHTML = `
      <fieldset>
        <legend>연락처</legend>
        <label for="email">이메일</label>
        <input id="email" name="email" value="private@example.test" />
        <button type="button">저장</button>
        <button type="button">항목 추가</button>
      </fieldset>
    `;

    const fields = collectFieldsSnapshot(document);
    const preparation = collectPreparationSnapshot(document);
    const serializedFields = JSON.stringify(fields.request);

    expect(serializedFields).not.toContain("private@example.test");
    expect(serializedFields).not.toContain("token=private");
    expect(serializedFields).not.toContain("#contact");
    expect(fields.request.site).toEqual({
      host: "localhost:3000",
      pathPattern: "/apply/*",
    });
    expect(fields.request.sections[0]?.fields).toHaveLength(1);
    expect(preparation.request.sections[0]?.actionCandidates).toHaveLength(1);
    expect(
      preparation.request.sections[0]?.actionCandidates[0]?.displayName,
    ).toBe("항목 추가");
    expect(JSON.stringify(preparation.request)).not.toContain("email");
  });

  it("does not apply Hyundai repeated-row boundaries on a generic host", () => {
    setPageUrl("https://careers.example.test/apply");
    document.body.innerHTML = `
      <article class="field-form-apply">
        <div class="field-content"><input id="first" /></div>
        <div class="field-content"><input id="second" /></div>
      </article>
    `;

    const section = collectFieldsSnapshot(document).request.sections[0]!;

    expect(section.fields.map(({ domId }) => domId)).toEqual([
      "first",
      "second",
    ]);
    expect(section.items).toBeUndefined();
  });

  it("keeps Hyundai repeated rows and add-action identities separate", () => {
    setPageUrl("https://talent.hyundai.com/apply/applyWrite.hc");
    document.body.innerHTML = `
      <article id="education" class="field-form-apply">
        <div class="field-content"><input id="school" /></div>
        <button class="btn-group-add" type="button">추가</button>
      </article>
      <article id="career" class="field-form-apply">
        <div class="field-content"><input id="company" /></div>
        <button class="btn-group-add" type="button">추가</button>
      </article>
    `;

    const fields = collectFieldsSnapshot(document).request.sections;
    const actions = collectPreparationSnapshot(document).request.sections;

    expect(fields.map((section) => section.items?.length)).toEqual([1, 1]);
    expect(
      actions.flatMap(({ actionCandidates }) =>
        actionCandidates.map(({ domId }) => domId),
      ),
    ).toEqual(["hyundai:add:education", "hyundai:add:career"]);
  });

  it.each([
    ["https://talent.hyundai.com/apply/applyWrite.hc", ["position"]],
    ["https://careers.example.test/apply", []],
  ] as const)(
    "collects input-button fields only for the owning company: %s",
    (url, expectedDomIds) => {
      setPageUrl(url);
      document.body.innerHTML = `<input id="position" type="button" value="비공개 값" />`;

      const fields = collectFieldsSnapshot(document).request.sections.flatMap(
        (section) => section.fields,
      );

      expect(fields.map(({ domId }) => domId)).toEqual(expectedDomIds);
      expect(JSON.stringify(fields)).not.toContain("비공개 값");
    },
  );

  it.each([
    ["https://www.skcareers.com/apply", 1],
    ["https://careers.example.test/apply", 1],
  ] as const)(
    "uses the selected company's hidden repeatable-row policy: %s",
    (url, expectedCount) => {
      setPageUrl(url);
      document.body.innerHTML = `
        <div role="group" class="apply-form-box">
          <div class="educationUniv-item">
            <input name="eduMajorSub" /><input name="eduGraduationDate" />
          </div>
          <div class="educationUniv-item" hidden>
            <input name="eduMajorSub" /><input name="eduGraduationDate" />
          </div>
        </div>
      `;

      const collected = collectFieldsSnapshot(document);
      const visibleCandidate =
        collected.request.sections[0]!.items![0]!.fields[0]!;

      expect(
        collected.registry.fieldItemCount(visibleCandidate.candidateId),
      ).toBe(expectedCount);
    },
  );

  it("preserves generic repeated-row visibility semantics on Hyundai's generic fallback", () => {
    setPageUrl("https://talent.hyundai.com/apply/applyWrite.hc");
    document.body.innerHTML = `
      <div role="group" class="apply-form-box">
        <div class="educationUniv-item"><input name="eduMajorSub" /></div>
        <div class="educationUniv-item" hidden><input name="eduMajorSub" /></div>
      </div>
    `;

    const collected = collectFieldsSnapshot(document);
    const visibleCandidate =
      collected.request.sections[0]!.items![0]!.fields[0]!;

    expect(
      collected.registry.fieldItemCount(visibleCandidate.candidateId),
    ).toBe(2);
  });

  it("collects a same-name radio group as one candidate with display-only options", () => {
    document.body.innerHTML = `
      <fieldset>
        <legend>개인 정보</legend>
        <label><input type="radio" name="gender" value="internal-m" checked /> 남성</label>
        <label><input type="radio" name="gender" value="internal-f" /> 여성</label>
      </fieldset>
    `;

    const collected = collectFieldsSnapshot(document);
    const candidate = collected.request.sections[0]?.fields[0];

    expect(collected.request.sections[0]?.fields).toHaveLength(1);
    expect(candidate).toMatchObject({ control: "radio", domName: "gender" });
    expect(candidate?.options).toEqual([
      { optionId: expect.any(String), displayName: "남성" },
      { optionId: expect.any(String), displayName: "여성" },
    ]);
    expect(JSON.stringify(collected.request)).not.toContain("internal-m");
    expect(JSON.stringify(collected.request)).not.toContain("checked");
  });

  it("marks only an empty-value select option as a placeholder on the generic path", () => {
    setPageUrl("https://careers.example.test/apply");
    document.body.innerHTML = `
      <label for="status">여부</label>
      <select id="status">
        <option value="">선택</option>
        <option value="internal-y">해당</option>
        <option value="internal-n">비해당</option>
      </select>
    `;

    const collected = collectFieldsSnapshot(document);
    const candidate = collected.request.sections[0]?.fields[0];

    expect(candidate?.options).toEqual([
      { optionId: expect.any(String), displayName: "선택", placeholder: true },
      { optionId: expect.any(String), displayName: "해당" },
      { optionId: expect.any(String), displayName: "비해당" },
    ]);
    expect(JSON.stringify(collected.request)).not.toContain("internal-y");
  });

  it("preserves repeated certification row boundaries and local indexes", () => {
    document.body.innerHTML = `
      <div role="group" class="apply-form-box">
        <h3>자격/면허</h3>
        <div class="form-body">
          <div class="form-item-group cert-Item">
            <label for="field-67">자격증명</label>
            <input id="field-67" name="certificateName" />
            <label for="field-68">발급기관</label>
            <input id="field-68" name="certificateIssuer" />
          </div>
          <div class="form-item-group cert-Item">
            <label for="field-71">자격증명</label>
            <input id="field-71" name="certificateName" />
            <label for="field-72">발급기관</label>
            <input id="field-72" name="certificateIssuer" />
          </div>
        </div>
      </div>
    `;

    const collected = collectFieldsSnapshot(document);
    const section = collected.request.sections[0]!;

    expect(section.fields).toEqual([]);
    expect(section.items).toHaveLength(2);
    expect(
      section.items?.map((item) => item.fields.map(({ domId }) => domId)),
    ).toEqual([
      ["field-67", "field-68"],
      ["field-71", "field-72"],
    ]);

    const firstCandidateId = section.items![0]!.fields[0]!.candidateId;
    const secondCandidateId = section.items![1]!.fields[0]!.candidateId;
    expect(collected.registry.lookupField(firstCandidateId)).toMatchObject({
      status: "ready",
      handle: { itemId: expect.any(String), itemIndex: 0 },
    });
    expect(collected.registry.lookupField(secondCandidateId)).toMatchObject({
      status: "ready",
      handle: { itemId: expect.any(String), itemIndex: 1 },
    });
    expect(collected.registry.fieldItemCount(firstCandidateId)).toBe(2);
  });

  it("indexes fixed repeat rows rendered without an add action", () => {
    const row = (n: number) => `
      <tr>
        <td><select name="testKind${n}"><option value="">구분</option></select></td>
        <td><input name="testScore${n}" /></td>
        <td><input name="testDate${n}" /></td>
      </tr>`;
    document.body.innerHTML = `
      <section>
        <h3>어학</h3>
        <table><tbody>${[1, 2, 3, 4].map(row).join("")}</tbody></table>
      </section>
    `;

    const collected = collectFieldsSnapshot(document);
    const scoreIds = collected.request.sections
      .flatMap((section) => section.items ?? [])
      .flatMap((item) => item.fields)
      .filter(({ domName }) => domName?.startsWith("testScore"))
      .map(({ candidateId }) => candidateId);

    expect(scoreIds).toHaveLength(4);
    scoreIds.forEach((candidateId, index) => {
      expect(collected.registry.lookupField(candidateId)).toMatchObject({
        status: "ready",
        handle: { itemId: expect.any(String), itemIndex: index },
      });
      expect(collected.registry.fieldItemCount(candidateId)).toBe(4);
    });
  });

  it("keeps a repeat-row field current while an open modal hides the page behind it", () => {
    const row = (id: string, action: string) =>
      `<div class="r"><select name="eduKind"><option value="">학력구분 선택</option><option value="u">대학</option></select><input id="${id}" name="schoolName" type="text" /><button type="button">${action}</button></div>`;
    document.body.innerHTML = `<div id="root"><section><h3>학력</h3><div id="list">${row("s0", "내용추가")}${row("s1", "삭제")}</div></section></div>`;
    const collected = collectFieldsSnapshot(document);
    const candidate = collected.request.sections
      .flatMap((section) => [
        ...section.fields,
        ...(section.items ?? []).flatMap((item) => item.fields),
      ])
      .find((field) => field.domId === "s1")!;
    expect(collected.registry.lookupField(candidate.candidateId).status).toBe(
      "ready",
    );

    const root = document.querySelector("#root")!;
    root.setAttribute("inert", "");
    root.setAttribute("aria-hidden", "true");
    document.body.insertAdjacentHTML(
      "beforeend",
      '<div role="dialog" aria-modal="true"><input name="query" /></div>',
    );
    expect(
      collected.registry.lookupField(candidate.candidateId).status,
    ).not.toBe("stale");

    document.querySelector("[role='dialog']")!.remove();
    expect(collected.registry.lookupField(candidate.candidateId).status).toBe(
      "stale",
    );
  });

  it("indexes different repeated field groups independently within one section", () => {
    document.body.innerHTML = `
      <div role="group" class="apply-form-box education-root">
        <div class="form-item-group educationhigh-item">
          <input id="high-school" name="highSchoolName" />
          <input name="highSchoolGraduationDate" />
        </div>
        <div class="form-item-group educationUniv-item">
          <input id="university" name="universityName" />
          <input name="universityGraduationDate" />
        </div>
      </div>
    `;

    const collected = collectFieldsSnapshot(document);
    const items = collected.request.sections[0]!.items!;
    const highSchoolCandidateId = items[0]!.fields[0]!.candidateId;
    const universityCandidateId = items[1]!.fields[0]!.candidateId;

    expect(
      [highSchoolCandidateId, universityCandidateId].map((candidateId) =>
        collected.registry.lookupField(candidateId),
      ),
    ).toEqual([
      expect.objectContaining({
        handle: expect.objectContaining({ itemIndex: 0 }),
        status: "ready",
      }),
      expect.objectContaining({
        handle: expect.objectContaining({ itemIndex: 0 }),
        status: "ready",
      }),
    ]);
    expect(collected.registry.fieldItemCount(highSchoolCandidateId)).toBe(1);
    expect(collected.registry.fieldItemCount(universityCandidateId)).toBe(1);
  });

  it("invalidates all repeated candidates when a row disappears after collection", () => {
    document.body.innerHTML = `
      <section>
        <div class="cert-Item"><input id="first" /><input name="issuer" /></div>
        <div class="cert-Item"><input id="middle" /><input name="issuer" /></div>
        <div class="cert-Item"><input id="last" /><input name="issuer" /></div>
      </section>
    `;

    const collected = collectFieldsSnapshot(document);
    const section = collected.request.sections[0]!;
    const lastCandidateId = section.items![2]!.fields[0]!.candidateId;
    document.querySelector("#middle")!.parentElement!.remove();

    expect(collected.registry.lookupField(lastCandidateId).status).toBe(
      "stale",
    );
  });

  it("excludes CSS-hidden template rows from field and item collection", () => {
    document.head.innerHTML = `<style>#TempleteItems { display: none; }</style>`;
    document.body.innerHTML = `
      <div role="group" class="apply-form-box">
        <div class="cert-Item">
          <input id="visible-certificate" /><input name="visible-issuer" />
        </div>
      </div>
      <div id="TempleteItems">
        <div class="cert-Item">
          <input id="template-certificate" /><input name="template-issuer" />
        </div>
      </div>
    `;

    const collected = collectFieldsSnapshot(document);
    const serialized = JSON.stringify(collected.request);

    expect(serialized).toContain("visible-certificate");
    expect(serialized).not.toContain("template-certificate");
    expect(collected.request.sections).toHaveLength(1);
    expect(collected.request.sections[0]?.items).toHaveLength(1);
  });

  it("marks removed or structurally changed live candidates as stale", () => {
    document.body.innerHTML = `<label for="name">이름</label><input id="name" />`;
    const collected = collectFieldsSnapshot(document);
    const candidateId = collected.request.sections[0]!.fields[0]!.candidateId;
    const input = document.querySelector("input")!;

    expect(collected.registry.lookupField(candidateId).status).toBe("ready");
    input.remove();
    expect(collected.registry.lookupField(candidateId).status).toBe("stale");
  });

  it("counts nested repeatable items in a form body without counting inner form items", () => {
    document.body.innerHTML = `
      <div role="group" class="apply-form-box cert-root">
        <div class="form-title"><h3>자격/면허</h3></div>
        <div class="form-body">
          <div class="form-item-group">
            <div class="form-item"><button type="button">자격/면허 추가</button></div>
          </div>
          <div class="form-item-group cert-Item">
            <div class="form-item">
              <input name="cerCertName" /><input name="cerCertSource" />
            </div>
          </div>
        </div>
      </div>
    `;

    const collected = collectPreparationSnapshot(document);
    const action = collected.request.sections
      .flatMap(({ actionCandidates }) => actionCandidates)
      .find(({ displayName }) => displayName === "자격/면허 추가");

    expect(action).toBeDefined();
    expect(collected.countRepeatableGroups(action!.candidateId)).toBe(1);
    expect(collected.request.sections[0]?.items).toBeUndefined();
  });

  it("does not treat upload or delete controls as preparation actions", () => {
    document.body.innerHTML = `
      <section>
        <button type="button">파일 업로드</button>
        <button type="button">삭제</button>
        <button type="button">학점 변환 계산기</button>
        <button type="button">자격/면허 추가</button>
      </section>
    `;

    const collected = collectPreparationSnapshot(document);

    expect(
      collected.request.sections[0]?.actionCandidates.map(
        ({ displayName }) => displayName,
      ),
    ).toEqual(["자격/면허 추가"]);
  });

  it("keeps a root-level preparation action in one unique root section", () => {
    document.body.innerHTML = `<button type="button">자격/면허 추가</button>`;

    const collected = collectPreparationSnapshot(document);

    expect(
      collected.request.sections.map((section) => section.sectionId),
    ).toEqual(["section-root"]);
    expect(collected.request.sections[0]?.actionCandidates).toHaveLength(1);
  });

  it("caps long field metadata at the analysis API limit", () => {
    document.body.innerHTML = `
      <label for="long-select">${"가".repeat(200)}</label>
      <select id="long-select">
        <option>선택</option>
      </select>
    `;

    const collected = collectFieldsSnapshot(document);
    const field = collected.request.sections[0]!.fields[0]!;

    expect(field.displayName).toHaveLength(120);
  });

  it("caps preparation select options to the analysis API contract", () => {
    setPageUrl("https://talent.hyundai.com/apply/applyWrite.hc");
    document.body.innerHTML = `
      <label for="job-role">직무 선택</label>
      <select id="job-role" name="jobRole">
        ${Array.from(
          { length: 129 },
          (_, index) => `<option>${`${index}-`.repeat(61)}</option>`,
        ).join("")}
      </select>
    `;

    const collected = collectPreparationSnapshot(document);
    const action = collected.request.sections[0]!.actionCandidates[0]!;

    expect(action.options).toHaveLength(128);
    expect(action.options?.[0]?.displayName).toHaveLength(120);
  });

  it("counts different repeatable groups independently within one section", () => {
    document.body.innerHTML = `
      <div role="group" class="apply-form-box education-root">
        <div class="form-item-group educationhigh-item">
          <input name="educationHighName" /><input name="educationHighDate" />
        </div>
        <div class="form-item-group educationUniv-item">
          <input name="educationUnivName" /><input name="educationUnivDate" />
        </div>
        <div class="form-item-group educationGrad-item">
          <input name="educationGradName" /><input name="educationGradDate" />
        </div>
        <button class="btnAddEducationHigh" type="button">고등학교 학력 정보 추가</button>
        <button class="btnAddEducationUniv" type="button">대학 학력 정보 추가</button>
        <button class="btnAddEducationGrad" type="button">대학원 학력 정보 추가</button>
      </div>
    `;

    const collected = collectPreparationSnapshot(document);
    const actions = collected.request.sections[0]!.actionCandidates;

    expect(
      actions.map((action) =>
        collected.countRepeatableGroups(action.candidateId),
      ),
    ).toEqual([1, 1, 1]);
  });

  it("excludes hidden repeatable rows from generic-form counts", () => {
    document.body.innerHTML = `
      <div role="group" class="apply-form-box education-root">
        <div class="educationUniv-item">
          <input name="eduMajorSub" /><input name="eduGraduationDate" />
        </div>
        <div class="educationUniv-item" hidden>
          <input name="eduMajorSub" /><input name="eduGraduationDate" />
        </div>
      </div>
    `;

    const collected = collectFieldsSnapshot(document);
    const visibleCandidate =
      collected.request.sections[0]!.items![0]!.fields[0]!;

    expect(visibleCandidate.domName).toBe("eduMajorSub");
    expect(
      collected.registry.fieldItemCount(visibleCandidate.candidateId),
    ).toBe(1);
  });

  it("recognizes an SK template whose row shell remains visible but controls are hidden", () => {
    document.body.innerHTML = `
      <div id="template-row"><input name="eduMajorSub" hidden /></div>
      <div id="entry-row"><input name="eduMajorSub" /></div>
    `;

    expect(
      hasVisibleFormControl(document.querySelector("#template-row")!),
    ).toBe(false);
    expect(hasVisibleFormControl(document.querySelector("#entry-row")!)).toBe(
      true,
    );
  });

  it("does not count a sibling education row for an empty education group", () => {
    document.body.innerHTML = `
      <div role="group" class="apply-form-box education-root">
        <div class="form-item-group educationhigh-item">
          <input name="educationHighName" /><input name="educationHighDate" />
        </div>
        <button class="btnAddEducationHigh" type="button">고등학교 학력 정보 추가</button>
        <button class="btnAddEducationUniv" type="button">대학 학력 정보 추가</button>
      </div>
    `;

    const collected = collectPreparationSnapshot(document);
    const actions = collected.request.sections[0]!.actionCandidates;

    expect(
      actions.map((action) =>
        collected.countRepeatableGroups(action.candidateId),
      ),
    ).toEqual([1, 0]);
  });

  it("keeps disabled, readonly, hidden, password and file controls non-executable", () => {
    document.body.innerHTML = `
      <input aria-label="disabled" disabled />
      <input aria-label="readonly" readonly />
      <input aria-label="hidden" hidden />
      <input aria-label="password" type="password" />
      <input aria-label="file" type="file" />
    `;

    const collected = collectFieldsSnapshot(document);
    const fields = collected.request.sections[0]!.fields;

    expect(fields.map(({ displayName }) => displayName)).toEqual([
      "disabled",
      "readonly",
      "hidden",
    ]);
    expect(
      fields.map(({ candidateId }) =>
        collected.registry.lookupField(candidateId),
      ),
    ).toEqual([
      expect.objectContaining({ status: "blocked", reason: "disabled" }),
      expect.objectContaining({ status: "blocked", reason: "readonly" }),
      expect.objectContaining({ status: "blocked", reason: "hidden" }),
    ]);
  });
});

describe("generic single-row repeat areas", () => {
  it("collects one marked div row and its outside add action in the same titled area", () => {
    document.body.innerHTML = `
      <div class="credential-panel">
        <div class="area-heading"><h3>자격증·면허증</h3></div>
        <div class="area-body">
          <div class="credential-row" ismultirow="true">
            <label>자격증명<input name="credentialName0" /></label>
            <label>취득일<input name="credentialDate0" /></label>
          </div>
          <div class="area-actions"><button type="button">항목 추가</button></div>
        </div>
      </div>
    `;

    const fields = collectFieldsSnapshot(document);
    const preparation = collectPreparationSnapshot(document);
    const fieldSection = fields.request.sections[0]!;
    const action = preparation.request.sections
      .flatMap((section) => section.actionCandidates)
      .find((candidate) => candidate.displayName === "항목 추가");

    expect(fieldSection.displayName).toBe("자격증·면허증");
    expect(fieldSection.items).toHaveLength(1);
    expect(fieldSection.items?.[0]?.fields).toHaveLength(2);
    expect(action).toBeDefined();
    expect(preparation.countRepeatableGroups(action!.candidateId)).toBe(1);
  });

  it("does not attach a marked row when the titled area has multiple add actions", () => {
    document.body.innerHTML = `
      <div><h3>자격증</h3>
        <div ismultirow="true"><input /><input /></div>
        <button type="button">첫 행 추가</button>
        <button type="button">둘째 행 추가</button>
      </div>
    `;

    const collected = collectFieldsSnapshot(document);
    expect(collected.request.sections[0]?.items).toBeUndefined();
  });
});
