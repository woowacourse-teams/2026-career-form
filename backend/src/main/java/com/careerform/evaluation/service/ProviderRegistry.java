package com.careerform.evaluation.service;

import java.net.URI;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import io.github.resilience4j.retry.Retry;
import lombok.RequiredArgsConstructor;

import com.careerform.evaluation.domain.ProviderChange.Action;
import com.careerform.evaluation.domain.ProviderChange;
import com.careerform.evaluation.domain.ProviderRegistration;
import com.careerform.evaluation.dto.request.ProviderRegistrationRequest;
import com.careerform.evaluation.exception.ProviderRejected.Code;
import com.careerform.evaluation.exception.ProviderRejected;
import com.careerform.evaluation.repository.ProviderRegistrationStore;
import com.careerform.evaluation.service.EvaluationProviders.Provider;
import com.careerform.ai.openai.OpenAiChoiceSettings.Protocol;
import com.careerform.ai.openai.OpenAiTransport;
import com.careerform.ai.openai.OpenAiChoiceClient;
import com.careerform.ai.openai.OpenAiChoiceModel;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.openai.OpenAiChoiceSettings;
import com.careerform.ai.policy.RetryingChoiceModel;
import com.careerform.formanalysis.ai.provider.openai.OpenAiChoicePrompt;

/**
 * 화면에서 등록한 OpenAI 호환 공급자를 검증해 저장하고 평가 공급자로 만든다. 주소는 저장할 때와 모델을 만들 때마다
 * {@link EndpointPolicy}로 확인하고, 키 원문은 키 묶음에서 전송부로만 넘긴다. 제품의 공급자 선택과는 무관하다.
 */
@RequiredArgsConstructor
public final class ProviderRegistry {
    private static final Set<String> RESERVED = Set.of("jev", "openai");
    private static final int MAX_MODELS = 10;
    private static final int MAX_MODEL_NAME = 80;

    /** 주소·키·시간 제한으로 HTTP 전송을 만든다. 실제 서버는 {@link OpenAiChoiceModel#http(URI, String, int)}. */
    @FunctionalInterface
    public interface TransportFactory {
        OpenAiTransport create(URI endpoint, String key, int timeoutMs);
    }

    private final ProviderRegistrationStore store;
    private final EndpointPolicy policy;
    private final ProviderKeys keys;
    private final Clock clock;
    private final TransportFactory transports;
    private final ModelCallObserver observer;
    /** 등록한 공급자를 부를 때 거는 재시도. 서비스와 같은 규칙이다. */
    private final Retry retry;

    /** 키 묶음의 이름과 그 키를 보낼 수 있는 호스트. 화면에서 고를 수 있는 키다. 키 원문은 없다. */
    public Map<String, Set<String>> keyHosts() {
        Map<String, Set<String>> hosts = new TreeMap<>();
        keys.names().forEach(name -> hosts.put(name, keys.hosts(name)));
        return hosts;
    }

    public List<ProviderRegistration> list() {
        return store.list();
    }

    public List<ProviderChange> changes(String name) {
        return store.changes(name);
    }

    /** 새로 등록하거나 같은 이름의 등록을 바꾼다. 저장하면 다시 켜진다. */
    public synchronized ProviderRegistration save(ProviderRegistrationRequest input, String by) {
        ProviderRegistration next = validate(input, by);
        Optional<ProviderRegistration> previous = store.find(next.name());
        store.save(next);
        store.appendChange(new ProviderChange(next.name(),
            previous.isEmpty() ? Action.CREATED : Action.UPDATED, by, next.updatedAt(),
            summary(previous.map(this::describe).orElse(Map.of()), describe(next))));
        return next;
    }

    public synchronized ProviderRegistration disable(String name, String by) {
        ProviderRegistration current = store.find(name)
            .orElseThrow(() -> new ProviderRejected(Code.UNKNOWN_PROVIDER));
        ProviderRegistration disabled = new ProviderRegistration(current.name(), current.baseUrl(), current.keyName(),
            current.models(), current.format(), current.reasoningEffort(), current.timeoutMs(), current.minConfidence(),
            false, by, clock.instant());
        store.save(disabled);
        store.appendChange(new ProviderChange(name, Action.DISABLED, by, disabled.updatedAt(), "enabled=false"));
        return disabled;
    }

