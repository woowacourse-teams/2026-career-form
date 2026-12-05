package com.careerform.formanalysis.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver;
import com.careerform.formanalysis.adapter.field.application.resolver.FieldMappingResolver;
import com.careerform.formanalysis.generic.field.application.port.FieldAnalyzer;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer;
import com.careerform.formanalysis.ai.provider.AnalysisProviderRegistry;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceFieldAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceSectionAnalyzer;
import com.careerform.formanalysis.ai.provider.openai.client.OpenAiClient;

@SpringBootTest(properties = {
    "spring.mongodb.uri=mongodb://localhost/career-form-test",
    "career-form.analysis.enabled=true",
    "career-form.analysis.provider=jev",
    "career-form.analysis.jev.api-key=synthetic-test-key",
    "career-form.analysis.jev.data-policy-reviewed=false"
})
@DisplayName("Jev 분석 공급자 컨텍스트")
class JevProviderContextTest {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("JEV 모델 묶음 하나만 등록하고 세 분석을 모두 그 모델로 구성한다")
    void configuresEveryAnalyzerFromTheJevModel() {
        assertThat(context.getBean(AnalysisProviderRegistry.class).providers()).containsExactly("jev");
        assertThat(context.getBeansOfType(SectionAnalyzer.class).values()).singleElement()
            .isInstanceOf(ChoiceSectionAnalyzer.class);
        assertThat(context.getBeansOfType(FieldAnalyzer.class).values()).singleElement()
            .isInstanceOf(ChoiceFieldAnalyzer.class);
        assertThat(context.getBeansOfType(InteractionAnalyzer.class).values()).singleElement()
            .isInstanceOf(ChoiceInteractionAnalyzer.class);
    }

    @Test
    @DisplayName("정적 분석 AI 구현과 OpenAI 클라이언트는 두지 않는다")
    void registersNoStaticAnalysisAiOrOpenAiClient() {
        assertThat(context.getBeansOfType(FieldMappingResolver.class)).isEmpty();
        assertThat(context.getBeansOfType(PreparationResolver.class)).isEmpty();
        assertThat(context.getBeansOfType(OpenAiClient.class)).isEmpty();
    }
}
