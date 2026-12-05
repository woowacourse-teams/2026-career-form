package com.careerform.formanalysis.infrastructure.persistence.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import com.careerform.formanalysis.application.port.FieldMappingResolver.DerivedRecipe;
import com.careerform.formanalysis.application.port.policy.CompanyFormPolicyProvider.Available;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.infrastructure.persistence.mongo.factory.HplaceCompanyFormPolicyFactory;

class HplaceNativeV5PolicyTest {
    private static final String FIELD = "hplace.mrs2.college.headOrBranch";
    private static final String COLLEGE = "hplace-mrs2-college";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static JsonNode resource(String name) throws Exception {
        try (var source = HplaceNativeV5PolicyTest.class.getResourceAsStream(name)) {
            assertThat(source).as(name).isNotNull();
            return MAPPER.readTree(source);
        }
    }

    private static FormAnalysisPolicyDocument nativeV5() throws Exception {
        // Reflection keeps this test class compiling before the factory method exists.
        return (FormAnalysisPolicyDocument) HplaceCompanyFormPolicyFactory.class.getMethod("createNativeV5").invoke(null);
    }

    private static JsonNode byKey(JsonNode array, String key, String value) {
        for (JsonNode node : array) {
            if (value.equals(node.path(key).asText())) return node;
        }
        throw new AssertionError(key + "=" + value + " not found");
    }

    private static JsonNode collegeNativeSection(JsonNode root) {
        return byKey(root.path("executionPolicy").path("browserPolicy").path("nativeForm").path("sections"), "id", COLLEGE);
    }

    private static void assertCampusBinding(JsonNode binding) {
        assertThat(binding.path("type").asText()).isEqualTo("DERIVED");
        assertThat(binding.path("recipe").asText()).isEqualTo("UNIVERSITY_CAMPUS_TYPE");
        assertThat(binding.path("profileFieldKey").asText()).isEqualTo("education.university.schoolName");
    }

    @Test void shipsVersionFiveResourceWithTheCollegeCampusField() throws Exception {
        var json = resource("/policies/hplace-mrs2-v5.json");
        assertThat(json.path("version").asInt()).isEqualTo(5);

        var field = byKey(collegeNativeSection(json).path("fields"), "name", FIELD);
        assertThat(field.path("rawName").asText()).isEqualTo("college[{index}].headOrBranch");
        assertThat(field.path("type").asText()).isEqualTo("radio");
        assertThat(field.path("label").asText()).isEqualTo("본교/분교");
        assertCampusBinding(field.path("binding"));
        assertThat(MAPPER.convertValue(field.path("options"), java.util.Map.class))
            .isEqualTo(java.util.Map.of("본교", "01", "분교", "02"));

        var contract = byKey(json.path("sectionContracts"), "sectionId", COLLEGE);
        var contractField = byKey(contract.path("fields"), "structuralName", FIELD);
        assertThat(contractField.path("element").asText()).isEqualTo("input");
        assertThat(contractField.path("control").asText()).isEqualTo("radio");

        var rule = byKey(json.path("fieldRules"), "structuralName", FIELD);
        assertCampusBinding(rule.path("valueBinding"));

        // The site enables the radio with the degree radio, like the school location.
        var degreeDriver = byKey(collegeNativeSection(json).path("fields"), "name", "hplace.mrs2.college.degreeTypeCode")
            .path("driver");
        assertThat(MAPPER.convertValue(degreeDriver.path("dependencies"), java.util.List.class)).contains(FIELD);
        assertThat(byKey(degreeDriver.path("settled"), "field", FIELD).path("state").asText()).isEqualTo("enabled");
    }

