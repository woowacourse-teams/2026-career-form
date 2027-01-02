package com.careerform.quality.service.review;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.Field;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.application.port.PolicyLookup;
import com.careerform.formanalysis.generic.field.application.port.Reasked;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.binding.Binding;
import com.careerform.formanalysis.generic.field.domain.decision.Inference;
import com.careerform.formanalysis.generic.field.domain.signature.FieldSignatures;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.SiteDecisions;

/** 테스트에서 칸 매칭이 끝난 요청 하나를 짧게 만든다. 값은 모두 가짜다. */
public final class Exchanges {

    public static final ProfileFields PROFILE_FIELDS = new ProfileFields();
    public static final SectionCategories CATEGORIES = new SectionCategories(PROFILE_FIELDS);
    public static final FieldSignatures SIGNATURES = new FieldSignatures(CATEGORIES);

    private final GenericFieldsRequest request;
    private final Map<String, FieldMapping> aiSlot = new HashMap<>();
    private final Map<String, Field> shown = new HashMap<>();
    private final Set<String> completeSections = new HashSet<>();
    private SiteDecisions decisions = SiteDecisions.none();
    private boolean recordable = true;
    private boolean callFailed;
    private Supplier<Reasked> reask = () -> new Reasked(Map.of(), Set.of(), 0);

    private Exchanges(GenericFieldsRequest request) {
        this.request = request;
    }

    public static Exchanges of(GenericFieldsRequest request) {
        return new Exchanges(request);
    }

    /** AI 자리의 답과 응답에 나간 답이 같은 칸. */
    public Exchanges answered(String candidateId, String profileFieldKey, double confidence) {
        return ai(candidateId, profileFieldKey, null, confidence).shown(candidateId, profileFieldKey, null, null);
    }

    public Exchanges ai(String candidateId, String profileFieldKey, Binding binding, double confidence) {
        aiSlot.put(candidateId, new FieldMapping(profileFieldKey, confidence, true, null, binding));
        return this;
    }

    public Exchanges shown(String candidateId, String profileFieldKey, Binding binding, Inference inference) {
        shown.put(candidateId, new Field(candidateId, profileFieldKey, 0.9, true, null, null, null, null, binding,
            inference));
        return this;
    }

    public Exchanges complete(String... sectionIds) {
        completeSections.addAll(List.of(sectionIds));
        return this;
    }

    public Exchanges decisions(SiteDecisions decisions) {
        this.decisions = decisions;
        return this;
    }

    public Exchanges notRecordable() {
        this.recordable = false;
        return this;
    }

    public Exchanges callFailed() {
        this.callFailed = true;
        return this;
    }

    /** 감시가 요청 전체를 AI에 다시 물었을 때 돌려줄 답. 정하지 않으면 어느 섹션도 완답이 아닌 빈 답이다. */
    public Exchanges reask(Supplier<Reasked> reask) {
        this.reask = reask;
        return this;
    }

    public Exchange build() {
        SiteKey site = SiteKey.from(request.site());
        PolicyLookup lookup = recordable
            ? PolicyLookup.of(site, SIGNATURES.of(request), decisions)
            : PolicyLookup.unavailable(site);
        List<Field> fields = new ArrayList<>();
        for (String candidateId : request.fieldCandidateIdsInTraversalOrder()) {
            fields.add(shown.getOrDefault(candidateId, new Field(candidateId, null, 0.0, false, null)));
        }
        return new Exchange(lookup, request, aiSlot, fields, completeSections, callFailed, reask);
    }
}
