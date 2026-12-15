package com.careerform.formanalysis.ai.provider.jev;

import java.util.Map;
import java.util.Optional;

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
import com.careerform.ai.policy.RetryPolicy;

/** 서킷 테스트용 가짜 공급자. 정해 둔 상태 코드로 답하고 보낸 횟수를 센다. JEV는 A를, Decider는 B를 고른다. */
final class ModelCircuitFakes {

    static final Map<String, Question> QUESTIONS = Map.of("q",
        Question.of("pick", Map.of("A", "a", "B", "b", ChoiceModel.ABSTAIN, "none")));

    private ModelCircuitFakes() {
    }

    static JevChoiceModel jev(Provider provider) {
        JevSettings settings = new JevSettings("key", "jev-test", 1000, 0.8, true, RetryPolicy.none(), null, null);
        JevTransport transport = body -> JevTransport.Reply.of(provider.nextStatus(), provider.body("A"));
        return new JevChoiceModel(new JevClient(transport, settings, null, null));
    }

    static DeciderChoiceModel decider(Provider provider) {
        DeciderSettings settings = new DeciderSettings("pplx-decider-v1.3", 0.8, RetryPolicy.none());
        DeciderTransport transport =
            body -> new DeciderTransport.Reply(provider.nextStatus(), provider.body("B"), Optional.empty());
        return new DeciderChoiceModel(new DeciderClient(transport, settings, delay -> { }, ModelCallObserver.NONE));
    }

    static final class Provider {

        private int status = 200;
        private String errorBody = "{}";
        private int calls;

        void respond(int nextStatus) {
            respond(nextStatus, "{}");
        }

        void respond(int nextStatus, String nextErrorBody) {
            status = nextStatus;
            errorBody = nextErrorBody;
        }

        void reset() {
            respond(200);
            calls = 0;
        }

        int calls() {
            return calls;
        }

        private int nextStatus() {
            calls++;
            return status;
        }

        private String body(String choice) {
            if (status != 200) {
                return errorBody;
            }
            String other = "A".equals(choice) ? "B" : "A";
            return "{\"model\":\"m\",\"answers\":{\"q\":{\"type\":\"choice\",\"choice\":\"" + choice
                + "\",\"confidence\":0.9,\"probabilities\":{\"" + choice + "\":0.9,\"" + other
                + "\":0.05,\"ABSTAIN\":0.05}}},\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}";
        }
    }
}
