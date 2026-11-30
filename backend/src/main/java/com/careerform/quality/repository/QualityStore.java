package com.careerform.quality.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.domain.QualityRecord.Kind;

public interface QualityStore {
    public boolean insert(QualityRecord record);

    public Optional<QualityRecord> find(String id, Instant now);

    public boolean replace(QualityRecord previous, QualityRecord next);

    public List<QualityRecord> list(Query query, Instant now);

    public record Query(
        Kind kind,
        String environment,
        String site,
        String route,
        String version,
        Instant from,
        Instant to,
        long offset,
        int limit,
        Boolean completed
    ) {
        public Query(
            Kind kind,
            String environment,
            String site,
            String route,
            String version,
            Instant from,
            Instant to,
            long offset,
            int limit
        ) {
            this(kind, environment, site, route, version, from, to, offset, limit, null);
        }

        public Query {
            if (kind == null || environment == null || environment.isBlank() || offset < 0
                || limit < 1 || limit > 10001 || (from != null && to != null && !from.isBefore(to))) {
                throw new IllegalArgumentException("Invalid quality query");
            }
        }

        public static Query of(
            Kind kind,
            String environment,
            String site,
            String route,
            String version,
            Instant from,
            Instant to,
            long offset,
            int limit
        ) {
            return new Query(kind, environment, site, route, version, from, to, offset, limit);
        }

        public static Query of(
            Kind kind,
            String environment,
            String site,
            String route,
            String version,
            Instant from,
            Instant to,
            long offset,
            int limit,
            Boolean completed
        ) {
            return new Query(kind, environment, site, route, version, from, to, offset, limit, completed);
        }
    }
}
