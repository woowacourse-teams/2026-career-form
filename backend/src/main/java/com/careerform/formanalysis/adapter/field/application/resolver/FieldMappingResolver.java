package com.careerform.formanalysis.adapter.field.application.resolver;

import java.util.List;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.common.domain.match.Result;

public interface FieldMappingResolver {

    Resolution resolve(FieldsAnalysisRequest request);

    record Resolution(
        int schemaVersion,
        String snapshotId,
        List<Result> results
    ) {
    }

}
