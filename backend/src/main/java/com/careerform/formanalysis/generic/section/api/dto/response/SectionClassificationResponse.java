package com.careerform.formanalysis.generic.section.api.dto.response;

import java.util.List;

import com.careerform.formanalysis.common.domain.SectionCategories;

public record SectionClassificationResponse(
    int schemaVersion,
    String snapshotId,
    Status status,
    List<Section> sections
) {

    private static final int SCHEMA_VERSION = 1;

    public SectionClassificationResponse {
        sections = List.copyOf(sections);
    }

    public static SectionClassificationResponse complete(String snapshotId, List<Section> sections) {
        return new SectionClassificationResponse(SCHEMA_VERSION, snapshotId, Status.COMPLETE, sections);
    }

    public static SectionClassificationResponse staticPolicyPresent(String snapshotId) {
        return withoutSections(snapshotId, Status.STATIC_POLICY_PRESENT);
    }

    public static SectionClassificationResponse policyUnavailable(String snapshotId) {
        return withoutSections(snapshotId, Status.POLICY_UNAVAILABLE);
    }

    private static SectionClassificationResponse withoutSections(String snapshotId, Status status) {
        return new SectionClassificationResponse(SCHEMA_VERSION, snapshotId, status, List.of());
    }

    public record Section(String sectionId, String category, double confidence) {

        public static Section abstained(String sectionId) {
            return new Section(sectionId, SectionCategories.ABSTAIN, 0.0);
        }

        public static Section of(String sectionId, String category, double confidence) {
            return new Section(sectionId, category, confidence);
        }
    }

    public enum Status {
        COMPLETE,
        STATIC_POLICY_PRESENT,
        POLICY_UNAVAILABLE
    }
}
