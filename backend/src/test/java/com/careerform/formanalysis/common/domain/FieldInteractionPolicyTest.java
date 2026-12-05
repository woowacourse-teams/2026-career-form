package com.careerform.formanalysis.common.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.careerform.formanalysis.common.domain.match.Match;
import com.careerform.formanalysis.common.domain.match.NoMatch;
import com.careerform.formanalysis.common.domain.binding.ButtonOptionBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.LookupBinding;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.adapter.field.application.resolver.FieldMappingResolver;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Visibility;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.InputType;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.SemanticContext;
import com.careerform.formanalysis.common.domain.decision.InteractionStatus;
import com.careerform.formanalysis.common.domain.decision.ReasonCode;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;

@DisplayName("필드 상호작용 정책")
class FieldInteractionPolicyTest {

    private final FieldInteractionPolicy policy = new FieldInteractionPolicy();

    private static FieldCandidate customSelect(List<com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Option> options) {
        return new FieldCandidate("field-1", FormElement.CUSTOM, FormControl.SELECT, Visibility.VISIBLE, "구분",
            null, null, null, null, null, null, options, null);
    }

    @Test
    @DisplayName("범용 커스텀 선택 칸은 선택지가 있을 때만 SELECT_OPTION을 받는다")
    void genericCustomSelectWithOptionsUsesSelectOption() {
        var options = List.of(
            new com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Option("option-1", "가 항목"),
            new com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Option("option-2", "나 항목"));
        var match = Match.of("field-1", "careers.career.employmentType");

        assertThat(policy.evaluate(customSelect(options), match, true).writeCommand())
            .isEqualTo(WriteCommand.SELECT_OPTION);
        assertThat(policy.evaluate(customSelect(List.of()), match, true).writeCommand()).isNull();
        assertThat(policy.evaluate(customSelect(options), match, false).writeCommand()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "education.university.schoolName", "education.university.schoolRegion",
        "education.university.majorName", "education.highSchool.schoolName",
        "education.graduateSchool.schoolName", "careers.career.companyName"
    })
    void genericReadonlyTextRequiresLocalSearchSelection(String key) {
        FieldInteractionPolicy.Decision decision = policy.evaluate(
            searchCandidate(InputType.TEXT, Visibility.VISIBLE, null, null),
            Match.of("field-1", key),
            true
        );

        assertThat(decision.interactionStatus()).isEqualTo(InteractionStatus.READY);
        assertThat(decision.writeCommand()).isEqualTo(WriteCommand.SEARCH_SELECTION);
    }

    @ParameterizedTest
    @MethodSource("unsafeSearchCandidates")
    void rejectsInsufficientSearchEvidenceEvenWithReadonlyOverride(FieldCandidate candidate) {
        FieldInteractionPolicy.Decision decision = policy.evaluate(
            candidate,
            Match.of("field-1", "education.university.schoolName", true),
            true
        );

        assertThat(decision.writeCommand()).isNull();
        assertThat(decision.interactionStatus()).isNotEqualTo(InteractionStatus.READY);
    }

    @Test
    void readonlyDateUsesSelectDateOnlyWhenCapabilityIsAdvertised() {
        FieldCandidate candidate = searchCandidate(
            InputType.TEXT, Visibility.VISIBLE, null, null
        );

        FieldInteractionPolicy.Decision decision = policy.evaluate(
            candidate,
            Match.of("field-1", "education.university.startDate"),
            true,
            List.of(WriteCommand.SELECT_DATE)
        );

        assertThat(decision.interactionStatus()).isEqualTo(InteractionStatus.READY);
        assertThat(decision.writeCommand()).isEqualTo(WriteCommand.SELECT_DATE);
    }

    @Test
    void readonlyDateUsesLegacySearchWithoutCapabilityAndBlocksNonDirectBinding() {
        FieldCandidate candidate = searchCandidate(
            InputType.TEXT, Visibility.VISIBLE, null, null
        );

        assertThat(policy.evaluate(
            candidate,
            Match.of("field-1", "education.university.startDate"),
            true,
            List.of()
        ).writeCommand()).isEqualTo(WriteCommand.SEARCH_SELECTION);
        assertThat(policy.evaluate(
            candidate,
            Match.of("field-1", new LookupBinding(
                "education.university.startDate", java.util.Map.of("합성", "option-1")
            )),
            true,
            List.of(WriteCommand.SELECT_DATE)
        ).writeCommand()).isNull();
    }

