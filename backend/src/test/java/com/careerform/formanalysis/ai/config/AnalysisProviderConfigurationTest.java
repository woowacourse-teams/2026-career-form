package com.careerform.formanalysis.ai.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import com.careerform.formanalysis.ai.config.AnalysisProviderConfiguration;
import com.careerform.formanalysis.ai.config.AnalysisProviderEnvironment;
import com.careerform.formanalysis.ai.config.AnalysisProviderSelection;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.ai.provider.AnalysisProvider;
import com.careerform.formanalysis.ai.provider.AnalysisProviderRegistry;
import com.careerform.formanalysis.ai.analyzer.RoleRoutedInteractionAnalyzer;

class AnalysisProviderConfigurationTest {

    @Test
    void usesLegacyEnableWhenTheNewSettingIsAbsent() {
        AnalysisProviderSelection selection = AnalysisProviderSelection.from(
            environment("career-form.llm.enabled", "true")
        );

        assertThat(selection.enabled()).isTrue();
        assertThat(selection.provider()).isEqualTo("jev");
        assertThat(selection.searchProvider()).isEqualTo("jev");
        assertThat(selection.calendarProvider()).isEqualTo("jev");
    }

    @Test
    void inheritsJevDefaultWhenInteractionOverridesAreBlank() {
        AnalysisProviderSelection selection = AnalysisProviderSelection.from(environment(
            "career-form.analysis.enabled", "true",
            "career-form.analysis.search-provider", "",
            "career-form.analysis.calendar-provider", " "
        ));

        assertThat(selection.provider()).isEqualTo("jev");
        assertThat(selection.searchProvider()).isEqualTo("jev");
        assertThat(selection.calendarProvider()).isEqualTo("jev");
        assertThat(selection.uses("openai")).isFalse();
        assertThat(selection.splitInteractions()).isFalse();
    }

    @Test
    void inheritsInteractionProvidersFromBaseWhenOverridesAreAbsent() {
        AnalysisProviderSelection selection = AnalysisProviderSelection.from(environment(
            "career-form.analysis.enabled", "true",
            "career-form.analysis.provider", "openai"
        ));

        assertThat(selection.searchProvider()).isEqualTo("openai");
        assertThat(selection.calendarProvider()).isEqualTo("openai");
        assertThat(selection.splitInteractions()).isFalse();
    }

    @Test
    void selectsCalendarProviderIndependentlyFromBaseAndSearchProviders() {
        AnalysisProviderSelection selection = AnalysisProviderSelection.from(environment(
            "career-form.analysis.enabled", "true",
            "career-form.analysis.provider", "openai",
            "career-form.analysis.search-provider", "openai",
            "career-form.analysis.calendar-provider", "jev"
        ));

        assertThat(selection.provider()).isEqualTo("openai");
        assertThat(selection.searchProvider()).isEqualTo("openai");
        assertThat(selection.calendarProvider()).isEqualTo("jev");
        assertThat(selection.uses("openai")).isTrue();
        assertThat(selection.uses("jev")).isTrue();
        assertThat(selection.splitInteractions()).isTrue();
    }

    @Test
    void rejectsConflictingLegacyAndNewEnableSettings() {
        assertThatThrownBy(() -> AnalysisProviderSelection.from(environment(
            "career-form.analysis.enabled", "true",
            "career-form.llm.enabled", "false"
        ))).isInstanceOf(IllegalStateException.class)
            .hasMessage("Conflicting analysis enable settings");
    }

    @Test
    void rejectsAnUnknownProviderBeforeCreatingProviders() {
        assertThatThrownBy(() -> AnalysisProviderSelection.from(environment(
            "career-form.analysis.provider", "not a name!"
        ))).isInstanceOf(IllegalStateException.class)
            .hasMessage("Unsupported analysis provider");
    }

    @Test
    void rejectsAnUnknownSearchProviderRatherThanSilentlyUsingTheBaseProvider() {
        assertThatThrownBy(() -> AnalysisProviderSelection.from(environment(
            "career-form.analysis.provider", "openai",
            "career-form.analysis.search-provider", "not a name!"
        ))).isInstanceOf(IllegalStateException.class)
            .hasMessage("Unsupported search provider");
    }

