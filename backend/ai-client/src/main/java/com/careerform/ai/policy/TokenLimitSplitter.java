package com.careerform.ai.policy;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.careerform.ai.model.TokenLimitExceededException;

/**
 * 공급자가 입력 토큰 한도로 거절한 질문 묶음을 반으로 나눠 다시 묻는다. 질문끼리 독립적일 때만 쓸 수 있다.
 * 질문 하나만 남아도 거절되면 그 질문은 호출한 쪽의 마지막 수단에 맡긴다. 입력을 줄이는 방법은 질문을 만든 쪽만 알기 때문이다.
 * 나뉜 묶음의 답은 모두 한 곳에 모으므로, 한 묶음이 끝내 답을 못 받아도 다른 묶음의 답은 남는다.
 */
public final class TokenLimitSplitter {

    private static final Logger log = LoggerFactory.getLogger(TokenLimitSplitter.class);

    private final String logPrefix;

    /** @param logPrefix 나눌 때 남기는 로그 이름 앞부분. 예: {@code GENERIC_FIELDS}면 {@code GENERIC_FIELDS_TOKEN_LIMIT_SPLIT} */
    public TokenLimitSplitter(String logPrefix) {
        this.logPrefix = logPrefix;
    }

    /**
     * 묶음을 묻고 받은 답을 {@code answers}에 더한다.
     *
     * @param call 질문 묶음 하나를 묻는다. 한도를 넘으면 {@link TokenLimitExceededException}을 던진다
     * @param lastResort 질문 하나로도 한도를 넘었을 때 그 질문을 묻는다. 줄 답이 없으면 빈 맵을 돌려준다
     */
    public <Q, A> void ask(
        List<Q> batch,
        Function<List<Q>, Map<String, A>> call,
        Function<Q, Map<String, A>> lastResort,
        Map<String, A> answers
    ) {
        try {
            answers.putAll(call.apply(batch));
        }
        catch (TokenLimitExceededException exceeded) {
            if (batch.size() > 1) {
                int half = (batch.size() + 1) / 2;
                log.warn("{}_TOKEN_LIMIT_SPLIT questions={} halves={}+{}",
                    logPrefix, batch.size(), half, batch.size() - half);
                ask(batch.subList(0, half), call, lastResort, answers);
                ask(batch.subList(half, batch.size()), call, lastResort, answers);
                return;
            }
            answers.putAll(lastResort.apply(batch.getFirst()));
        }
    }
}
