import { render, screen, within } from "@testing-library/react";
import { expect, it } from "vitest";
import { WorkflowResults } from "./WorkflowResults";

it("keeps result layout and actions styled without the separately loaded entry stylesheet", () => {
  // Vite normally injects imported CSS into the test document's head. The
  // content script instead fetches its entry CSS when opening its shadow UI.
  // Remove those external styles to exercise the component's own stylesheet.
  const externalStyles = [...document.head.querySelectorAll("style")];
  externalStyles.forEach((style) => style.remove());
  try {
    const { container } = render(
      <WorkflowResults
        reviewItems={[
          {
            candidateId: "major",
            fieldLabel: "전공",
            currentValue: "",
            previewValue: "컴퓨터공학",
            profileValue: "컴퓨터공학",
            status: "unavailable",
            selected: false,
            disabled: true,
            revealed: true,
            reason: "후보 여러 개",
          },
        ]}
        results={[{ candidateId: "name", status: "written" }]}
        onLocate={() => true}
      />,
    );
    const view = within(container);
    const summary = view.getByRole("status").parentElement!;
    const counts = view.getByLabelText("입력 완료 1개").parentElement!;
    const locate = view.getByRole("button", { name: "전공 필드로 이동" });

    expect(getComputedStyle(summary).display).toBe("grid");
    expect(getComputedStyle(summary).padding).toBe("0px");
    const heading = within(summary).getByRole("heading");
    expect(getComputedStyle(heading).wordBreak).toBe("keep-all");
    expect(getComputedStyle(heading).overflowWrap).toBe("anywhere");
    expect(getComputedStyle(counts).display).toBe("grid");
    expect(counts).toHaveAttribute("role", "tablist");
    expect(getComputedStyle(counts.firstElementChild!).borderTopStyle).toBe(
      "none",
    );
    expect(getComputedStyle(counts.lastElementChild!).borderLeftStyle).toBe(
      "none",
    );
    expect(locate).toHaveTextContent("전공");
    expect(view.getByRole("button", { name: "전공 복사" })).toBeVisible();
    expect(getComputedStyle(locate).minHeight).toBe("32px");
    expect(getComputedStyle(locate).borderTopStyle).toBe("none");
  } finally {
    externalStyles.forEach((style) => document.head.append(style));
  }
});

it("lays out a plain field row with an ellipsized value and separate copy action", () => {
  const value =
    "컴퓨터공학과에서소프트웨어시스템설계와분산데이터처리를전공했습니다";
  const { container } = render(
    <WorkflowResults
      reviewItems={[
        {
          candidateId: "major",
          fieldLabel: "전공",
          currentValue: "",
          previewValue: value,
          profileValue: value,
          status: "unavailable",
          selected: false,
          disabled: true,
          revealed: true,
          reason: "후보 여러 개",
        },
      ]}
      results={[]}
      onLocate={() => true}
    />,
  );
  const view = within(container);
  const locate = view.getByRole("button", { name: "전공 필드로 이동" });
  const heading = locate.parentElement!.parentElement!;
  expect(view.getByText(value)).toBeVisible();
  const reason = view.getByLabelText(
    "자동으로 선택하기 어려운 항목이에요. 지원서 목록에서 직접 골라 주세요.",
  );

  expect(getComputedStyle(heading).display).toBe("grid");
  expect(getComputedStyle(heading).gridTemplateColumns).toBe(
    "minmax(0, 0.8fr) minmax(0, 1.2fr)",
  );
  expect(heading).toContainElement(view.getByText("전공"));
  expect(reason).toHaveTextContent("직접 선택");
  expect(locate.parentElement).toContainElement(reason);
  expect(heading.nextElementSibling).toBeNull();
  expect(getComputedStyle(locate).minHeight).toBe("32px");
  const rowStyle = getComputedStyle(locate.closest("article")!);
  expect(rowStyle.position).toBe("relative");
  expect(rowStyle.isolation).toBe("isolate");
  expect(
    getComputedStyle(view.getByRole("button", { name: "전공 복사" })).zIndex,
  ).toBe("2");
  expect(rowStyle.paddingTop).toBe("10px");
  expect(rowStyle.paddingLeft).toBe("12px");
  expect(rowStyle.borderRadius).toBe("8px");
  const valueStyle = getComputedStyle(view.getByText(value));
  expect(valueStyle.whiteSpace).toBe("nowrap");
  expect(valueStyle.textOverflow).toBe("ellipsis");
  expect(view.getByText(value)).toHaveAttribute("title", value);
  expect(heading).toContainElement(
    view.getByRole("button", { name: "전공 복사" }),
  );
  const tag = getComputedStyle(reason);
  expect(tag.fontSize).toBe("12px");
  expect(tag.lineHeight).toBe("16px");
  expect(tag.letterSpacing).toBe("-0.12px");
  // The extension token wins; the public site keeps the literal fallback.
  expect(tag.color).toBe("var(--color-text-secondary, #515154)");
  expect(tag.borderRadius).toBe("var(--radius-pill, 980px)");
  expect(tag.padding).toBe("2px 8px");
  expect(view.queryByText("확인 안내")).not.toBeInTheDocument();
});

function cssRules(...fragments: string[]) {
  const found: string[] = [];
  for (const sheet of Array.from(document.styleSheets))
    for (const rule of Array.from(sheet.cssRules)) {
      const { selectorText } = rule as CSSStyleRule;
      if (selectorText && fragments.every((f) => selectorText.includes(f)))
        found.push(rule.cssText);
    }
  return found.join("\n");
}

it("keeps one saturated color per row and a visible tag and separator on a hovered row", () => {
  render(
    <WorkflowResults
      reviewItems={[
        {
          candidateId: "major",
          fieldLabel: "전공",
          currentValue: "",
          previewValue: "컴퓨터공학",
          profileValue: "컴퓨터공학",
          status: "unavailable",
          selected: false,
          disabled: true,
          revealed: true,
          reason: "후보 여러 개",
        },
      ]}
      results={[]}
      onLocate={() => true}
    />,
  );
  const arrow = screen
    .getByRole("button", { name: "전공 필드로 이동" })
    .querySelector("[aria-hidden]")!;
  const arrowStyle = getComputedStyle(arrow);
  expect(arrowStyle.opacity).toBe("0");
  expect(cssRules("locate", "> [aria-hidden]")).toContain("--color-text-muted");
  expect(cssRules(":hover", "[aria-hidden]")).toContain("opacity: 1");
  expect(cssRules(":focus-visible", "[aria-hidden]")).toContain("opacity: 1");
  expect(cssRules(":hover", "reasonTag")).toContain("--color-surface");
  expect(cssRules("row", "::before")).toContain("--color-border");
  expect(cssRules(":hover", "row", "::before")).toContain(
    "--color-field-border",
  );
  expect(cssRules("row")).toContain("margin-inline: -12px");
});
