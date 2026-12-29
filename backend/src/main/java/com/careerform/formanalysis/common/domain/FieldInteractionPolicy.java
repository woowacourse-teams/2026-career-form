package com.careerform.formanalysis.common.domain;

import java.util.List;
import java.util.Set;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.InputType;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Visibility;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.ValueBinding;
import com.careerform.formanalysis.common.domain.decision.InteractionStatus;
import com.careerform.formanalysis.common.domain.decision.ReasonCode;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.common.domain.match.Result;

public final class FieldInteractionPolicy {

    private static final ProfileFields SUPPORTED_FIELDS = new ProfileFields();
    private static final Set<String> CANONICAL_FIELDS = SUPPORTED_FIELDS.keys();

    public Decision evaluate(
        FieldCandidate candidate,
        Result mapping
    ) {
        return evaluate(candidate, mapping, false);
    }

    public Decision evaluate(
        FieldCandidate candidate,
        Result mapping,
        boolean generic
    ) {
        return evaluate(candidate, mapping, generic, List.of());
    }

    public Decision evaluate(
        FieldCandidate candidate,
        Result mapping,
        boolean generic,
        List<WriteCommand> supportedWriteCommands
    ) {
        if (!mapping.matched()) {
            return new Decision(
                InteractionStatus.BLOCKED,
                List.of(ReasonCode.NO_MATCH),
                null
            );
        }
        if (Boolean.TRUE.equals(candidate.disabled())
            || Boolean.TRUE.equals(candidate.inert())) {
            return withoutWrite(InteractionStatus.BLOCKED);
        }
        boolean dateSelection = generic && isDateSelection(
            candidate, mapping, supportedWriteCommands
        );
        boolean searchSelection = generic && !dateSelection
            && isSearchSelection(candidate, mapping);
        if (Boolean.TRUE.equals(candidate.readonly())
            && !searchSelection
            && !dateSelection
            && (generic || !allowsReadonlyText(candidate, mapping))) {
            return withoutWrite(InteractionStatus.BLOCKED);
        }
        if (candidate.visibility() == Visibility.HIDDEN) {
            return withoutWrite(InteractionStatus.MANUAL_REVEAL_REQUIRED);
        }
        WriteCommand command = dateSelection
            ? WriteCommand.SELECT_DATE
            : searchSelection ? WriteCommand.SEARCH_SELECTION
            : generic && isCustomSelect(candidate) ? WriteCommand.SELECT_OPTION
            : writeCommand(candidate, mapping);
        if (command == null) {
            return withoutWrite(InteractionStatus.UNVERIFIED);
        }
        return new Decision(
            InteractionStatus.READY,
            List.of(),
            command
        );
    }

    public Decision evaluateGreeting(
        FieldCandidate candidate,
        Result mapping,
        List<WriteCommand> supportedWriteCommands
    ) {
        Decision ordinary = evaluate(candidate, mapping);
        if (ordinary.interactionStatus() != InteractionStatus.READY
            || !mapping.matched()
            || candidate.domName() == null || candidate.element() != FormElement.INPUT) {
            return ordinary;
        }
        DerivedRecipe recipe = mapping.matchedBinding().flatMap(ValueBinding::derivedRecipe).orElse(null);
        String name = candidate.domName();
        if (candidate.control() == FormControl.TEXT
            && (name.matches("educationalBackground\\.(?:universities|graduateSchools)\\.[0-9]+\\.majors\\.1")
                && recipe == DerivedRecipe.UNIVERSITY_ADDITIONAL_MAJOR_1_NAME
                || name.matches("educationalBackground\\.(?:universities|graduateSchools)\\.[0-9]+\\.majors\\.2")
                && recipe == DerivedRecipe.UNIVERSITY_ADDITIONAL_MAJOR_2_NAME)) {
            return new Decision(InteractionStatus.READY, List.of(), WriteCommand.SEARCH_SELECTION);
        }
        String directKey = mapping.directProfileKey().orElse(null);
        if (directKey == null) {
            return ordinary;
        }
        if (candidate.control() == FormControl.BUTTON
            && SUPPORTED_FIELDS.isDateField(directKey)
            && (name.equals("basicInformation.birthdate")
                || name.equals("militaryServicePreferentialEmploymentStatus.militaryService.servicePeriod.startDate")
                || name.equals("militaryServicePreferentialEmploymentStatus.militaryService.servicePeriod.endDate")
                || name.matches("educationalBackground\\.(universities|graduateSchools)\\.[0-9]+\\.enrollmentPeriod\\.(startDate|endDate)")
                || name.matches("educationalBackground\\.highSchool\\.enrollmentPeriod\\.(startDate|endDate)")
                || name.matches("workHistory\\.workExperiences\\.[0-9]+\\.employmentPeriod\\.(startDate|endDate)")
                || name.matches("workHistory\\.projects\\.[0-9]+\\.projectPeriod\\.(startDate|endDate)")
                || name.matches("languagesCertificationsAndOtherActivity\\.(certifiedLanguageTests|certificatesLicenses)"
                    + "\\.[0-9]+\\.acquisitionDate"))) {
            if (supportedWriteCommands == null || !supportedWriteCommands.contains(WriteCommand.SELECT_DATE)) {
                return withoutWrite(InteractionStatus.UNVERIFIED);
            }
            return new Decision(InteractionStatus.READY, List.of(), WriteCommand.SELECT_DATE);
        }
        if (candidate.control() == FormControl.TEXT
            && (name.equals("basicInformation.nationalityCode")
                || name.matches("educationalBackground\\.(universities|graduateSchools)\\.[0-9]+\\.(schoolName|majors\\.0)")
                || name.matches("educationalBackground\\.graduateSchools\\.[0-9]+\\.majors\\.1")
                || name.equals("educationalBackground.highSchool.schoolName")
                || name.matches("workHistory\\.workExperiences\\.[0-9]+\\.companyName")
                || name.matches("languagesCertificationsAndOtherActivity\\.certifiedLanguageTests\\.[0-9]+\\.testName")
                || name.matches("languagesCertificationsAndOtherActivity\\.certificatesLicenses\\.[0-9]+\\.credentials"))) {
            return new Decision(InteractionStatus.READY, List.of(), WriteCommand.SEARCH_SELECTION);
        }
        return ordinary;
    }

