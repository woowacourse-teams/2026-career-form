package com.careerform.formanalysis.ai.provider.jev;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;

import io.github.resilience4j.core.IntervalBiFunction;
import io.github.resilience4j.core.functions.Either;

import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.ai.jev.JevClient;
import com.careerform.ai.jev.JevSettings;
import com.careerform.ai.jev.JevTransport;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.perplexity.DeciderChoiceModel;
import com.careerform.ai.perplexity.DeciderClient;
import com.careerform.ai.perplexity.DeciderSettings;
import com.careerform.ai.perplexity.DeciderTransport;

/** 서킷 테스트용 가짜 공급자. 정해 둔 상태 코드로 답하고 보낸 횟수를 센다. JEV는 A를, Decider는 B를 고른다. */
final class ModelCircuitFakes {

    private static final String TOKEN_LIMIT = "{\"error_type\":\"max_tokens_exceeded\"}";

    static final Map<String, Question> QUESTIONS = Map.of("q",
        Question.of("pick", Map.of("A", "a", "B", "b", ChoiceModel.ABSTAIN, "none")));

    private ModelCircuitFakes() {
    }

    static JevChoiceModel jev(Provider provider) {
        JevSettings settings = new JevSettings("key", "jev-test", 1000, 0.8, true, null, null);
        JevTransport transport = body -> provider.next((status, text) ->
            new JevTransport.Reply(status, text, provider.retryAfter), "A");
        return new JevChoiceModel(new JevClient(transport, settings, null, null));
    }

    static DeciderChoiceModel decider(Provider provider) {
        DeciderSettings settings = new DeciderSettings("pplx-decider-v1.3", 0.8);
        DeciderTransport transport = body -> provider.next((status, text) ->
            new DeciderTransport.Reply(status, text, provider.retryAfter), "B");
        return new DeciderChoiceModel(new DeciderClient(transport, settings, ModelCallObserver.NONE));
    }

    /** 테스트에서 재시도 사이에 실제로 쉬지 않게 한다. 설정의 대기 계산 클래스 자리에 넣는다. */
    public static final class NoWait implements IntervalBiFunction<Object> {

        @Override
        public Long apply(Integer attempt, Either<Throwable, Object> outcome) {
            return 1L;
        }
    }

    static final class Provider {

        private int status = 200;
        private String rejection = "{}";
        private int rejections = Integer.MAX_VALUE;
        private Optional<Duration> retryAfter = Optional.empty();
        private int calls;

        /** 계속 이 상태 코드로 답한다. */
        void respond(int nextStatus) {
            status = nextStatus;
            rejection = "{}";
            rejections = Integer.MAX_VALUE;
            retryAfter = Optional.empty();
        }

        /** 400을 입력 토큰 초과로 답한다. */
        void respondTokenLimit() {
            respond(400);
            rejection = TOKEN_LIMIT;
        }

        /** 처음 {@code times}번만 이 상태 코드로 거절하고 그 뒤로는 200으로 답한다. */
        void reject(int nextStatus, int times) {
            respond(nextStatus);
            rejections = times;
        }

        /** 거절할 때 알려 줄 대기 시간. */
        void retryAfter(Duration wait) {
            retryAfter = Optional.of(wait);
        }

        void reset() {
            respond(200);
            calls = 0;
        }

        int calls() {
            return calls;
        }

        private <T> T next(BiFunction<Integer, String, T> reply, String choice) {
            calls++;
            if (status == 200 || rejections <= 0) {
                return reply.apply(200, answer(choice));
            }
            rejections--;
            return reply.apply(status, rejection);
        }

        private static String answer(String choice) {
            String other = "A".equals(choice) ? "B" : "A";
            return "{\"model\":\"m\",\"answers\":{\"q\":{\"type\":\"choice\",\"choice\":\"" + choice
                + "\",\"confidence\":0.9,\"probabilities\":{\"" + choice + "\":0.9,\"" + other
                + "\":0.05,\"ABSTAIN\":0.05}}},\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}";
        }
    }
}
