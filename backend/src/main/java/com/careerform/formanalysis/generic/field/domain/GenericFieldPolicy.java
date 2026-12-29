package com.careerform.formanalysis.generic.field.domain;

import java.util.List;
import java.util.Optional;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Autocomplete;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.InputMode;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.InputType;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Option;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.SemanticLabel;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.SemanticSource;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Visibility;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy.Decision;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.decision.AutofillPolicy;
import com.careerform.formanalysis.common.domain.decision.InteractionStatus;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.common.domain.match.Match;
import com.careerform.formanalysis.common.domain.match.NoMatch;
import com.careerform.formanalysis.common.domain.match.Result;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.domain.binding.Binding;

/**
 * 범용 칸을 공유 범용 경로와 같은 규칙으로 판정한다. 범용 요청을 공유 칸 후보로 상수 이름 기준 변환해
 * FieldInteractionPolicy와 ProfileFields를 그대로 호출한다.
 */
@RequiredArgsConstructor
public final class GenericFieldPolicy {

    private final FieldInteractionPolicy interactionPolicy;
    private final ProfileFields profileFields;

    public record Assessment(AutofillPolicy autofillPolicy, InteractionStatus interactionStatus, WriteCommand writeCommand) {
    }

    public Assessment assess(
        FieldCandidate candidate,
        String profileFieldKey,
        Binding binding,
        List<WriteCommand> supportedWriteCommands
    ) {
        Optional<DerivedRecipe> nameRecipe = binding == null ? Optional.empty() : binding.nameRecipe();
        Result mapping = matchResult(candidate.candidateId(), profileFieldKey, nameRecipe);
        Decision decision = interactionPolicy.evaluate(toShared(candidate), mapping, true, supportedWriteCommands);
        return new Assessment(autofillPolicy(profileFieldKey, nameRecipe), decision.interactionStatus(),
            decision.writeCommand());
    }

    private static Result matchResult(String candidateId, String profileFieldKey, Optional<DerivedRecipe> nameRecipe) {
        if (nameRecipe.isPresent()) {
            return Match.of(candidateId, new DerivedBinding(nameRecipe.get()));
        }
        if (profileFieldKey == null) {
            return new NoMatch(candidateId);
        }
        return Match.of(candidateId, profileFieldKey);
    }

    private AutofillPolicy autofillPolicy(String profileFieldKey, Optional<DerivedRecipe> nameRecipe) {
        if (profileFieldKey != null) {
            return profileFields.policyOf(profileFieldKey).orElseThrow();
        }
        return nameRecipe.isPresent() ? AutofillPolicy.ALLOWED : null;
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
