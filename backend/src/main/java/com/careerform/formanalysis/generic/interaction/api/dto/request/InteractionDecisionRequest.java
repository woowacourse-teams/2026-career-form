package com.careerform.formanalysis.generic.interaction.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonProperty;

public record InteractionDecisionRequest(
    @Min(2) @Max(2) int schemaVersion,
    @NotBlank @Size(max = 128) String snapshotId,
    @NotNull @Valid Site site,
    @NotNull @Size(min = 1, max = 8)
    List<@NotNull @Valid Decision> decisions
) {

    private static final String OPAQUE_ID = "^[A-Za-z][A-Za-z0-9_-]{0,63}$";
    private static final String CANONICAL_FIELD =
        "^[a-z][A-Za-z0-9]*\\.[a-z][A-Za-z0-9]*\\.[a-z][A-Za-z0-9]*$";

    public record Site(
        @NotBlank
        @Size(max = 253)
        @Pattern(
            regexp = "^(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?\\.)*"
                + "[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?::[0-9]{1,5})?$"
        )
        String host,

        @NotBlank
        @Size(max = 512)
        @Pattern(regexp = "^/[^?#]*$")
        String pathPattern
    ) {
    }

    public record Decision(
        @NotBlank @Pattern(regexp = OPAQUE_ID) String decisionId,
        @NotNull Role role,
        @NotBlank @Size(max = 128) @Pattern(regexp = CANONICAL_FIELD) String canonicalFieldKey,
        @NotNull @Size(min = 1, max = 24)
        List<@NotNull @Valid Candidate> candidates,
        TargetKind targetKind
    ) {
        public Decision(String decisionId, Role role, String canonicalFieldKey, List<Candidate> candidates) {
            this(decisionId, role, canonicalFieldKey, candidates, null);
        }

        public Optional<Candidate> candidate(String candidateId) {
            return candidates.stream()
                .filter(candidate -> candidate.candidateId().equals(candidateId))
                .findFirst();
        }
    }

    public record Candidate(
        @NotBlank @Pattern(regexp = OPAQUE_ID) String candidateId,
        @NotNull Element element,
        @NotNull Control control,
        @NotNull Visibility visibility,
        @AssertTrue Boolean disabled,
        @AssertTrue Boolean readonly,
        @AssertTrue Boolean inert,
        @NotNull RelationToTarget relationToTarget,
        @Valid SemanticContext semanticContext,
        @Valid ResultStructure structure,
        @Valid CalendarStructure calendarStructure
    ) {
        /** 화면에 보이고 막혀 있지 않다. */
        public boolean usable() {
            return visibility == Visibility.VISIBLE
                && !Boolean.TRUE.equals(disabled)
                && !Boolean.TRUE.equals(inert);
        }

        public boolean hasElement(Element... allowed) {
            return Arrays.asList(allowed).contains(element);
        }

        public boolean hasControl(Control... allowed) {
            return Arrays.asList(allowed).contains(control);
        }

        public boolean writable() {
            return !Boolean.TRUE.equals(readonly);
        }

        public boolean selectOption() {
            return element == Element.SELECT && control == Control.OPTION;
        }

        /** 열린 팝업이나 같은 영역 안에 있다. */
        public boolean inDialog() {
            return relationToTarget == RelationToTarget.DIALOG_CONTROL
                || relationToTarget == RelationToTarget.SAME_CONTAINER;
        }

        /** 채우려는 칸과 같은 묶음이나 같은 행에 있다. */
        public boolean besideTarget() {
            return relationToTarget == RelationToTarget.SAME_FIELD_GROUP
                || relationToTarget == RelationToTarget.SAME_REPEAT_ROW;
        }
    }

    public record ResultStructure(
        @NotNull @Pattern(regexp = "div|li|span|ul|ol|table|tbody|tr|td|button|a|input") String tag,
        @NotNull @Pattern(regexp = "none|list|listbox|row|listitem|option|button") String ariaRole,
        @NotNull @Pattern(regexp = "none|native|inline-click|keyboard") String activation,
        @Min(0) @Max(6) int depth,
        @Min(0) @Max(24) int childCount
    ) {
    }

    public record CalendarStructure(
        @NotNull @Pattern(regexp = "input|img|button|select|table|a|div") String tag,
        @NotNull @Pattern(regexp = "click|focus|change|none") String activation,
        @NotNull @Pattern(regexp = "linked-popup|single-field|adjacent-trigger|bound-target") String ownership,
        @NotNull @Pattern(regexp = "month|day") String unit,
        @NotNull @Pattern(regexp = "target-format|target-label|month-options") String unitEvidence,
        @NotNull @Pattern(regexp = "none|year-options|month-options|day-grid|previous|next|apply") String valueShape
    ) {
    }

    public record SemanticContext(
        @Size(min = 1, max = 8)
        List<@NotNull @Valid SemanticLabel> labels,
        @AssertTrue Boolean required
    ) {
    }

    public record SemanticLabel(
        @NotNull SemanticSource source,
        @NotBlank @Size(max = 120) String text
    ) {
    }

    public enum Role {
        SEARCH_POPUP_OPENER,
        SEARCH_QUERY_INPUT,
        SEARCH_SUBMIT,
        SEARCH_RESULT_CONTAINER,
        SEARCH_RESULT_ITEM,
        SEARCH_RESULT_ACTION,
        CALENDAR_OPENER,
        CALENDAR_YEAR_TRIGGER,
        CALENDAR_YEAR_CONTROL,
        CALENDAR_MONTH_CONTROL,
        CALENDAR_DAY_CONTROL,
        CALENDAR_NAVIGATION,
        CALENDAR_APPLY,
        REPEAT_ADD,
        SECTION_REVEAL,
        ROW_KIND_OPTION;

        public boolean searchResult() {
            return name().startsWith("SEARCH_RESULT_");
        }

        public boolean calendar() {
            return name().startsWith("CALENDAR_");
        }

        public boolean structureAction() {
            return this == REPEAT_ADD || this == SECTION_REVEAL;
        }
    }

    public enum TargetKind {
        HIGH_SCHOOL,
        ASSOCIATE,
        BACHELOR,
        MASTER,
        DOCTOR
    }

    public enum Element {
        @JsonProperty("input")
        INPUT,
        @JsonProperty("button")
        BUTTON,
        @JsonProperty("link")
        LINK,
        @JsonProperty("custom")
        CUSTOM,
        @JsonProperty("select")
        SELECT
    }

    public enum Control {
        @JsonProperty("text")
        TEXT,
        @JsonProperty("search")
        SEARCH,
        @JsonProperty("button")
        BUTTON,
        @JsonProperty("submit")
        SUBMIT,
        @JsonProperty("container")
        CONTAINER,
        @JsonProperty("item")
        ITEM,
        @JsonProperty("option")
        OPTION
    }

    public enum Visibility {
        @JsonProperty("visible")
        VISIBLE,
        @JsonProperty("hidden")
        HIDDEN
    }

    public enum RelationToTarget {
        TARGET_CONTROL,
        SAME_FIELD_GROUP,
        SAME_REPEAT_ROW,
        SAME_CONTAINER,
        DIALOG_CONTROL
    }

    public enum SemanticSource {
        @JsonProperty("label")
        LABEL,
        @JsonProperty("aria-label")
        ARIA_LABEL,
        @JsonProperty("aria-labelledby")
        ARIA_LABELLEDBY,
        @JsonProperty("placeholder")
        PLACEHOLDER,
        @JsonProperty("title")
        TITLE,
        @JsonProperty("legend")
        LEGEND,
        @JsonProperty("section-heading")
        SECTION_HEADING,
        @JsonProperty("description")
        DESCRIPTION
    }
}
