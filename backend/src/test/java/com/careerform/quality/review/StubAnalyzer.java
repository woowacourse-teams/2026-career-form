package com.careerform.quality.review;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Item;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.application.port.FieldAnalyzer;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.FieldMappings;

/**
 * 정해 둔 답을 돌려주는 분석기. 실제 분석기처럼 정책이 정한 칸은 묻지 않고, 물은 칸이 있는 섹션만 완답으로 돌려준다.
 * 응답을 만드는 스레드와 감시가 도는 기록 스레드가 함께 부른다.
 */
final class StubAnalyzer implements FieldAnalyzer {

    private static final FieldMapping NO_ANSWER = new FieldMapping(null, 0.0, true, null);

    private final Map<String, FieldMapping> answers = new ConcurrentHashMap<>();
    private final List<Set<String>> partialRequests = new CopyOnWriteArrayList<>();
    private final AtomicInteger wholeRequests = new AtomicInteger();

    StubAnalyzer answer(String candidateId, String profileFieldKey, double confidence) {
        answers.put(candidateId, new FieldMapping(profileFieldKey, confidence, true, null));
        return this;
    }

    /** 요청 전체를 물은 횟수. 정책이 정한 칸이 없는 요청과 감시가 다시 묻는 요청이 여기에 든다. */
    int wholeRequests() {
        return wholeRequests.get();
    }

    /** 정책이 정한 칸을 빼고 물은 요청마다 실제로 물은 칸. */
    List<Set<String>> partialRequests() {
        return List.copyOf(partialRequests);
    }

    @Override
    public FieldMappings resolve(GenericFieldsRequest request) {
        wholeRequests.incrementAndGet();
        return answered(request, Set.of());
    }

    @Override
    public FieldMappings resolveUndecided(GenericFieldsRequest request, Set<String> decidedCandidateIds) {
        FieldMappings answered = answered(request, decidedCandidateIds);
        partialRequests.add(Set.copyOf(answered.mappings().keySet()));
        return answered;
    }

    private FieldMappings answered(GenericFieldsRequest request, Set<String> decidedCandidateIds) {
        Map<String, FieldMapping> mappings = new HashMap<>();
        Set<String> complete = new HashSet<>();
        for (Section section : request.sections()) {
            Set<String> asked = undecided(section, decidedCandidateIds);
            asked.forEach(candidateId -> mappings.put(candidateId, answers.getOrDefault(candidateId, NO_ANSWER)));
            if (!asked.isEmpty()) {
                complete.add(section.sectionId());
            }
        }
        return new FieldMappings(mappings, complete.size(), complete, false);
    }

    private static Set<String> undecided(Section section, Set<String> decidedCandidateIds) {
        List<FieldCandidate> candidates = new ArrayList<>(section.fields());
        if (section.items() != null) {
            section.items().stream().map(Item::fields).forEach(candidates::addAll);
        }
        Set<String> undecided = new LinkedHashSet<>();
        candidates.stream().map(FieldCandidate::candidateId)
            .filter(candidateId -> !decidedCandidateIds.contains(candidateId))
            .forEach(undecided::add);
        return undecided;
    }
}
