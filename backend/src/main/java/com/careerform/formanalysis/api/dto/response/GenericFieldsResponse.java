package com.careerform.formanalysis.api.dto.response;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import com.careerform.formanalysis.application.port.FieldMappingResolver.DerivedRecipe;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.WriteCommand;

/** 섹션 분류 응답과 같은 봉투(schemaVersion, status)를 쓴다. 진단에는 값 없이 호출 수와 시간만 담는다. */
public record GenericFieldsResponse(
    int schemaVersion,
    String snapshotId,
    Status status,
    List<Field> fields,
    Diagnostics diagnostics
) {

    private static final int SCHEMA_VERSION = 3;

    public GenericFieldsResponse {
        fields = List.copyOf(fields);
    }

    public static GenericFieldsResponse complete(String snapshotId, List<Field> fields, Diagnostics diagnostics) {
        return new GenericFieldsResponse(SCHEMA_VERSION, snapshotId, Status.COMPLETE, fields, diagnostics);
    }

    public static GenericFieldsResponse staticPolicyPresent(String snapshotId) {
        return withoutFields(snapshotId, Status.STATIC_POLICY_PRESENT);
    }

    public static GenericFieldsResponse policyUnavailable(String snapshotId) {
        return withoutFields(snapshotId, Status.POLICY_UNAVAILABLE);
    }

    private static GenericFieldsResponse withoutFields(String snapshotId, Status status) {
        return new GenericFieldsResponse(SCHEMA_VERSION, snapshotId, status, List.of(), new Diagnostics(0, 0));
    }

    /**
     * profileFieldKey는 매핑하지 못하면 null이다. reason은 공급자를 쓸 수 없을 때만 담는다.
     * autofillPolicy는 키나 이름 레시피가 있을 때만, writePlan은 interactionStatus가 READY일 때만 담는다.
     */
    public record Field(
        String candidateId,
        String profileFieldKey,
        double confidence,
        boolean categoryConfirmed,
        @JsonInclude(JsonInclude.Include.NON_NULL) Reason reason,
        @JsonInclude(JsonInclude.Include.NON_NULL) AutofillPolicy autofillPolicy,
        InteractionStatus interactionStatus,
        @JsonInclude(JsonInclude.Include.NON_NULL) WritePlan writePlan,
        @JsonInclude(JsonInclude.Include.NON_NULL) Binding binding,
        @JsonInclude(JsonInclude.Include.NON_NULL) Inference inference
    ) {

        public Field(
            String candidateId,
            String profileFieldKey,
            double confidence,
            boolean categoryConfirmed,
            Reason reason,
            AutofillPolicy autofillPolicy,
            InteractionStatus interactionStatus,
            WritePlan writePlan,
            Binding binding
        ) {
            this(candidateId, profileFieldKey, confidence, categoryConfirmed, reason, autofillPolicy,
                interactionStatus, writePlan, binding, null);
        }

        /** 입력 판정 없이 만든 칸. 쓰기 근거가 없으므로 UNVERIFIED로 두고 autofillPolicy와 writePlan을 비운다. */
        public Field(
            String candidateId,
            String profileFieldKey,
            double confidence,
            boolean categoryConfirmed,
            Reason reason
        ) {
            this(candidateId, profileFieldKey, confidence, categoryConfirmed, reason, null,
                InteractionStatus.UNVERIFIED, null, null);
        }

        public Field(
            String candidateId,
            String profileFieldKey,
            double confidence,
            boolean categoryConfirmed,
            Reason reason,
            AutofillPolicy autofillPolicy,
            InteractionStatus interactionStatus,
            WritePlan writePlan
        ) {
            this(candidateId, profileFieldKey, confidence, categoryConfirmed, reason, autofillPolicy,
                interactionStatus, writePlan, null);
        }
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = NameBinding.class, name = "DERIVED"),
        @JsonSubTypes.Type(value = DatePartBinding.class, name = "DATE_PART")
    })
    public sealed interface Binding permits NameBinding, DatePartBinding {
    }

    public record NameBinding(DerivedRecipe recipe) implements Binding {
        public static NameBinding from(DerivedRecipe recipe) {
            return new NameBinding(recipe);
        }
    }

    public record DatePartBinding(DatePart part) implements Binding {
        public static DatePartBinding from(DatePart part) {
            return new DatePartBinding(part);
        }
    }

    public enum DatePart {
        YEAR,
        MONTH,
        DAY
    }

    public record WritePlan(WriteCommand command) {
    }

    public record Diagnostics(int jevCalls, long elapsedMs) {
    }

    /** 공유 응답 DTO에 의존하지 않도록 공유 열거형과 같은 상수 이름으로 복제한다. */
    public enum AutofillPolicy {
        ALLOWED,
        CONDITIONAL,
        SENSITIVE_CONFIRMATION
    }

    /** 공유 응답 DTO에 의존하지 않도록 공유 열거형과 같은 상수 이름으로 복제한다. */
    public enum InteractionStatus {
        READY,
        MANUAL_REVEAL_REQUIRED,
        BLOCKED,
        SYSTEM_CONTROL,
        UNVERIFIED
    }

    public enum Reason {
        LLM_UNAVAILABLE
    }

    public enum Inference {
        PAIRED_DATE,
        LANGUAGE_SCORE,
        LANGUAGE_GRADE
    }

    public enum Status {
        COMPLETE,
        STATIC_POLICY_PRESENT,
        POLICY_UNAVAILABLE
    }
}
