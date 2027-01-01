package com.careerform.quality.service.review;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Item;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.Field;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.signature.FieldName;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.Sighting;

/**
 * 칸 매칭이 끝난 요청 하나에서 관측에 적을 칸을 고른다. 주 공급자가 모든 질문에 답한 섹션의 칸만 고르고,
 * 화면 글자는 정해진 낱말로 바꾼 이름만 남긴다. 서명이 같은 칸은 하나로 합쳐 요청 하나에 한 번만 세게 한다.
 */
public final class ObservationFold {

    private final Exchange exchange;
    private final Map<String, Field> shown = new LinkedHashMap<>();
    private final Map<String, Seen> bySignature = new LinkedHashMap<>();

    private ObservationFold(Exchange exchange) {
        this.exchange = exchange;
        exchange.fields().forEach(field -> shown.put(field.candidateId(), field));
    }

    public static List<Sighting> sightings(Exchange exchange, SectionCategories categories) {
        ObservationFold fold = new ObservationFold(exchange);
        for (Section section : exchange.request().sections()) {
            fold.seeSection(section, storedCategory(section, categories));
        }
        return fold.bySignature.values().stream().map(Seen::toSighting).toList();
    }

    /**
     * 볼 칸이 있는데 주 공급자가 빠짐없이 답하지 못해 관측하지 않고 넘긴 섹션 수.
     * AI에 묻지 않은 섹션과 정책이 모든 칸을 정한 섹션은 볼 칸이 없으므로 세지 않는다.
     */
    public static long skippedSections(Exchange exchange) {
        ObservationFold fold = new ObservationFold(exchange);
        return exchange.request().sections().stream().filter(fold::skipped).count();
    }

    /** AI 자리의 답을 저장하는 모양으로 바꾼다. 보정하기 전이라 추론 표시가 없다. 감시도 같은 모양으로 견준다. */
    static ReviewAnswer aiAnswer(FieldMapping ai) {
        return ReviewAnswer.of(ai.profileFieldKey(), ReviewAnswer.text(ai.binding()), null);
    }

    private boolean skipped(Section section) {
        return !complete(section) && candidatesOf(section).stream().anyMatch(this::observable);
    }

    private boolean complete(Section section) {
        return exchange.completeSections().contains(section.sectionId());
    }

    private void seeSection(Section section, String category) {
        if (!complete(section)) {
            return;
        }
        String sectionName = FieldName.ofSection(section.displayName());
        candidatesOf(section).stream()
            .filter(this::observable)
            .forEach(candidate -> see(candidate, sectionName, category));
    }

    /** 서명과 두 답이 모두 있고 정책이 정하지 않은 칸. 정책이 정한 칸은 AI에 묻지 않았으므로 답을 세지 않는다. */
    private boolean observable(FieldCandidate candidate) {
        String candidateId = candidate.candidateId();
        return undecided(candidateId) && answered(candidateId);
    }

    /** 서명이 있어 정책에 견줄 수 있는데 정책이 정하지 않은 칸. */
    private boolean undecided(String candidateId) {
        return exchange.lookup().signatures().get(candidateId) != null
            && exchange.lookup().decisionOf(candidateId).isEmpty();
    }

    /** AI 자리의 답과 응답에 나간 답이 모두 있는 칸. */
    private boolean answered(String candidateId) {
        return exchange.aiSlot().get(candidateId) != null && shown.get(candidateId) != null;
    }

    private void see(FieldCandidate candidate, String sectionName, String category) {
        String signature = exchange.lookup().signatures().get(candidate.candidateId());
        FieldMapping ai = exchange.aiSlot().get(candidate.candidateId());
        Field field = shown.get(candidate.candidateId());
        ReviewAnswer aiAnswer = aiAnswer(ai);
        ReviewAnswer shownAnswer = ReviewAnswer.of(field.profileFieldKey(), ReviewAnswer.text(field.binding()),
            ReviewAnswer.text(field.inference()));
        bySignature.computeIfAbsent(signature, ignored -> Seen.of(signature, candidate, sectionName, category))
            .add(aiAnswer, shownAnswer, ai.confidence());
    }

    /**
     * 저장해도 되는 섹션 범주. 요청이 보낸 글자는 화면 글자일 수 있으므로 정해진 범주 이름일 때만 그대로 적고
     * 그 밖의 글자는 NONE으로 적는다. 범주가 없으면 없는 대로 둔다.
     */
    private static String storedCategory(Section section, SectionCategories categories) {
        if (section.category() == null) {
            return null;
        }
        if (categories.contains(section.category())) {
            return section.category();
        }
        return SectionCategories.NONE;
    }

    private static List<FieldCandidate> candidatesOf(Section section) {
        List<FieldCandidate> candidates = new ArrayList<>(section.fields());
        if (section.items() == null) {
            return candidates;
        }
        for (Item item : section.items()) {
            candidates.addAll(item.fields());
        }
        return candidates;
    }

    /** 요청 하나 안에서 서명 하나에 모인 답. */
    private static final class Seen {

        private final String signature;
        private final String name;
        private final String sectionName;
        private final String category;
        private final String control;
        private final Set<ReviewAnswer> aiAnswers = new HashSet<>();
        private final Set<ReviewAnswer> shownAnswers = new HashSet<>();
        private double minConfidence = 1.0;

        private Seen(String signature, String name, String sectionName, String category, String control) {
            this.signature = signature;
            this.name = name;
            this.sectionName = sectionName;
            this.category = category;
            this.control = control;
        }

        private static Seen of(String signature, FieldCandidate candidate, String sectionName, String category) {
            return new Seen(signature, FieldName.of(candidate), sectionName, category, candidate.control().name());
        }

        private void add(ReviewAnswer aiAnswer, ReviewAnswer shownAnswer, double confidence) {
            aiAnswers.add(aiAnswer);
            shownAnswers.add(shownAnswer);
            minConfidence = Math.min(minConfidence, confidence);
        }

        private Sighting toSighting() {
            return new Sighting(signature, name, sectionName, category, control, aiAnswers, shownAnswers,
                minConfidence);
        }
    }
}