    @Test
    void rejectsAnUnknownCalendarProviderRatherThanSilentlyUsingTheBaseProvider() {
        assertThatThrownBy(() -> AnalysisProviderSelection.from(environment(
            "career-form.analysis.provider", "openai",
            "career-form.analysis.calendar-provider", "not a name!"
        ))).isInstanceOf(IllegalStateException.class)
            .hasMessage("Unsupported calendar provider");
    }

    @Test
    void preservesConfiguredOpenAiTimeoutWhilePinningRetriesToZero() {
        MockEnvironment environment = environment(
            "career-form.analysis.enabled", "true",
            "career-form.analysis.provider", "openai",
            "spring.ai.openai.timeout", "45s"
        );

        new AnalysisProviderEnvironment().postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("spring.ai.openai.timeout")).isEqualTo("45s");
        assertThat(environment.getProperty("spring.ai.openai.max-retries")).isEqualTo("0");
    }

    @Test
    void forcesOpenAiRetriesToZeroWhenAnExplicitRetryValueIsConfigured() {
        MockEnvironment environment = environment(
            "career-form.analysis.enabled", "true",
            "career-form.analysis.provider", "openai",
            "spring.ai.openai.timeout", "30s",
            "spring.ai.openai.max-retries", "9"
        );

        new AnalysisProviderEnvironment().postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("spring.ai.openai.max-retries")).isEqualTo("0");
    }

    @Test
    void turnsOnOnlyTheClientStarterSwitchesOfSelectedProviders() {
        MockEnvironment disabled = environment("career-form.analysis.enabled", "false");
        MockEnvironment jev = environment(
            "career-form.analysis.enabled", "true",
            "career-form.analysis.provider", "jev"
        );
        MockEnvironment split = environment(
            "career-form.analysis.enabled", "true",
            "career-form.analysis.provider", "jev",
            "career-form.analysis.calendar-provider", "openai",
            "spring.ai.openai.timeout", "30s"
        );

        for (MockEnvironment environment : new MockEnvironment[] {disabled, jev, split}) {
            new AnalysisProviderEnvironment().postProcessEnvironment(environment, new SpringApplication());
        }

        assertThat(disabled.getProperty("career-form.ai.jev.enabled")).isEqualTo("false");
        assertThat(disabled.getProperty("career-form.ai.openai.enabled")).isEqualTo("false");
        assertThat(jev.getProperty("career-form.ai.jev.enabled")).isEqualTo("true");
        assertThat(jev.getProperty("career-form.ai.openai.enabled")).isEqualTo("false");
        assertThat(split.getProperty("career-form.ai.jev.enabled")).isEqualTo("true");
        assertThat(split.getProperty("career-form.ai.openai.enabled")).isEqualTo("true");
    }

    @Test
    void keepsOpenAiAutoConfigurationDisabledForDisabledAndJevAnalysis() {
        for (MockEnvironment environment : new MockEnvironment[] {
            environment("career-form.analysis.enabled", "false"),
            environment(
                "career-form.analysis.enabled", "true",
                "career-form.analysis.provider", "jev"
            )
        }) {
            new AnalysisProviderEnvironment().postProcessEnvironment(environment, new SpringApplication());

            assertThat(environment.getProperty("spring.ai.model.chat")).isEqualTo("none");
            assertThat(environment.getProperty("spring.ai.chat.client.enabled")).isEqualTo("false");
            assertThat(environment.getProperty("spring.ai.openai.max-retries")).isEqualTo("0");
        }
    }

    @Test
    void acceptsOpenAiTimeoutsInsideTheAnalysisBudget() {
        for (String timeout : new String[] {"1ms", "59999ms", "PT0.001S", "PT59.999S"}) {
            MockEnvironment environment = environment(
                "career-form.analysis.enabled", "true",
                "career-form.analysis.provider", "openai",
                "spring.ai.openai.timeout", timeout
            );

            new AnalysisProviderEnvironment().postProcessEnvironment(environment, new SpringApplication());

            assertThat(environment.getProperty("spring.ai.openai.timeout")).isEqualTo(timeout);
        }
    }

    @Test
    void rejectsInvalidOpenAiTimeoutsWithoutExposingTheirValues() {
        for (String timeout : new String[] {
            "0", "-1ms", "60s", "61s", "private-malformed-timeout-marker",
            "PT999999999999999999999999999999999999999999999999999999S"
        }) {
            MockEnvironment environment = environment(
                "career-form.analysis.enabled", "true",
                "career-form.analysis.provider", "openai",
                "spring.ai.openai.timeout", timeout
            );

            assertThatThrownBy(() -> new AnalysisProviderEnvironment()
                .postProcessEnvironment(environment, new SpringApplication()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Invalid OpenAI analysis timeout")
                .hasNoCause();
        }
    }

    @Test
    void acceptsAWellFormedProviderNameThatOnlyTheRegistryCanConfirm() {
        AnalysisProviderSelection selection = AnalysisProviderSelection.from(environment(
            "career-form.analysis.enabled", "true",
            "career-form.analysis.provider", "claude"
        ));

        assertThat(selection.provider()).isEqualTo("claude");
        assertThat(selection.sectionProvider()).isEqualTo("jev");
        assertThat(selection.fieldProvider()).isEqualTo("jev");
    }

    @Test
    void rejectsEnabledConfigurationWhenTheInteractionModelIsNotRegistered() {
        assertThatThrownBy(() -> new AnalysisProviderConfiguration().interactionAnalyzer(
            new AnalysisProviderSelection(true, "jev"), new AnalysisProviderRegistry(List.of())))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Incomplete or mixed analysis provider configuration");
    }

    @Test
    void rejectsRoleRoutingWhenOneRoutedModelIsNotRegistered() {
        AnalysisProviderRegistry registry = new AnalysisProviderRegistry(List.of(provider("openai", batch -> null)));

        assertThatThrownBy(() -> new AnalysisProviderConfiguration().interactionAnalyzer(
            new AnalysisProviderSelection(true, "openai", "openai", "jev"), registry))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Incomplete or mixed analysis provider configuration");
    }

    @Test
    void rejectsTwoModelsWithTheSameName() {
        assertThatThrownBy(() -> new AnalysisProviderRegistry(List.of(provider("jev", batch -> null), provider("jev", batch -> null))))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Duplicate analysis provider: jev");
    }

    @Test
    void selectsANewlyRegisteredModelByNameWithoutOtherChanges() {
        InteractionAnalyzer claude = batch -> null;
        AnalysisProviderRegistry registry = new AnalysisProviderRegistry(List.of(provider("jev", batch -> null), provider("claude", claude)));

        assertThat(new AnalysisProviderConfiguration().interactionAnalyzer(
            new AnalysisProviderSelection(true, "claude"), registry)).isSameAs(claude);
        assertThat(new AnalysisProviderConfiguration().interactionAnalyzer(
            new AnalysisProviderSelection(true, "jev", "claude", "jev"), registry))
            .isInstanceOf(RoleRoutedInteractionAnalyzer.class);
    }

    @Test
    void createsNoAnalyzerWhenAnalysisIsDisabledOrTheModelDoesNotProvideIt() {
        AnalysisProviderConfiguration configuration = new AnalysisProviderConfiguration();
        AnalysisProviderRegistry registry = new AnalysisProviderRegistry(List.of(provider("openai", batch -> null)));
        AnalysisProviderSelection disabled = new AnalysisProviderSelection(false, "openai");
        AnalysisProviderSelection enabled = new AnalysisProviderSelection(true, "openai");

        assertThat(configuration.interactionAnalyzer(disabled, registry)).isNull();
        assertThat(configuration.sectionAnalyzer(disabled, registry)).isNull();
        assertThat(configuration.sectionAnalyzer(enabled, registry)).isNull();
        assertThat(configuration.fieldAnalyzer(enabled, registry)).isNull();
    }

    private static AnalysisProvider provider(String name, InteractionAnalyzer interaction) {
        return new AnalysisProvider() {
            @Override
            public String provider() {
                return name;
            }

            @Override
            public Optional<InteractionAnalyzer> interaction() {
                return Optional.of(interaction);
            }
        };
    }

    private static MockEnvironment environment(String... properties) {
        MockEnvironment environment = new MockEnvironment();
        for (int index = 0; index < properties.length; index += 2) {
            environment.setProperty(properties[index], properties[index + 1]);
        }
        return environment;
    }
}
