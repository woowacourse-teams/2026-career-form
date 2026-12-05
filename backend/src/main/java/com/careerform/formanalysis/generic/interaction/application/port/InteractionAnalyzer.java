package com.careerform.formanalysis.generic.interaction.application.port;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.CalendarStructure;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Control;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Element;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.RelationToTarget;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.ResultStructure;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.TargetKind;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Visibility;

/** 버튼·선택지 결정. 검색·달력·구조 역할의 후보 중 하나를 고르거나 기권한다. 구현은 모델별로 둔다. */
public interface InteractionAnalyzer {

    Resolution decide(Batch batch);

    record Batch(
        int schemaVersion,
        List<Decision> decisions
    ) {
        public Batch {
            decisions = List.copyOf(decisions);
        }

        public static Batch of(int schemaVersion, List<Decision> decisions) {
            return new Batch(schemaVersion, decisions);
        }
    }

    record Decision(
        String decisionId,
        Role role,
        String canonicalFieldKey,
        List<Candidate> candidates,
        @JsonInclude(JsonInclude.Include.NON_NULL) TargetKind targetKind
    ) {
        public Decision(String decisionId, Role role, String canonicalFieldKey, List<Candidate> candidates) {
            this(decisionId, role, canonicalFieldKey, candidates, null);
        }

        public Decision {
            candidates = List.copyOf(candidates);
        }

        /** 이 문제에 실어 보낸 후보인지 본다. */
        public boolean offers(String candidateId) {
            return candidates.stream().anyMatch(candidate -> candidate.candidateId().equals(candidateId));
        }

        public static Decision of(
            String decisionId,
            Role role,
            String canonicalFieldKey,
            List<Candidate> candidates,
            TargetKind targetKind
        ) {
            return new Decision(decisionId, role, canonicalFieldKey, candidates, targetKind);
        }
    }

    record Candidate(
        String candidateId,
        Element element,
        Control control,
        Visibility visibility,
        boolean disabled,
        boolean readonly,
        boolean inert,
        RelationToTarget relationToTarget,
        List<SemanticLabel> labels,
        boolean required,
        ResultStructure structure,
        CalendarStructure calendarStructure
    ) {
        public Candidate(
            String candidateId,
            Element element,
            Control control,
            Visibility visibility,
            boolean disabled,
            boolean readonly,
            boolean inert,
            RelationToTarget relationToTarget,
            List<SemanticLabel> labels,
            boolean required
        ) {
            this(candidateId, element, control, visibility, disabled, readonly, inert,
                relationToTarget, labels, required, null, null);
        }
        public Candidate(
            String candidateId,
            Element element,
            Control control,
            Visibility visibility,
            boolean disabled,
            boolean readonly,
            boolean inert,
            RelationToTarget relationToTarget,
            List<SemanticLabel> labels,
            boolean required,
            ResultStructure structure
        ) {
            this(candidateId, element, control, visibility, disabled, readonly, inert,
                relationToTarget, labels, required, structure, null);
        }
        public Candidate {
            labels = List.copyOf(labels);
        }

        public static Candidate of(
            String candidateId,
            Element element,
            Control control,
            Visibility visibility,
            boolean disabled,
            boolean readonly,
            boolean inert,
            RelationToTarget relationToTarget,
            List<SemanticLabel> labels,
            boolean required,
            ResultStructure structure,
            CalendarStructure calendarStructure
        ) {
            return new Candidate(
                candidateId, element, control, visibility, disabled, readonly, inert, relationToTarget, labels,
                required, structure, calendarStructure);
        }
    }

    record SemanticLabel(String source, String text) {
        public static SemanticLabel of(String source, String text) {
            return new SemanticLabel(source, text);
        }
    }

    record Resolution(
        int schemaVersion,
        List<Result> results
    ) {
        public Resolution {
            results = results == null ? null : List.copyOf(results);
        }

        public static Resolution of(int schemaVersion, List<Result> results) {
            return new Resolution(schemaVersion, results);
        }
    }

    sealed interface Result permits Selected, Abstained {
        String decisionId();
        Role role();
    }

    record Selected(
        String decisionId,
        Role role,
        String candidateId
    ) implements Result {
        public static Selected of(String decisionId, Role role, String candidateId) {
            return new Selected(decisionId, role, candidateId);
        }
    }

    record Abstained(String decisionId, Role role) implements Result {
        public static Abstained of(String decisionId, Role role) {
            return new Abstained(decisionId, role);
        }
    }
}
