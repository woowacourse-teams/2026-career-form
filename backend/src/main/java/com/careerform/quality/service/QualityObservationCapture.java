package com.careerform.quality.service;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.careerform.quality.domain.QualityCapturedSnapshot;
import com.careerform.quality.service.QualityAsyncService.Observation;
import com.careerform.quality.QualityCollectionService.RequestEvent;
import com.careerform.quality.domain.QualityProjection.Snapshot;

public record QualityObservationCapture(Observation metadata, QualityCapturedSnapshot snapshot) {
    @Override public String toString() { return "QualityObservationCapture[redacted]"; }

    public Observation project(Function<QualityCapturedSnapshot, Snapshot> projector) {
        Snapshot projected = snapshot == null ? null : projector.apply(snapshot);
        RequestEvent original = metadata.event();
        Map<String, Long> reasons = projected == null ? Map.<String, Long>of() : projected.fields().stream()
            .filter(field -> !field.mapped() || !field.eligible())
            .collect(Collectors.toUnmodifiableMap(field -> (field.mapped() ? "WRITE|SERVER_WRITE_UNAVAILABLE|" : "MAPPING|NOT_MAPPED|")
                + field.control(), field -> 1L, Long::sum));
        RequestEvent event = RequestEvent.of(original.operation(), original.status(), original.durationMs(),
            projected == null ? null : projected.counts(), original.calls(), original.routeState(), original.requestId(),
            original.resultState(), reasons);
        return Observation.of(metadata.connection(), metadata.host(), metadata.company(), metadata.greeting(),
            metadata.route(), metadata.policyVersion(), metadata.extension(), metadata.publicLink(), event, projected);
    }
}
