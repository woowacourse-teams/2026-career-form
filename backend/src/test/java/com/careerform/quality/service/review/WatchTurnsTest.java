package com.careerform.quality.service.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("감시 차례")
class WatchTurnsTest {

    private static final String SITE = "0123456789abcdef0123456789abcdef";
    private static final String OTHER_SITE = "fedcba9876543210fedcba9876543210";

    private final WatchTurns turns = new WatchTurns();

    @Test
    @DisplayName("사이트마다 1번째, 6번째, 11번째 요청이 감시 차례다")
    void everyFifthRequestStartingFromTheFirst() {
        assertThat(turnsOf(SITE, 11)).containsExactly(1, 6, 11);
    }

    @Test
    @DisplayName("요청 10건에 감시는 2번 돈다")
    void twoTurnsInTenRequests() {
        assertThat(turnsOf(SITE, 10)).hasSize(2);
    }

    @Test
    @DisplayName("사이트마다 따로 센다")
    void countsEachSiteSeparately() {
        turnsOf(SITE, 3);

        assertThat(turns.take(OTHER_SITE, false)).isTrue();
        assertThat(turns.take(SITE, false)).isFalse();
    }

    @Test
    @DisplayName("차례인 요청의 AI 호출이 실패했으면 감시하지 않고 다음 요청이 차례가 된다")
    void failedCallPassesTheTurnOn() {
        assertThat(turns.take(SITE, true)).isFalse();
        assertThat(turns.take(SITE, true)).isFalse();

        assertThat(turns.take(SITE, false)).isTrue();
        assertThat(turnsOf(SITE, 5)).containsExactly(5);
    }

    @Test
    @DisplayName("차례가 아닌 요청은 AI 호출이 실패해도 센다")
    void failedCallsOutsideTheTurnAreCounted() {
        assertThat(turns.take(SITE, false)).isTrue();
        for (int request = 0; request < 4; request++) {
            assertThat(turns.take(SITE, true)).isFalse();
        }

        assertThat(turns.take(SITE, false)).isTrue();
    }

    @Test
    @DisplayName("재시작하면 1번째부터 다시 센다")
    void restartCountsFromTheFirstRequest() {
        turnsOf(SITE, 3);

        assertThat(new WatchTurns().take(SITE, false)).isTrue();
    }

    /** 요청을 이어서 보내 감시 차례였던 요청의 순번을 모은다. */
    private List<Integer> turnsOf(String siteId, int requests) {
        List<Integer> taken = new ArrayList<>();
        for (int request = 1; request <= requests; request++) {
            if (turns.take(siteId, false)) {
                taken.add(request);
            }
        }
        return taken;
    }
}
