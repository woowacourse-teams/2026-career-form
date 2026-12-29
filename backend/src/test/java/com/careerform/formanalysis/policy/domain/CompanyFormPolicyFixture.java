package com.careerform.formanalysis.policy.domain;

import java.util.List;
import java.util.Set;

import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.policy.domain.GreetingFormFingerprint;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionKind;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldsFingerprint;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.PreparationFingerprint;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;

public final class CompanyFormPolicyFixture {

    private CompanyFormPolicyFixture() {
    }

    public static CompanyFormPolicy greeting() {
        String name = GreetingFormFingerprint.NAME;
        String phone = GreetingFormFingerprint.PHONE;
        return CompanyFormPolicy.create(
            "greeting", 1,
            PreparationFingerprint.noActions(),
            FieldsFingerprint.anySections(List.of(
                new FieldStructure(name,
                    FieldsAnalysisRequest.FormElement.INPUT,
                    FieldsAnalysisRequest.FormControl.TEXT),
                new FieldStructure(phone,
                    FieldsAnalysisRequest.FormElement.INPUT,
                    FieldsAnalysisRequest.FormControl.TEXT)
            )),
            List.of(),
            List.of(
                new FieldRule(name,
                    FieldsAnalysisRequest.FormElement.INPUT,
                    FieldsAnalysisRequest.FormControl.TEXT,
                    new DerivedBinding(DerivedRecipe.KOREAN_FULL_NAME),
                    false, name),
                new FieldRule(phone,
                    FieldsAnalysisRequest.FormElement.INPUT,
                    FieldsAnalysisRequest.FormControl.TEXT,
                    new DirectBinding("contact.contact.phoneNumber"),
                    false, phone),
                new FieldRule("basicInformation.email",
                    FieldsAnalysisRequest.FormElement.INPUT,
                    FieldsAnalysisRequest.FormControl.TEXT,
                    new DirectBinding("contact.contact.email"),
                    false, "basicInformation.email")
            ),
            new ProfileFields()::contains
        );
    }

    public static CompanyFormPolicy sk() {
        ProfileFields supported = new ProfileFields();
        return CompanyFormPolicy.create(
            "sk",
            3,
            new PreparationFingerprint(
                Set.of("section-1"),
                List.of(
                    new ActionStructure(
                        "prsMilitarySvcStatus",
                        PreparationAnalysisRequest.FormElement.SELECT,
                        PreparationAnalysisRequest.FormControl.SELECT
                    )
                ),
                List.of(
                    actionStructure("대학 학력 정보 추가"),
                    actionStructure("btnAddCareer"),
                    actionStructure("btnAddCert"),
                    actionStructure("btnAddLangExam")
                )
            ),
            new FieldsFingerprint(
                Set.of("section-1"),
                List.of(
                    textStructure("prsApplicantName"),
                    textStructure("prsEmail"),
                    textStructure("prsPhone")
                )
            ),
            List.of(
                new ActionRule(
                    "prsMilitarySvcStatus",
                    ActionKind.SELECT_OPTION,
                    "section-1",
                    "military.military.militaryStatus"
                ),
                addRule("대학 학력 정보 추가"),
                addRule("btnAddCareer"),
                addRule("btnAddCert"),
                addRule("btnAddLangExam")
            ),
            List.of(
                derivedTextRule("prsApplicantName", DerivedRecipe.KOREAN_FULL_NAME),
                textRule("prsEmail", "contact.contact.email"),
                textRule("prsPhone", "contact.contact.phoneNumber"),
                textRule("prsEngFirstName", "personal.personal.englishGivenName"),
                textRule("prsEngLastName", "personal.personal.englishFamilyName"),
                readonlyTextRule("prsZipCode", "contact.contact.postalCode"),
                readonlyTextRule("prsAddress", "contact.contact.addressLine1"),
                textRule("prsAddressDtl", "contact.contact.addressLine2"),
                radioRule(
                    "prsVeteranBenefitYN",
                    "veteran.veteran.veteranStatus"
                ),
                textRule(
                    "prsVeteranBenefitNumber",
                    "veteran.veteran.veteranNumber"
                ),
                textRule(
                    "prsVeteranBenefitRelation",
                    "veteran.veteran.veteranRelation"
                ),
                radioRule("prsDisabledYN", "disability.disability.disabilityStatus"),
                selectRule(
                    "prsDisabledTypeDtl",
                    "disability.disability.disabilityType"
                ),
                selectRule(
                    "prsMilitarySvcStatus",
                    "military.military.militaryStatus"
                ),
                selectRule(
                    "prsMilitarySvcCategory",
                    "military.military.militaryBranch"
                ),
                selectRule(
                    "prsMilitarySvcLevel",
                    "military.military.militaryRank"
                ),
                textRule(
                    "prsMilitarySvcFromDate",
                    "military.military.serviceStartDate"
                ),
                textRule(
                    "prsMilitarySvcToDate",
                    "military.military.serviceEndDate"
                ),
                textRule(
                    "prsMilitarySvcTypeReason",
                    "military.military.exemptionReason"
                ),
                textRule("cerCertName", "certifications.certificate.name"),
                textRule("cerCertSource", "certifications.certificate.issuer"),
                textRule(
                    "cerCertDate",
                    "certifications.certificate.acquisitionDate"
                ),
                textRule(
                    "cerCertNumber",
                    "certifications.certificate.registrationNo"
                ),
                textRule("eduEducationName", "education.university.schoolName"),
                selectRule("eduEducationType", "education.university.degreeLevel"),
                selectRule(
                    "eduEducationStatus",
                    "education.university.completionStatus"
                ),
                textRule("eduMajor", "education.university.majorName"),
                textRule("eduMajorSub", "education.university.minorName"),
                textRule("eduCredit", "education.university.gpaScore"),
                textRule("eduFromDate", "education.university.startDate"),
                textRule("eduToDate", "education.university.endDate"),
                selectRule(
                    "edugdEducationType",
                    "education.graduateSchool.degreeLevel"
                ),
                selectRule(
                    "edugdEducationStatus",
                    "education.graduateSchool.completionStatus"
                ),
                textRule(
                    "edugdEducationName",
                    "education.graduateSchool.schoolName"
                ),
                textRule("edugdMajor", "education.graduateSchool.majorName"),
                textRule("edugdCredit", "education.graduateSchool.gpaScore"),
                selectRule(
                    "edugdCreditBase",
                    "education.graduateSchool.gpaScale"
                ),
                textRule(
                    "edugdFromDate",
                    "education.graduateSchool.startDate"
                ),
                textRule("edugdToDate", "education.graduateSchool.endDate"),
                textRule("eduhgEducationName", "education.highSchool.schoolName"),
                textRule("eduhgFromDate", "education.highSchool.startDate"),
                textRule("eduhgToDate", "education.highSchool.endDate"),
                selectRule("lngLanguageType", "languages.languageTest.language"),
                textRule("lngExamName", "languages.languageTest.testName"),
                textRule("lngExamScore", "languages.languageTest.grade"),
                textRule(
                    "lngScoreDate",
                    "languages.languageTest.acquisitionDate"
                ),
                textRule(
                    "lngCertNumber",
                    "languages.languageTest.registrationNo"
                )
            ),
            supported::contains
        );
    }

