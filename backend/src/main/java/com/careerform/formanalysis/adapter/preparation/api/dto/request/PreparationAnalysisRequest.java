package com.careerform.formanalysis.adapter.preparation.api.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PreparationAnalysisRequest(
    @Min(2) @Max(2) int schemaVersion,
    @NotBlank @Size(max = 128) String snapshotId,
    @NotNull @Valid Site site,
    @NotNull @Size(min = 1) List<@NotNull @Valid Section> sections
) {

    public List<ActionCandidate> actionCandidatesInTraversalOrder() {
        if (sections == null) {
            return List.of();
        }
        List<ActionCandidate> candidates = new ArrayList<>();
        for (Section section : sections) {
            if (section == null) {
                continue;
            }
            addAll(candidates, section.actionCandidates());
            if (section.items() == null) {
                continue;
            }
            for (Item item : section.items()) {
                if (item != null) {
                    addAll(candidates, item.actionCandidates());
                }
            }
        }
        return List.copyOf(candidates);
    }

    public List<String> actionCandidateIdsInTraversalOrder() {
        return actionCandidatesInTraversalOrder().stream()
            .map(ActionCandidate::candidateId)
            .toList();
    }

    private static void addAll(
        List<ActionCandidate> destination,
        List<ActionCandidate> source
    ) {
        if (source != null) {
            destination.addAll(source);
        }
    }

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

    public record Section(
        @NotBlank @Size(max = 128) String sectionId,
        @Size(min = 1, max = 128) String parentSectionId,
        @Size(min = 1, max = 120) String displayName,
        @NotNull List<@NotNull @Valid ActionCandidate> actionCandidates,
        @Size(min = 1) List<@NotNull @Valid Item> items
    ) {
    }

    public record Item(
        @NotBlank @Size(max = 128) String itemId,
        @NotNull @Size(min = 1)
        List<@NotNull @Valid ActionCandidate> actionCandidates
    ) {
    }

    public record ActionCandidate(
        @NotBlank @Size(max = 128) String candidateId,
        @NotNull FormElement element,
        @NotNull FormControl control,
        @NotNull Visibility visibility,
        @Size(min = 1, max = 120) String displayName,
        @Size(min = 1, max = 120) String domId,
        @Size(min = 1, max = 120) String domName,
        @AssertTrue Boolean disabled,
        @AssertTrue Boolean readonly,
        @AssertTrue Boolean inert,
        @Size(max = 128) List<@NotNull @Valid Option> options,
        @Valid SemanticContext semanticContext
    ) {
        /** 화면에 보이고 막혀 있거나 읽기 전용이 아니다. */
        public boolean operable() {
            return visibility == Visibility.VISIBLE
                && !Boolean.TRUE.equals(disabled)
                && !Boolean.TRUE.equals(readonly)
                && !Boolean.TRUE.equals(inert);
        }

        public ActionCandidate(
            String candidateId, FormElement element, FormControl control,
            Visibility visibility, String displayName, String domId,
            String domName, Boolean disabled, Boolean readonly, Boolean inert
        ) {
            this(candidateId, element, control, visibility, displayName, domId,
                domName, disabled, readonly, inert, null, null);
        }

        public ActionCandidate(
            String candidateId, FormElement element, FormControl control,
            Visibility visibility, String displayName, String domId,
            String domName, Boolean disabled, Boolean readonly, Boolean inert,
            List<Option> options
        ) {
            this(candidateId, element, control, visibility, displayName, domId,
                domName, disabled, readonly, inert, options, null);
        }
    }

    public record SemanticContext(
        @Size(min = 1, max = 8) List<@NotNull @Valid SemanticLabel> labels,
        @AssertTrue Boolean required,
        @AssertTrue Boolean multiple
    ) {
    }

    public record SemanticLabel(
        @NotNull SemanticSource source,
        @NotBlank @Size(max = 120) String text
    ) {
    }

    public record Option(
        @NotBlank @Size(max = 128) String optionId,
        @NotBlank @Size(max = 120) String displayName
    ) {}

    public enum FormElement {
        @JsonProperty("button")
        BUTTON,
        @JsonProperty("input")
        INPUT,
        @JsonProperty("custom")
        CUSTOM,
        @JsonProperty("select")
        SELECT
    }

    public enum FormControl {
        @JsonProperty("button")
        BUTTON,
        @JsonProperty("custom")
        CUSTOM,
        @JsonProperty("select")
        SELECT,
        @JsonProperty("radio")
        RADIO
    }

    public enum Visibility {
        @JsonProperty("visible")
        VISIBLE,
        @JsonProperty("hidden")
        HIDDEN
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
        @JsonProperty("legend")
        LEGEND,
        @JsonProperty("section-heading")
        SECTION_HEADING,
        @JsonProperty("description")
        DESCRIPTION
    }
}
