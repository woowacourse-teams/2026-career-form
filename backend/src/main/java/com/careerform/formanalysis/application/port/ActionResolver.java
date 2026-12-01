package com.careerform.formanalysis.application.port;

import java.util.List;
import java.util.Map;

import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest;

public interface ActionResolver {

    public Resolution resolve(PreparationAnalysisRequest request);

    public record Resolution(
        int schemaVersion,
        String snapshotId,
        List<Result> results
    ) {
    }

    public sealed interface Result permits RevealAction, AddAction, SelectOptionAction, SearchAddressAction, NoAction {
        String candidateId();
    }

    public record RevealAction(
        String candidateId,
        String targetSectionId
    ) implements Result {
    }

    public record AddAction(String candidateId, List<String> expectedFieldNames) implements Result {
        public AddAction(String candidateId) {
            this(candidateId, null);
        }
    }

    public record SelectOptionAction(
        String candidateId,
        String profileFieldKey,
        String optionDisplayName,
        String targetSectionId,
        List<String> expectedFieldNames,
        List<String> selectableProfileValues,
        Map<String, String> revealedFieldBindings
    ) implements Result {

        public SelectOptionAction(
            String candidateId,
            String profileFieldKey,
            String optionDisplayName,
            String targetSectionId
        ) {
            this(candidateId, profileFieldKey, optionDisplayName, targetSectionId, null, null, null);
        }

        public SelectOptionAction(
            String candidateId,
            String profileFieldKey,
            String optionDisplayName,
            String targetSectionId,
            List<String> expectedFieldNames
        ) {
            this(candidateId, profileFieldKey, optionDisplayName, targetSectionId, expectedFieldNames, null, null);
        }
    }

    public record SearchAddressAction(String candidateId) implements Result {
    }

    public record NoAction(String candidateId) implements Result {
    }
}
