package com.careerform.formanalysis.generic.field.domain.sitepolicy;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 사이트 하나의 칸별 결정. 만들어진 뒤 바뀌지 않는다.
 *
 * @param generation 사이트 세대. 사이트를 지우고 다시 모으면 오른다
 * @param version 결정 버전. 결정이 바뀔 때마다 오른다
 * @param bySignature 칸 서명별 결정
 */
public record SiteDecisions(long generation, long version, Map<String, FieldDecision> bySignature) {

    private static final SiteDecisions NONE = new SiteDecisions(0, 0, Map.of());

    public SiteDecisions {
        bySignature = Map.copyOf(bySignature);
    }

    public static SiteDecisions of(long generation, long version, Map<String, FieldDecision> bySignature) {
        return new SiteDecisions(generation, version, bySignature);
    }

    /** 정책이 없는 사이트. */
    public static SiteDecisions none() {
        return NONE;
    }

    /** 지운 사이트. 결정 없이 버전만 남겨 그보다 낮은 버전의 정책이 다시 들어오지 못하게 한다. */
    public static SiteDecisions emptied(long generation, long version) {
        return new SiteDecisions(generation, version, Map.of());
    }

    public boolean newerThan(SiteDecisions other) {
        if (generation != other.generation) {
            return generation > other.generation;
        }
        return version > other.version;
    }

    public Optional<FieldDecision> of(String signature) {
        return Optional.ofNullable(bySignature.get(signature));
    }

    /** 이 사이트의 결정에 든 프로필 항목 이름. */
    public Set<String> profileFieldKeys() {
        return bySignature.values().stream()
            .flatMap(decision -> decision.profileFieldKeys().stream())
            .collect(Collectors.toUnmodifiableSet());
    }
}
