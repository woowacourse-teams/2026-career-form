package com.careerform.evaluation.service;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.ai.analyzer.choice.TimeBudget;
import com.careerform.evaluation.domain.CallKind;
import com.careerform.evaluation.domain.CallTarget;
import com.careerform.evaluation.service.EvaluationProviders.Provider;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceFieldAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceSectionAnalyzer;
import com.careerform.formanalysis.ai.config.AnalysisProviderSelection;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.application.service.GenericFieldsService;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest;
import com.careerform.formanalysis.generic.interaction.application.mapper.InteractionAliasMapper;
import com.careerform.formanalysis.generic.interaction.application.service.InteractionDecisionService;
import com.careerform.formanalysis.generic.section.api.dto.request.SectionClassificationRequest;
import com.careerform.formanalysis.generic.section.application.mapper.SectionClassificationMapper;
import com.careerform.formanalysis.generic.section.application.service.SectionClassificationService;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;

/**
 * 저장한 요청을 제품 컨트롤러와 같은 방식으로 읽고(엄격 JSON 매퍼, Bean Validation) 제품 서비스에 넣는다.
 * 제품 서비스는 실행이 고른 공급자·모델의 선택 모델로 조립한 사본이다. 질문 구성과 응답 후처리는 제품 코드
 * 그대로이고 모델 호출만 고른 공급자로 간다. 필드 매핑 사본은 실행 설정의 배치 값을 쓴다.
 */
@RequiredArgsConstructor
public final class ServiceProductCallGateway implements ProductCallGateway {

    /** 공급자·모델·배치 설정으로 범용 칸 분석기를 만든다. */
    @FunctionalInterface
    public interface FieldAnalyzerFactory {
        ChoiceFieldAnalyzer create(ChoiceModel model, int sectionConcurrency, int fieldBatchSize);
    }

    /** 제품 서비스를 조립하는 데 쓰는 공급자 무관 부품. */
    public record ProductParts(
        FormAnalysisRouter router,
        SectionCategories categories,
        InteractionAliasMapper aliasMapper,
        FieldInteractionPolicy interactionPolicy,
        ProfileFields fields,
        FieldAnalyzerFactory fieldAnalyzers
    ) {
        public static ProductParts of(
            FormAnalysisRouter router,
            SectionCategories categories,
            InteractionAliasMapper aliasMapper,
            FieldInteractionPolicy interactionPolicy,
            ProfileFields fields,
            FieldAnalyzerFactory fieldAnalyzers
        ) {
            return new ProductParts(router, categories, aliasMapper, interactionPolicy, fields, fieldAnalyzers);
        }
    }

    private record Services(
        SectionClassificationService classification,
        InteractionDecisionService interactions,
        GenericFieldsService fields
    ) {
    }

    /** 실행 조건: 범주 좁히기 전 호출 구조로 잰다. 제품 코드는 그대로이고 요청만 바꿔 넣는다. */
    public static final String WHOLE_FORM = "whole-form";

    private final JsonMapper mapper;
    private final Validator validator;
    private final EvaluationProviders providers;
    private final ProductParts parts;
    private final Map<String, Services> services = new ConcurrentHashMap<>();

    @Override
    public JsonNode call(CallKind kind, JsonNode request, CallTarget target) {
        Services selected = services(target);
        JsonNode input = kind == CallKind.GENERIC_FIELDS && "1".equals(target.settings().get(WHOLE_FORM))
            ? wholeForm(request) : request;
        Object response = switch (kind) {
            case SECTION_CLASSIFY -> selected.classification().classify(read(request, SectionClassificationRequest.class));
            case INTERACTION_DECISION -> selected.interactions().decide(read(request, InteractionDecisionRequest.class));
            case GENERIC_FIELDS -> selected.fields().analyze(read(input, GenericFieldsRequest.class));
        };
        return mapper.valueToTree(response);
    }

    /**
     * 모든 섹션의 칸(반복 행 포함)을 범주 없는(MIXED) 섹션 하나로 합친다. 범주가 확정되지 않은 섹션은 칸마다 전체 프로필 항목을 묻는다.
     * 칸 ID는 그대로라 정답과 채점은 같다.
     */
    private JsonNode wholeForm(JsonNode request) {
        ArrayNode fields = mapper.createArrayNode();
        request.path("sections").forEach(section -> {
            section.path("fields").forEach(fields::add);
            section.path("items").forEach(item -> item.path("fields").forEach(fields::add));
        });
        ObjectNode section = mapper.createObjectNode().put("sectionId", WHOLE_FORM).put("category", SectionCategories.MIXED);
        section.set("fields", fields);
        ObjectNode merged = ((ObjectNode) request).deepCopy();
        merged.set("sections", mapper.createArrayNode().add(section));
        return merged;
    }

    private <T> T read(JsonNode request, Class<T> type) {
        T value = mapper.treeToValue(request, type);
        Set<ConstraintViolation<T>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException("제품 요청 형식 검증에 실패했습니다: " + type.getSimpleName());
        }
        return value;
    }

    private Services services(CallTarget target) {
        int concurrency = Integer.parseInt(target.settings().getOrDefault("section-concurrency", "3"));
        int batch = Integer.parseInt(target.settings().getOrDefault("field-batch-size", "5"));
        String key = target.provider() + "\u0000" + target.model() + "\u0000" + concurrency + "/" + batch;
        return services.computeIfAbsent(key, ignored -> {
            Provider provider = providers.find(target.provider())
                .filter(found -> found.models().contains(target.model()))
                .orElseThrow(() -> new IllegalStateException("평가 공급자를 찾을 수 없습니다"));
            ChoiceModel model = provider.model().apply(target.model());
            return new Services(
                new SectionClassificationService(
                    Optional.of(new ChoiceSectionAnalyzer(model, parts.categories(), TimeBudget.unlimited())),
                    parts.router(), new SectionClassificationMapper(parts.categories())),
                new InteractionDecisionService(
                    Optional.of(new ChoiceInteractionAnalyzer(model, TimeBudget.unlimited())), parts.router(),
                    parts.aliasMapper(), AnalysisProviderSelection.alwaysEnabled()),
                GenericFieldsService.withoutPolicies(
                    Optional.of(parts.fieldAnalyzers().create(model, concurrency, batch)),
                    parts.router(), parts.interactionPolicy(), parts.fields()));
        });
    }
}