    /** 켜진 등록을 평가 공급자로. 주소는 모델을 만들 때 다시 확인한다. */
    public List<Provider> providers() {
        List<Provider> providers = new ArrayList<>();
        for (ProviderRegistration registration : store.list()) {
            if (!registration.enabled()) {
                continue;
            }
            OpenAiChoiceModel promptOnly = model(registration, registration.models().getFirst(), body -> {
                throw new IllegalStateException("프롬프트 기록 전용");
            }, ModelCallObserver.NONE);
            providers.add(Provider.of(registration.name(), registration.models(),
                settings(registration), List.of(promptOnly),
                name -> new RetryingChoiceModel(connect(registration, name), retry)));
        }
        return providers;
    }

    /** 실행 기록에 남기는 설정. 재시도 횟수는 실제로 거는 재시도에서 읽는다. */
    private SortedMap<String, String> settings(ProviderRegistration registration) {
        SortedMap<String, String> settings = registration.settings();
        settings.put("rate-limit-retries", String.valueOf(retry.getRetryConfig().getMaxAttempts() - 1));
        return settings;
    }

    private OpenAiChoiceModel connect(ProviderRegistration registration, String model) {
        URI endpoint = policy.endpoint(registration.baseUrl(), registration.keyName());
        String key = registration.keyName() == null ? null : keys.secret(registration.keyName())
            .orElseThrow(() -> new ProviderRejected(Code.UNKNOWN_KEY));
        return model(registration, model, transports.create(endpoint, key, registration.timeoutMs()), observer);
    }

    private static OpenAiChoiceModel model(
        ProviderRegistration registration,
        String model,
        OpenAiTransport transport,
        ModelCallObserver observer
    ) {
        OpenAiChoiceSettings settings = new OpenAiChoiceSettings(OpenAiChoicePrompt.SYSTEM_PROMPT,
            Protocol.of(registration.name(), registration.format(), registration.reasoningEffort()), model,
            registration.minConfidence(), null);
        return new OpenAiChoiceModel(new OpenAiChoiceClient(transport, settings, observer));
    }

    private ProviderRegistration validate(ProviderRegistrationRequest input, String by) {
        if (input == null || input.name() == null || !ProviderKeys.NAME.matcher(input.name()).matches()
            || input.format() == null || input.models() == null || input.models().isEmpty()
            || input.models().size() > MAX_MODELS || input.timeoutMs() < 1000 || input.timeoutMs() > 120_000
            || !(input.minConfidence() >= 0 && input.minConfidence() <= 1)
            || (input.reasoningEffort() != null && !input.reasoningEffort().matches("^[a-z]{1,16}$"))
            || input.models().stream().anyMatch(model -> model == null || model.isBlank()
                || model.length() > MAX_MODEL_NAME || !model.matches("^[A-Za-z0-9._:/-]+$"))
            || input.models().stream().distinct().count() != input.models().size()) {
            throw new ProviderRejected(Code.INVALID);
        }
        if (RESERVED.contains(input.name())) {
            throw new ProviderRejected(Code.RESERVED_NAME);
        }
        String keyName = input.keyName() == null || input.keyName().isBlank() ? null : input.keyName();
        policy.endpoint(input.baseUrl(), keyName);
        return new ProviderRegistration(input.name(), input.baseUrl().trim(), keyName, input.models(), input.format(),
            input.reasoningEffort(), input.timeoutMs(), input.minConfidence(), true, by, clock.instant());
    }

    private Map<String, String> describe(ProviderRegistration registration) {
        SortedMap<String, String> values = settings(registration);
        values.put("models", String.join(",", registration.models()));
        values.put("enabled", String.valueOf(registration.enabled()));
        return values;
    }

    private static String summary(Map<String, String> before, Map<String, String> after) {
        return new TreeSet<>(after.keySet()).stream()
            .filter(key -> !Objects.equals(before.get(key), after.get(key)))
            .map(key -> before.containsKey(key) ? key + "=" + before.get(key) + "→" + after.get(key)
                : key + "=" + after.get(key))
            .collect(Collectors.joining(", "));
    }
}
