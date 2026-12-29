package com.careerform.formanalysis.generic.field.api.dto.response;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.careerform.formanalysis.common.domain.decision.AutofillPolicy;
import com.careerform.formanalysis.common.domain.decision.InteractionStatus;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.generic.field.domain.binding.Binding;
import com.careerform.formanalysis.generic.field.domain.decision.Inference;
import com.careerform.formanalysis.generic.field.domain.decision.Reason;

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

    public record Diagnostics(int jevCalls, long elapsedMs) {
    }

    public enum Status {
        COMPLETE,
        STATIC_POLICY_PRESENT,
        POLICY_UNAVAILABLE
    }
    public record WritePlan(WriteCommand command) {

        public static WritePlan from(WriteCommand command) {
            return new WritePlan(command);
        }
    }
}