    @Test void v5EqualsV4ExceptForTheCollegeCampusField() throws Exception {
        var v4 = resource("/policies/hplace-mrs2-v4.json");
        var v5 = (ObjectNode) resource("/policies/hplace-mrs2-v5.json").deepCopy();

        var section = (ObjectNode) collegeNativeSection(v5);
        removeByKey((ArrayNode) section.path("fields"), "name", FIELD);
        var driver = (ObjectNode) byKey(section.path("fields"), "name", "hplace.mrs2.college.degreeTypeCode").path("driver");
        removeText((ArrayNode) driver.path("dependencies"), FIELD);
        removeByKey((ArrayNode) driver.path("settled"), "field", FIELD);
        removeByKey((ArrayNode) byKey(v5.path("sectionContracts"), "sectionId", COLLEGE).path("fields"),
            "structuralName", FIELD);
        removeByKey((ArrayNode) v5.path("fieldRules"), "structuralName", FIELD);

        v5.remove(java.util.List.of("version", "evidence"));
        ((ObjectNode) byKey(v5.path("sectionContracts"), "sectionId", COLLEGE)).remove("maxFields");
        var v4Normalized = (ObjectNode) v4.deepCopy();
        v4Normalized.remove(java.util.List.of("version", "evidence"));
        ((ObjectNode) byKey(v4Normalized.path("sectionContracts"), "sectionId", COLLEGE)).remove("maxFields");
        assertThat(v5).isEqualTo(v4Normalized);
    }

    @Test void graduateSchoolIsUnchangedFromVersionFour() throws Exception {
        var v4 = resource("/policies/hplace-mrs2-v4.json");
        var v5 = resource("/policies/hplace-mrs2-v5.json");
        assertThat(byKey(v5.path("sectionContracts"), "sectionId", "hplace-mrs2-graduateSchool"))
            .isEqualTo(byKey(v4.path("sectionContracts"), "sectionId", "hplace-mrs2-graduateSchool"));
        assertThat(byKey(v5.path("executionPolicy").path("browserPolicy").path("nativeForm").path("sections"),
            "id", "hplace-mrs2-graduateSchool"))
            .isEqualTo(byKey(v4.path("executionPolicy").path("browserPolicy").path("nativeForm").path("sections"),
                "id", "hplace-mrs2-graduateSchool"));
        assertThat(v5.path("fieldRules").toString()).doesNotContain("graduateSchool.headOrBranch");
    }

    @Test void factoryBuildsTheVersionFiveDocument() throws Exception {
        var document = nativeV5();
        assertThat(document.id()).isEqualTo("hplace-policy-v5");
        assertThat(document.companyKey()).isEqualTo("hplace");
        assertThat(document.version()).isEqualTo(5L);
        assertThat(document.fieldRules()).anySatisfy(rule -> assertThat(rule.structuralName()).isEqualTo(FIELD));
        assertThat(document.sectionContracts()).isNotEmpty();
    }

    @Test void campusTypeRecipeExists() {
        assertThat(DerivedRecipe.valueOf("UNIVERSITY_CAMPUS_TYPE")).isNotNull();
    }

    @Test void providerReturnsVersionFiveWhenActiveVersionIsFive() throws Exception {
        var repository = mock(FormAnalysisPolicyMongoRepository.class);
        when(repository.findByCompanyKeyAndVersion("hplace", 5)).thenReturn(Optional.of(nativeV5()));

        var result = new MongoHplacePolicyProvider(repository, new SupportedProfileFields(), 5).find();

        assertThat(result).isInstanceOf(Available.class);
        assertThat(((Available) result).policy().version()).isEqualTo(5L);
    }

    @Test void providerKeepsReturningVersionFourWhenActiveVersionIsFour() {
        var repository = mock(FormAnalysisPolicyMongoRepository.class);
        when(repository.findByCompanyKeyAndVersion("hplace", 4))
            .thenReturn(Optional.of(HplaceCompanyFormPolicyFactory.createNative()));

        var result = new MongoHplacePolicyProvider(repository, new SupportedProfileFields(), 4).find();

        assertThat(result).isInstanceOf(Available.class);
        assertThat(((Available) result).policy().version()).isEqualTo(4L);
        verify(repository, never()).findByCompanyKeyAndVersion(any(), org.mockito.ArgumentMatchers.eq(5L));
    }

    private static void removeByKey(ArrayNode array, String key, String value) {
        for (int i = array.size() - 1; i >= 0; i--) {
            if (value.equals(array.get(i).path(key).asText())) array.remove(i);
        }
    }

    private static void removeText(ArrayNode array, String value) {
        for (int i = array.size() - 1; i >= 0; i--) {
            if (value.equals(array.get(i).asText())) array.remove(i);
        }
    }
}
