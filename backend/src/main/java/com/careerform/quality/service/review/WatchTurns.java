package com.careerform.quality.service.review;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 사이트마다 정책이 칸을 정한 요청을 세어 감시 차례를 정한다.
 * 메모리에서만 세므로 재시작하면 1번째부터 다시 세고, 요청이 적은 사이트도 재시작 뒤 첫 요청에서 감시를 받는다.
 */
public final class WatchTurns {

    /** 감시는 이 수의 요청 가운데 첫 요청에서 돈다. */
    private static final int EVERY = 5;

    private final Map<String, Integer> counted = new ConcurrentHashMap<>();

    /**
     * 요청 하나를 세고 그 요청이 감시 차례인지 알려 준다. 1번째, 6번째, 11번째 요청이 차례다.
     * 차례인 요청이 응답을 만들 때 AI 호출에 실패했으면 감시하지 않고 세지도 않아 다음 요청이 차례가 된다.
     * 실패하고 있는 공급자에 호출을 더 얹지 않으려는 것이다.
     */
    public boolean take(String siteId, boolean callFailed) {
        int before = counted.getOrDefault(siteId, 0);
        boolean turn = before == 0;
        if (turn && callFailed) {
            return false;
        }
        counted.put(siteId, (before + 1) % EVERY);
        return turn;
    }
}