    // This authorizes local preflight, never a direct write or an assumed safe popup.
    private static boolean isDateSelection(
        FieldCandidate candidate,
        Result mapping,
        List<WriteCommand> supportedWriteCommands
    ) {
        boolean readonlyText = Boolean.TRUE.equals(candidate.readonly())
            && candidate.element() == FormElement.INPUT
            && candidate.control() == FormControl.TEXT
            && candidate.semanticContext() != null
            && candidate.semanticContext().inputType() == InputType.TEXT;
        // 범용 수집기는 자기 대화상자를 여는 버튼만 custom 요소의 button 컨트롤로 보낸다.
        boolean dialogButton = candidate.element() == FormElement.CUSTOM
            && candidate.control() == FormControl.BUTTON
            && !Boolean.TRUE.equals(candidate.readonly());
        if (supportedWriteCommands == null
            || !supportedWriteCommands.contains(WriteCommand.SELECT_DATE)
            || !(readonlyText || dialogButton)
            || candidate.visibility() != Visibility.VISIBLE) {
            return false;
        }
        return mapping.directProfileKey().filter(SUPPORTED_FIELDS::isDateField).isPresent();
    }

    private static boolean isSearchSelection(
        FieldCandidate candidate,
        Result mapping
    ) {
        if (!Boolean.TRUE.equals(candidate.readonly())
            || candidate.element() != FormElement.INPUT
            || candidate.control() != FormControl.TEXT
            || candidate.visibility() != Visibility.VISIBLE
            || candidate.semanticContext() == null
            || candidate.semanticContext().inputType() != InputType.TEXT) {
            return false;
        }
        return mapping.directProfileKey().filter(CANONICAL_FIELDS::contains).isPresent();
    }

    // 범용 수집기가 열어서 선택지를 읽은 커스텀 드롭다운만 선택 명령을 받는다.
    private static boolean isCustomSelect(FieldCandidate candidate) {
        return candidate.element() == FormElement.CUSTOM
            && candidate.control() == FormControl.SELECT
            && candidate.options() != null
            && !candidate.options().isEmpty();
    }

    private static Decision withoutWrite(InteractionStatus status) {
        return new Decision(status, List.of(), null);
    }

    private static boolean allowsReadonlyText(
        FieldCandidate candidate,
        Result mapping
    ) {
        return mapping.allowsReadonlyWrite()
            && candidate.element() == FormElement.INPUT
            && candidate.control() == FormControl.TEXT;
    }

    private static WriteCommand writeCommand(
        FieldCandidate candidate,
        Result mapping
    ) {
        FormElement element = candidate.element();
        FormControl control = candidate.control();
        if (element == FormElement.INPUT && control == FormControl.TEXT
            && mapping.matchedBinding().filter(ValueBinding::selectsButtonOption).isPresent()) {
            return WriteCommand.SELECT_BUTTON_OPTION;
        }
        if (element == FormElement.INPUT && control == FormControl.TEXT
            || element == FormElement.TEXTAREA && control == FormControl.TEXTAREA) {
            return WriteCommand.SET_TEXT;
        }
        if (element == FormElement.SELECT && control == FormControl.SELECT) {
            return WriteCommand.SELECT_OPTION;
        }
        if (element == FormElement.INPUT && control == FormControl.BUTTON) {
            return WriteCommand.SELECT_BUTTON_OPTION;
        }
        if (element == FormElement.INPUT && control == FormControl.RADIO) {
            return WriteCommand.CHECK_RADIO;
        }
        if (element == FormElement.INPUT && control == FormControl.CHECKBOX) {
            return WriteCommand.CHECK_CHECKBOX;
        }
        return null;
    }

    public record Decision(
        InteractionStatus interactionStatus,
        List<ReasonCode> reasonCodes,
        WriteCommand writeCommand
    ) {
    }
}
