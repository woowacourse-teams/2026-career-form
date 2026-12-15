package com.careerform.formanalysis.ai.analyzer.choice;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.ai.model.ChoiceModel.Judgement;

/**
 * 공급자에 보낼 내용이 같은 질문 묶음의 답을 프로세스 안에 둔다. 사용자별 값이 없는 요청에만 써야 한다.
 * 키는 공급자에 보내는 내용(모델 이름, state, 선택 기준)의 해시이고 값은 질문 번호별 선택과 확신도다.
 * 무엇을 한 묶음으로 볼지, 언제 넣을지, 지표 이름은 호출한 쪽이 정한다.
 * 찾기와 넣기를 따로 한다. 값을 만드는 함수를 캐시에 넘기면({@code Cache.get(key, 함수)}) 그 함수가 도는 동안 이 캐시의
 * 다른 쓰기 일부가 막힐 수 있는데, 그 함수 안에서 공급자를 부르게 되기 때문이다. 같은 묶음이 처음에 동시에 오면 각자
 * 공급자를 부른다.
 */
public final class ChoiceAnswerCache {

    /** Map의 키를 정렬해 쓴다. 불변 Map의 순서는 실행마다 달라 그대로 쓰면 같은 내용도 키가 달라진다. */
    private static final JsonMapper CANONICAL = JsonMapper.builder()
        .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build();

    /** 꺼져 있으면 null이다. */
    private final Cache<String, Map<String, Judgement>> answers;
    private final Counter hits;
    private final Counter misses;

    /** @param metricName 적중·실패 카운터 이름. 태그 {@code outcome}은 {@code hit}·{@code miss}다 */
    public ChoiceAnswerCache(
        boolean enabled,
        long maxEntries,
        Duration ttl,
        MeterRegistry registry,
        String metricName,
        Ticker ticker
    ) {
        if (enabled && (maxEntries < 1 || ttl == null || ttl.isZero() || ttl.isNegative() || registry == null
            || metricName == null || metricName.isBlank())) {
            throw new IllegalStateException("Invalid answer cache configuration");
        }
        this.answers = enabled
            ? Caffeine.newBuilder().maximumSize(maxEntries).expireAfterWrite(ttl).ticker(ticker).build()
            : null;
        this.hits = registry == null ? null : registry.counter(metricName, "outcome", "hit");
        this.misses = registry == null ? null : registry.counter(metricName, "outcome", "miss");
    }

    /** 꺼진 캐시. 읽지도 쓰지도 세지도 않는다. 답을 다시 쓰면 안 되는 호출에 쓴다. */
    public static ChoiceAnswerCache disabled() {
        return new ChoiceAnswerCache(false, 0, Duration.ZERO, null, null, Ticker.systemTicker());
    }

    public boolean enabled() {
        return answers != null;
    }

    /** 공급자에 보내는 내용의 SHA-256. 요청마다 달라지는 식별자는 호출한 쪽이 state에서 빼고 넘긴다. */
    public String key(String model, Map<String, Object> state, Map<String, String> criteria) {
        Map<String, Object> sent = new LinkedHashMap<>();
        sent.put("model", model);
        sent.put("state", state);
        sent.put("criteria", criteria);
        try {
            return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(CANONICAL.writeValueAsBytes(sent)));
        }
        catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** 저장된 답이 있으면 돌려주고 없으면 null이다. 켜져 있을 때만 적중과 실패를 센다. */
    public Map<String, Judgement> find(String key) {
        if (answers == null) {
            return null;
        }
        Map<String, Judgement> found = answers.getIfPresent(key);
        (found == null ? misses : hits).increment();
        return found;
    }

    /** 모든 질문에 답을 받은 묶음만 넣는다. 선택과 확신도만 남기고 선택지별 확률은 버린다. */
    public void store(String key, Map<String, Judgement> judgements) {
        if (answers == null) {
            return;
        }
        Map<String, Judgement> kept = new HashMap<>();
        judgements.forEach((questionId, judgement) -> kept.put(questionId,
            Judgement.of(judgement.choice(), judgement.confidence(), Map.of())));
        answers.put(key, Map.copyOf(kept));
    }

    /** 밀린 정리를 끝낸 뒤의 저장 묶음 수. */
    public long size() {
        if (answers == null) {
            return 0;
        }
        answers.cleanUp();
        return answers.estimatedSize();
    }
}
