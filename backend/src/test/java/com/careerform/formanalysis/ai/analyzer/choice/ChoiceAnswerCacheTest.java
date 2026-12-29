package com.careerform.formanalysis.ai.analyzer.choice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.github.benmanes.caffeine.cache.Ticker;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import com.careerform.ai.model.ChoiceModel.Judgement;

class ChoiceAnswerCacheTest {

    private static final String METRIC = "test.answer.cache";

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @Test
    @DisplayName("같은 내용이면 Map 순서가 달라도 같은 키다")
    void keyIgnoresMapOrder() {
        ChoiceAnswerCache cache = new ChoiceAnswerCache(true, 10, Duration.ofMinutes(1), registry, METRIC, Ticker.systemTicker());
        Map<String, Object> first = new LinkedHashMap<>();
        first.put("a", 1);
        first.put("b", 2);
        Map<String, Object> second = new LinkedHashMap<>();
        second.put("b", 2);
        second.put("a", 1);

        assertThat(cache.key("m", first, Map.of("x", "y"))).isEqualTo(cache.key("m", second, Map.of("x", "y")));
        assertThat(cache.key("m", first, Map.of("x", "y"))).isNotEqualTo(cache.key("other", first, Map.of("x", "y")));
    }

    @Test
    @DisplayName("넣은 답을 확률 없이 돌려주고 적중과 실패를 센다")
    void storesAndCountsHitsAndMisses() {
        ChoiceAnswerCache cache = new ChoiceAnswerCache(true, 10, Duration.ofMinutes(1), registry, METRIC, Ticker.systemTicker());
        String key = cache.key("m", Map.of("s", 1), Map.of("A", "a"));

        assertThat(cache.find(key)).isNull();
        cache.store(key, Map.of("q", Judgement.of("A", 0.9, Map.of("A", 0.9, "ABSTAIN", 0.1))));

        assertThat(cache.find(key)).containsExactly(Map.entry("q", Judgement.of("A", 0.9, Map.of())));
        assertThat(cache.size()).isEqualTo(1);
        assertThat(registry.counter(METRIC, "outcome", "hit").count()).isEqualTo(1);
        assertThat(registry.counter(METRIC, "outcome", "miss").count()).isEqualTo(1);
    }

    @Test
    @DisplayName("보관 기한이 지나면 다시 묻는다")
    void expiresAfterTtl() {
        AtomicLong now = new AtomicLong();
        ChoiceAnswerCache cache = new ChoiceAnswerCache(true, 10, Duration.ofMinutes(1), registry, METRIC, now::get);
        String key = cache.key("m", Map.of(), Map.of());
        cache.store(key, Map.of("q", Judgement.of("A", 0.9, Map.of())));

        now.addAndGet(TimeUnit.MINUTES.toNanos(2));

        assertThat(cache.find(key)).isNull();
    }

    @Test
    @DisplayName("꺼진 캐시는 읽지도 쓰지도 세지도 않는다")
    void disabledCacheDoesNothing() {
        ChoiceAnswerCache cache = ChoiceAnswerCache.disabled();
        String key = cache.key("m", Map.of(), Map.of());
        cache.store(key, Map.of("q", Judgement.of("A", 0.9, Map.of())));

        assertThat(cache.enabled()).isFalse();
        assertThat(cache.find(key)).isNull();
        assertThat(cache.size()).isZero();
    }

    @Test
    @DisplayName("켜진 캐시에 크기·기한·지표 저장소가 맞지 않으면 만들지 않는다")
    void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> new ChoiceAnswerCache(true, 0, Duration.ofMinutes(1), registry, METRIC, Ticker.systemTicker()))
            .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new ChoiceAnswerCache(true, 10, Duration.ZERO, registry, METRIC, Ticker.systemTicker()))
            .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new ChoiceAnswerCache(true, 10, Duration.ofMinutes(1), null, METRIC, Ticker.systemTicker()))
            .isInstanceOf(IllegalStateException.class);
    }
}