    @Test
    void disabledReadonlyDateCannotUseSelectDate() {
        FieldInteractionPolicy.Decision decision = policy.evaluate(
            searchCandidate(InputType.TEXT, Visibility.VISIBLE, true, null),
            Match.of("field-1", "education.university.startDate"),
            true,
            List.of(WriteCommand.SELECT_DATE)
        );

        assertThat(decision.interactionStatus()).isEqualTo(InteractionStatus.BLOCKED);
        assertThat(decision.writeCommand()).isNull();
    }

    @Test
    void staticReadonlySearchDoesNotGainGenericExecution() {
        assertThat(policy.evaluate(
            searchCandidate(InputType.TEXT, Visibility.VISIBLE, null, null),
            Match.of("field-1", "education.university.schoolName"),
            false
        ).writeCommand()).isNull();
    }

    @ParameterizedTest
    @MethodSource("nonDirectSearchMappings")
    void rejectsNonCanonicalOrNonDirectSearchBindings(Match mapping) {
        assertThat(policy.evaluate(
            searchCandidate(InputType.TEXT, Visibility.VISIBLE, null, null), mapping, true
        ).writeCommand()).isNull();
    }

    private static Stream<Match> nonDirectSearchMappings() {
        return Stream.of(
            Match.of("field-1", "education.university.unknown"),
            Match.of("field-1", new DerivedBinding(
                DerivedRecipe.KOREAN_FULL_NAME)),
            Match.of("field-1", new LookupBinding(
                "education.university.schoolName", java.util.Map.of("합성", "option-1"))),
            Match.of("field-1", new ButtonOptionBinding(
                "education.university.schoolName", java.util.Map.of("합성", "option-1"),
                java.util.Map.of("option-1", "code-1")))
        );
    }

    private static Stream<FieldCandidate> unsafeSearchCandidates() {
        return Stream.concat(
            Stream.of(InputType.values()).filter(type -> type != InputType.TEXT)
                .map(type -> searchCandidate(type, Visibility.VISIBLE, null, null)),
            Stream.of(
                searchCandidate(null, Visibility.VISIBLE, null, null),
                searchCandidate(InputType.TEXT, null, null, null),
                searchCandidate(InputType.TEXT, Visibility.HIDDEN, null, null),
                searchCandidate(InputType.TEXT, Visibility.VISIBLE, true, null),
                searchCandidate(InputType.TEXT, Visibility.VISIBLE, null, true),
                candidate(FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, null, true, null),
                candidate(FormElement.TEXTAREA, FormControl.TEXTAREA, Visibility.VISIBLE, null, true, null)
            )
        );
    }

    private static FieldCandidate searchCandidate(
        InputType inputType, Visibility visibility, Boolean disabled, Boolean inert
    ) {
        return new FieldCandidate(
            "field-1", FormElement.INPUT, FormControl.TEXT, visibility,
            "합성 검색 필드", null, null, null, disabled, true, inert, null,
            new SemanticContext(null, inputType, null, null, null, null, null, null)
        );
    }

    @Test
    @DisplayName("NO_MATCH는 후보 상태보다 먼저 BLOCKED로 결정한다")
    void noMatchBlocksBeforeCandidateStateChecks() {
        FieldCandidate candidate = candidate(
            FormElement.INPUT,
            FormControl.TEXT,
            Visibility.HIDDEN,
            true,
            null,
            null
        );

        FieldInteractionPolicy.Decision decision = policy.evaluate(
            candidate,
            new NoMatch("field-1")
        );

        assertThat(decision.interactionStatus()).isEqualTo(InteractionStatus.BLOCKED);
        assertThat(decision.reasonCodes()).containsExactly(ReasonCode.NO_MATCH);
        assertThat(decision.writeCommand()).isNull();
    }

    @ParameterizedTest
    @MethodSource("stateDecisions")
    @DisplayName("즉시 입력할 수 없는 필드는 상태에 맞게 차단하거나 보류한다")
    void blocksOrDefersFieldsThatAreNotImmediatelyEditable(
        FieldCandidate candidate,
        InteractionStatus expectedStatus
    ) {
        FieldInteractionPolicy.Decision decision = policy.evaluate(candidate, match());

        assertThat(decision.interactionStatus()).isEqualTo(expectedStatus);
        assertThat(decision.reasonCodes()).isEmpty();
        assertThat(decision.writeCommand()).isNull();
    }

