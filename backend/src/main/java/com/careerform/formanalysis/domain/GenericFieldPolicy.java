package com.careerform.formanalysis.domain;

import java.util.List;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.domain.FieldInteractionPolicy.Decision;
import com.careerform.formanalysis.application.port.FieldMappingResolver;
import com.careerform.formanalysis.application.port.FieldMappingResolver.DerivedBinding;
import com.careerform.formanalysis.application.port.FieldMappingResolver.Match;
import com.careerform.formanalysis.application.port.FieldMappingResolver.NoMatch;
import com.careerform.formanalysis.application.port.FieldMappingResolver.Result;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.Autocomplete;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.InputMode;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.InputType;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.Option;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.SemanticLabel;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.SemanticSource;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.Visibility;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.WriteCommand;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.AutofillPolicy;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Binding;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.InteractionStatus;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.NameBinding;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.WritePlan;

/**
 * 범용 칸을 공유 범용 경로와 같은 규칙으로 판정한다. 범용 요청을 공유 칸 후보로 상수 이름 기준 변환해
 * FieldInteractionPolicy와 SupportedProfileFields를 그대로 호출하고, 결과를 범용 열거형으로 되돌린다.
 */
@RequiredArgsConstructor
public final class GenericFieldPolicy {

    private final FieldInteractionPolicy interactionPolicy;
    private final SupportedProfileFields supportedProfileFields;

    public record Assessment(AutofillPolicy autofillPolicy, InteractionStatus interactionStatus, WritePlan writePlan) {
    }

    public Assessment assess(
        FieldCandidate candidate,
        String profileFieldKey,
        Binding binding,
        List<WriteCommand> supportedWriteCommands
    ) {
        Result mapping = binding instanceof NameBinding name
            ? Match.of(candidate.candidateId(), DerivedBinding.from(name.recipe()))
            : profileFieldKey == null
                ? NoMatch.from(candidate.candidateId())
                : Match.of(candidate.candidateId(), profileFieldKey, false);
        Decision decision = interactionPolicy.evaluate(toShared(candidate), mapping, true,
            supportedWriteCommands.stream()
                .map(command -> rename(command, FieldsAnalysisResponse.WriteCommand.class))
                .toList());
        AutofillPolicy autofillPolicy = profileFieldKey == null
            ? binding instanceof NameBinding ? AutofillPolicy.ALLOWED : null
            : rename(supportedProfileFields.policyOf(profileFieldKey).orElseThrow(), AutofillPolicy.class);
        WritePlan writePlan = decision.writePlan() == null
            ? null
            : new WritePlan(rename(decision.writePlan().command(), WriteCommand.class));
        return new Assessment(autofillPolicy, rename(decision.interactionStatus(), InteractionStatus.class),
            writePlan);
    }

    public static FieldsAnalysisRequest.FieldCandidate toShared(FieldCandidate candidate) {
        return FieldsAnalysisRequest.FieldCandidate.of(
            candidate.candidateId(),
            rename(candidate.element(), FormElement.class),
            rename(candidate.control(), FormControl.class),
            rename(candidate.visibility(), Visibility.class),
            candidate.displayName(),
            candidate.domId(),
            candidate.domName(),
            candidate.placeholder(),
            candidate.disabled(),
            candidate.readonly(),
            candidate.inert(),
            candidate.options() == null ? null : candidate.options().stream()
                .map(option -> Option.of(option.optionId(), option.displayName()))
                .toList(),
            toShared(candidate.semanticContext())
        );
    }

    private static FieldsAnalysisRequest.SemanticContext toShared(GenericFieldsRequest.SemanticContext context) {
        if (context == null) {
            return null;
        }
        GenericFieldsRequest.RepeatContext repeat = context.repeat();
        return FieldsAnalysisRequest.SemanticContext.of(
            context.labels() == null ? null : context.labels().stream()
                .map(label -> SemanticLabel.of(
                    rename(label.source(), SemanticSource.class), label.text()))
                .toList(),
            rename(context.inputType(), InputType.class),
            rename(context.inputMode(), InputMode.class),
            rename(context.autocomplete(), Autocomplete.class),
            context.required(),
            context.multiple(),
            context.maxLength(),
            repeat == null ? null
                : FieldsAnalysisRequest.RepeatContext.of(repeat.groupId(), repeat.rowIndex(), repeat.rowCount())
        );
    }

    private static <T extends Enum<T>> T rename(Enum<?> value, Class<T> target) {
        return value == null ? null : Enum.valueOf(target, value.name());
    }
}