    private static ActionRule addRule(String name) {
        return new ActionRule(name, ActionKind.ADD, null);
    }

    private static ActionStructure actionStructure(String name) {
        return new ActionStructure(
            name,
            PreparationAnalysisRequest.FormElement.BUTTON,
            PreparationAnalysisRequest.FormControl.BUTTON
        );
    }

    private static FieldStructure textStructure(String name) {
        return new FieldStructure(
            name,
            FieldsAnalysisRequest.FormElement.INPUT,
            FieldsAnalysisRequest.FormControl.TEXT
        );
    }

    private static FieldStructure selectStructure(String name) {
        return new FieldStructure(
            name,
            FieldsAnalysisRequest.FormElement.SELECT,
            FieldsAnalysisRequest.FormControl.SELECT
        );
    }

    private static FieldRule textRule(String name, String profileFieldKey) {
        return new FieldRule(
            name,
            FieldsAnalysisRequest.FormElement.INPUT,
            FieldsAnalysisRequest.FormControl.TEXT,
            profileFieldKey
        );
    }

    private static FieldRule derivedTextRule(String name, DerivedRecipe recipe) {
        return new FieldRule(
            name,
            FieldsAnalysisRequest.FormElement.INPUT,
            FieldsAnalysisRequest.FormControl.TEXT,
            new DerivedBinding(recipe)
        );
    }

    private static FieldRule readonlyTextRule(
        String name,
        String profileFieldKey
    ) {
        return new FieldRule(
            name,
            FieldsAnalysisRequest.FormElement.INPUT,
            FieldsAnalysisRequest.FormControl.TEXT,
            profileFieldKey,
            true
        );
    }

    private static FieldRule selectRule(String name, String profileFieldKey) {
        return new FieldRule(
            name,
            FieldsAnalysisRequest.FormElement.SELECT,
            FieldsAnalysisRequest.FormControl.SELECT,
            profileFieldKey
        );
    }

    private static FieldRule radioRule(String name, String profileFieldKey) {
        return new FieldRule(
            name,
            FieldsAnalysisRequest.FormElement.INPUT,
            FieldsAnalysisRequest.FormControl.RADIO,
            profileFieldKey
        );
    }
}
