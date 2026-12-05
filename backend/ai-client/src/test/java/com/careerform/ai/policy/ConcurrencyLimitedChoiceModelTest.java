package com.careerform.ai.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.ai.model.ChoiceModel;

class ConcurrencyLimitedChoiceModelTest {

    private static final Map<String, ChoiceModel.Question> QUESTIONS =
        Map.of("q", ChoiceModel.Question.of("pick", Map.of("A", "a", ChoiceModel.ABSTAIN, "none")));

    @Test
    @DisplayName("허가를 받아 감싼 모델에 묻고, 끝나면 성공·실패와 상관없이 허가를 돌려준다")
    void delegatesAndReleasesPermit() {
        Semaphore permits = ConcurrencyLimitedChoiceModel.permits(1);
        FakeModel fake = new FakeModel();
        ChoiceModel limited = new ConcurrencyLimitedChoiceModel(fake, permits, 0);

        assertThat(limited.answer("state", QUESTIONS)).containsKey("q");
        assertThat(limited.choose("state", QUESTIONS)).containsEntry("q", "A");
        fake.fail = true;
        assertThatThrownBy(() -> limited.answer("state", QUESTIONS)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> limited.choose("state", QUESTIONS)).isInstanceOf(IllegalStateException.class);

        assertThat(permits.availablePermits()).isEqualTo(1);
        assertThat(fake.calls).hasValue(4);
        assertThat(limited.provider()).isEqualTo("fake");
        assertThat(limited.model()).isEqualTo("fake-model");
    }

    @Test
    @DisplayName("대기 시간 안에 허가를 못 받으면 공급자를 부르지 않고 거절한다")
    void rejectsWithoutCallingWhenNoPermit() throws InterruptedException {
        Semaphore permits = ConcurrencyLimitedChoiceModel.permits(1);
        FakeModel fake = new FakeModel();
        ChoiceModel limited = new ConcurrencyLimitedChoiceModel(fake, permits, 1);
        permits.acquire();

        assertThatThrownBy(() -> limited.answer("state", QUESTIONS))
            .isInstanceOf(ConcurrencyLimitExceededException.class);
        assertThatThrownBy(() -> limited.choose("state", QUESTIONS))
            .isInstanceOf(ConcurrencyLimitExceededException.class);
        assertThat(fake.calls).hasValue(0);
        assertThat(new ConcurrencyLimitExceededException().getStackTrace()).isEmpty();
    }

    @Test
    @DisplayName("기다리다 중단되면 거절하고 중단 표시를 되살린다")
    void interruptedWaitIsRejected() throws InterruptedException {
        Semaphore permits = ConcurrencyLimitedChoiceModel.permits(1);
        permits.acquire();
        ChoiceModel limited = new ConcurrencyLimitedChoiceModel(new FakeModel(), permits, 60_000);

        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> limited.answer("state", QUESTIONS))
                .isInstanceOf(ConcurrencyLimitExceededException.class);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        }
        finally {
            Thread.interrupted();
        }
    }

    @Test
    @DisplayName("limit로 감싼 다른 모델은 같은 상한을 나눠 쓴다")
    void limitSharesTheSamePermits() throws InterruptedException {
        Semaphore permits = ConcurrencyLimitedChoiceModel.permits(1);
        ConcurrencyLimitedChoiceModel original = new ConcurrencyLimitedChoiceModel(new FakeModel(), permits, 1);
        FakeModel other = new FakeModel();
        ChoiceModel sibling = original.limit(other);
        permits.acquire();

        assertThatThrownBy(() -> sibling.answer("state", QUESTIONS))
            .isInstanceOf(ConcurrencyLimitExceededException.class);
        assertThat(other.calls).hasValue(0);
    }

    @Test
    @DisplayName("상한이 1보다 작으면 만들지 않는다")
    void rejectsInvalidLimit() {
        assertThatThrownBy(() -> ConcurrencyLimitedChoiceModel.permits(0)).isInstanceOf(IllegalStateException.class);
        assertThat(ConcurrencyLimitedChoiceModel.permits(3).isFair()).isTrue();
    }

    private static final class FakeModel implements ChoiceModel {
        private final AtomicInteger calls = new AtomicInteger();
        private boolean fail;

        @Override
        public String provider() {
            return "fake";
        }

        @Override
        public String model() {
            return "fake-model";
        }

        @Override
        public Map<String, Judgement> answer(Object state, Map<String, Question> questions) {
            calls.incrementAndGet();
            if (fail) {
                throw new IllegalStateException("provider failed");
            }
            return Map.of("q", Judgement.of("A", 0.9, Map.of()));
        }

        @Override
        public Map<String, String> choose(Object state, Map<String, Question> questions) {
            calls.incrementAndGet();
            if (fail) {
                throw new IllegalStateException("provider failed");
            }
            return Map.of("q", "A");
        }
    }
}
