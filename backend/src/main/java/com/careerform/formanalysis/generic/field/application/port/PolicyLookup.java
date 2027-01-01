package com.careerform.formanalysis.generic.field.application.port;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldDecision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.SiteDecisions;

/**
 * 요청 하나에 대해 정책에서 읽은 것.
 *
 * @param signatures 칸 식별자별 칸 서명. 기록하지 않는 요청에는 비어 있다
 * @param decisions 그 사이트의 결정. 요청이 끝날 때까지 바뀌지 않는다
 * @param recordable 이 요청을 관측과 감시에 넘겨도 되는지. 정책을 아직 올리지 못했거나 정책을 쓰지 않는 host면 false다
 */
public record PolicyLookup(SiteKey site, Map<String, String> signatures, SiteDecisions decisions, boolean recordable) {

    public PolicyLookup {
        signatures = Map.copyOf(signatures);
    }

    public static PolicyLookup of(SiteKey site, Map<String, String> signatures, SiteDecisions decisions) {
        return new PolicyLookup(site, signatures, decisions, true);
    }

    /** 정책을 보지 않는 요청. AI만으로 답하고 기록하지 않는다. */
    public static PolicyLookup unavailable(SiteKey site) {
        return new PolicyLookup(site, Map.of(), SiteDecisions.none(), false);
    }

    /** 정책이 답을 정해 둔 칸의 식별자. 이 칸은 AI에 묻지 않는다. */
    public Set<String> decidedCandidateIds() {
        return signatures.keySet().stream()
            .filter(candidateId -> decisionOf(candidateId).isPresent())
            .collect(Collectors.toUnmodifiableSet());
    }

    public Optional<FieldDecision> decisionOf(String candidateId) {
        String signature = signatures.get(candidateId);
        if (signature == null) {
            return Optional.empty();
        }
        return decisions.of(signature);
    }
}
