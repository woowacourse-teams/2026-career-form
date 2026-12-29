package com.careerform.formanalysis.common.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.decision.AutofillPolicy;

@DisplayName("지원 프로필 필드 목록")
class ProfileFieldsTest {

    private final ProfileFields supportedFields = new ProfileFields();

    @Test
    @DisplayName("canonical profile key 126개를 제공한다")
    void exposesCanonicalKeysIncludingGraduateMajors() {
        assertThat(supportedFields.keys())
            .hasSize(126)
            .contains(
                "personal.personal.koreanFamilyName",
                "contact.contact.phoneNumber",
                "contact.contact.secondaryEmail",
                "contact.contact.residenceCountry",
                "contact.contact.emergencyPhoneNumber",
                "education.graduateSchool.additionalMajorName",
                "education.graduateSchool.labName",
                "education.graduateSchool.labProfessorName",
                "education.graduateSchool.thesisTitle",
                "education.graduateSchool.thesisSummary",
                "education.university.transferStatus",
                "education.university.gpaScale",
                "education.university.minorName",
                "education.highSchool.academicProcess",
                "education.highSchool.completionStatus",
                "education.highSchool.schoolRegion",
                "education.university.schoolRegion",
                "education.university.attendanceType",
                "education.graduateSchool.schoolRegion",
                "education.graduateSchool.attendanceType",
                "education.university.totalCredits",
                "military.military.militaryType",
                "disability.disability.disabilityRegistrationNumber",
                "health.health.healthDetails",
                "projects.project.organization"
            )
            .doesNotContain(
                "startDate",
                "grade",
                "testName",
                "languages.languageTest.evidenceDocumentPath",
                "certifications.certificate.evidenceDocumentPath"
            );
    }

    @Test
    @DisplayName("병역·보훈·장애는 일반 자동 기입 정책으로 제공한다")
    void allowsEveryMilitaryVeteranAndDisabilityField() {
        assertThat(supportedFields.keys())
            .filteredOn(key -> key.startsWith("military.")
                || key.startsWith("veteran.")
                || key.startsWith("disability."))
            .isNotEmpty()
            .allSatisfy(key -> assertThat(supportedFields.policyOf(key))
                .contains(AutofillPolicy.ALLOWED));
        assertThat(supportedFields.policyOf("contact.contact.secondaryEmail"))
            .contains(AutofillPolicy.CONDITIONAL);
        assertThat(supportedFields.policyOf("health.health.healthDetails"))
            .contains(AutofillPolicy.ALLOWED);
    }

    @Test
    @DisplayName("canonical key에만 autofill policy를 반환한다")
    void returnsThePolicyOnlyForCanonicalKeys() {
        assertThat(supportedFields.contains("contact.contact.email")).isTrue();
        assertThat(supportedFields.policyOf("contact.contact.email"))
            .contains(AutofillPolicy.ALLOWED);
        assertThat(supportedFields.contains("contact.email")).isFalse();
        assertThat(supportedFields.policyOf("contact.email")).isEmpty();
        assertThat(supportedFields.contains(null)).isFalse();
    }

    @Test
    @DisplayName("보조 연락처는 조건부 자동 기입 필드로 제공한다")
    void providesSupplementaryContactFields() {
        assertThat(supportedFields.policyOf("contact.contact.secondaryEmail"))
            .contains(AutofillPolicy.CONDITIONAL);
        assertThat(supportedFields.policyOf("contact.contact.residenceCountry"))
            .contains(AutofillPolicy.CONDITIONAL);
        assertThat(supportedFields.policyOf("contact.contact.emergencyPhoneNumber"))
            .contains(AutofillPolicy.CONDITIONAL);
    }

    @Test
    @DisplayName("학력 과정·상태·소재지와 총 이수학점을 조건부 자동 기입 필드로 제공한다")
    void providesExtendedEducationFields() {
        assertThat(supportedFields.policyOf("education.highSchool.academicProcess"))
            .contains(AutofillPolicy.CONDITIONAL);
        assertThat(supportedFields.policyOf("education.highSchool.completionStatus"))
            .contains(AutofillPolicy.CONDITIONAL);
        assertThat(supportedFields.policyOf("education.highSchool.schoolRegion"))
            .contains(AutofillPolicy.CONDITIONAL);
        assertThat(supportedFields.policyOf("education.university.schoolRegion"))
            .contains(AutofillPolicy.CONDITIONAL);
        assertThat(supportedFields.policyOf("education.university.attendanceType"))
            .contains(AutofillPolicy.CONDITIONAL);
        assertThat(supportedFields.policyOf("education.graduateSchool.schoolRegion"))
            .contains(AutofillPolicy.CONDITIONAL);
        assertThat(supportedFields.policyOf("education.graduateSchool.attendanceType"))
            .contains(AutofillPolicy.CONDITIONAL);
        assertThat(supportedFields.policyOf("education.university.totalCredits"))
            .contains(AutofillPolicy.ALLOWED);
    }
}
