package com.careerform.formanalysis.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver;
import com.careerform.formanalysis.adapter.field.application.resolver.FieldMappingResolver;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.common.exception.AnalysisFailedException;
import com.careerform.formanalysis.ai.provider.openai.client.OpenAiClient;
import com.careerform.formanalysis.ai.provider.jev.client.JevClient;

@SpringBootTest(properties = {
    "spring.mongodb.uri=mongodb://localhost/career-form-test",
    "career-form.analysis.enabled=true",
    "career-form.analysis.provider=openai",
    "career-form.analysis.search-provider=openai",
    "spring.ai.openai.api-key=synthetic-test-key"
})
class RoleRoutedInteractionContextTest {
    @Autowired ApplicationContext context;
    @Autowired InteractionAnalyzer analyzer;
    @MockitoBean OpenAiClient openai;
    @MockitoBean JevClient jev;

    @Test
    void registersOnlyTheRoutedInteractionProviderWithoutStaticAnalysisResolvers() {
        assertThat(context.getBeansOfType(PreparationResolver.class)).isEmpty();
        assertThat(context.getBeansOfType(FieldMappingResolver.class)).isEmpty();
        assertThat(context.getBeansOfType(InteractionAnalyzer.class)).hasSize(1);
    }

    @Test
    void sendsSearchRolesToConfiguredSearchProviderAndCalendarRolesToDefaultJev() {
        var calendars = List.of(Role.CALENDAR_OPENER, Role.CALENDAR_YEAR_TRIGGER, Role.CALENDAR_YEAR_CONTROL,
            Role.CALENDAR_MONTH_CONTROL, Role.CALENDAR_DAY_CONTROL, Role.CALENDAR_NAVIGATION, Role.CALENDAR_APPLY);
        when(jev.choose(any(), any())).thenAnswer(call -> {
            Map<String, JevClient.Choice> questions = call.getArgument(1);
            assertThat(questions.keySet()).containsExactlyInAnyOrderElementsOf(calendars.stream().map(Enum::name).toList());
            return questions.keySet().stream().collect(java.util.stream.Collectors.toMap(id -> id, id -> JevClient.ABSTAIN));
        });
        when(openai.generate(anyString(), any(), any())).thenAnswer(call -> {
            InteractionAnalyzer.Batch batch = call.getArgument(1);
            assertThat(batch.decisions()).extracting(InteractionAnalyzer.Decision::role)
                .containsExactly(Role.SEARCH_POPUP_OPENER, Role.SEARCH_QUERY_INPUT, Role.SEARCH_SUBMIT,
                    Role.SEARCH_RESULT_CONTAINER, Role.SEARCH_RESULT_ITEM, Role.SEARCH_RESULT_ACTION);
            return JsonMapper.builder().build().convertValue(Map.of("schemaVersion", 2, "selections", List.of(),
                "abstentions", batch.decisions().stream().map(d -> Map.of("decisionId", d.decisionId(), "role", d.role())).toList()),
                (Class<?>) call.getArgument(2));
        });
        var searches = List.of(Role.SEARCH_POPUP_OPENER, Role.SEARCH_QUERY_INPUT, Role.SEARCH_SUBMIT,
            Role.SEARCH_RESULT_CONTAINER, Role.SEARCH_RESULT_ITEM, Role.SEARCH_RESULT_ACTION);
        var decisions = java.util.stream.Stream.concat(searches.stream(), calendars.stream()).map(role ->
            new InteractionAnalyzer.Decision(role.name(), role, "education.university.schoolName", List.of())).toList();
        var result = analyzer.decide(new InteractionAnalyzer.Batch(2, decisions));
        assertThat(result.results()).hasSize(decisions.size()).allMatch(r -> r instanceof InteractionAnalyzer.Abstained);
        assertThat(result.results()).extracting(InteractionAnalyzer.Result::decisionId)
            .containsExactlyElementsOf(decisions.stream().map(InteractionAnalyzer.Decision::decisionId).toList());
    }

    @Test
    void doesNotFallbackToOpenAiWhenJevCalendarFails() {
        when(jev.choose(any(), any())).thenThrow(new AnalysisFailedException("synthetic unavailable"));
        assertThatThrownBy(() -> analyzer.decide(new InteractionAnalyzer.Batch(2, List.of(
            new InteractionAnalyzer.Decision("calendar", Role.CALENDAR_OPENER,
                "education.university.startDate", List.of())))))
            .isInstanceOf(AnalysisFailedException.class);
        verifyNoInteractions(openai);
    }

    @Test
    void rejectsAnOpenAiResponseClaimingADecisionAssignedToJev() {
        when(openai.generate(anyString(), any(), any())).thenAnswer(call ->
            JsonMapper.builder().build().convertValue(Map.of("schemaVersion", 2, "selections", List.of(),
                "abstentions", List.of(Map.of("decisionId", "calendar", "role", "CALENDAR_OPENER"))),
                (Class<?>) call.getArgument(2)));
        assertThatThrownBy(() -> analyzer.decide(new InteractionAnalyzer.Batch(2, List.of(
            new InteractionAnalyzer.Decision("search", Role.SEARCH_RESULT_ITEM,
                "education.university.schoolName", List.of()),
            new InteractionAnalyzer.Decision("calendar", Role.CALENDAR_OPENER,
                "education.university.startDate", List.of())))))
            .isInstanceOf(AnalysisFailedException.class);
        verifyNoInteractions(jev);
    }
}