    @ParameterizedTest
    @MethodSource("readyMappings")
    @DisplayName("편집 가능한 표준 control에는 승인된 write command만 생성한다")
    void emitsOnlyTheApprovedWriteCommands(
        FormElement element,
        FormControl control,
        WriteCommand command
    ) {
        FieldInteractionPolicy.Decision decision = policy.evaluate(
            candidate(element, control, Visibility.VISIBLE, null, null, null),
            match()
        );

        assertThat(decision.interactionStatus()).isEqualTo(InteractionStatus.READY);
        assertThat(decision.reasonCodes()).isEmpty();
        assertThat(decision.writeCommand()).isEqualTo(command);
        assertThat(decision.interactionStatus())
            .isNotEqualTo(InteractionStatus.SYSTEM_CONTROL);
    }

    @Test
    @DisplayName("어댑터가 명시적으로 허용한 readonly 텍스트 필드는 입력 계획을 생성한다")
    void allowsExplicitlyAuthorizedReadonlyText() {
        FieldInteractionPolicy.Decision decision = policy.evaluate(
            candidate(
                FormElement.INPUT,
                FormControl.TEXT,
                Visibility.VISIBLE,
                null,
                true,
                null
            ),
            Match.of(
                "field-1",
                "contact.contact.postalCode",
                true
            )
        );

        assertThat(decision.interactionStatus()).isEqualTo(InteractionStatus.READY);
        assertThat(decision.writeCommand()).isEqualTo(WriteCommand.SET_TEXT);
    }

    private static Stream<Arguments> stateDecisions() {
        return Stream.of(
            Arguments.of(
                candidate(
                    FormElement.INPUT,
                    FormControl.TEXT,
                    Visibility.VISIBLE,
                    true,
                    null,
                    null
                ),
                InteractionStatus.BLOCKED
            ),
            Arguments.of(
                candidate(
                    FormElement.INPUT,
                    FormControl.TEXT,
                    Visibility.VISIBLE,
                    null,
                    true,
                    null
                ),
                InteractionStatus.BLOCKED
            ),
            Arguments.of(
                candidate(
                    FormElement.INPUT,
                    FormControl.TEXT,
                    Visibility.VISIBLE,
                    null,
                    null,
                    true
                ),
                InteractionStatus.BLOCKED
            ),
            Arguments.of(
                candidate(
                    FormElement.INPUT,
                    FormControl.TEXT,
                    Visibility.HIDDEN,
                    null,
                    null,
                    null
                ),
                InteractionStatus.MANUAL_REVEAL_REQUIRED
            ),
            Arguments.of(
                candidate(
                    FormElement.CUSTOM,
                    FormControl.CUSTOM,
                    Visibility.VISIBLE,
                    null,
                    null,
                    null
                ),
                InteractionStatus.UNVERIFIED
            ),
            Arguments.of(
                candidate(
                    FormElement.INPUT,
                    FormControl.SELECT,
                    Visibility.VISIBLE,
                    null,
                    null,
                    null
                ),
                InteractionStatus.UNVERIFIED
            )
        );
    }

    private static Stream<Arguments> readyMappings() {
        return Stream.of(
            Arguments.of(FormElement.INPUT, FormControl.TEXT, WriteCommand.SET_TEXT),
            Arguments.of(
                FormElement.TEXTAREA,
                FormControl.TEXTAREA,
                WriteCommand.SET_TEXT
            ),
            Arguments.of(
                FormElement.SELECT,
                FormControl.SELECT,
                WriteCommand.SELECT_OPTION
            ),
            Arguments.of(
                FormElement.INPUT,
                FormControl.BUTTON,
                WriteCommand.SELECT_BUTTON_OPTION
            ),
            Arguments.of(
                FormElement.INPUT,
                FormControl.RADIO,
                WriteCommand.CHECK_RADIO
            ),
            Arguments.of(
                FormElement.INPUT,
                FormControl.CHECKBOX,
                WriteCommand.CHECK_CHECKBOX
            )
        );
    }

    private static Match match() {
        return Match.of("field-1", "contact.contact.email");
    }

    private static FieldCandidate candidate(
        FormElement element,
        FormControl control,
        Visibility visibility,
        Boolean disabled,
        Boolean readonly,
        Boolean inert
    ) {
        return new FieldCandidate(
            "field-1",
            element,
            control,
            visibility,
            "합성 필드",
            null,
            null,
            null,
            disabled,
            readonly,
            inert,
            List.of()
        );
    }
}
