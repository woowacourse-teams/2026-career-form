package com.careerform.ai.observation;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.TimeoutException;

/** 예외 원인 사슬에 시간 초과가 있는지 본다. 순환하는 원인 사슬에서도 멈춘다. */
public final class Timeouts {

    private Timeouts() {
    }

    public static boolean isTimeout(Throwable failure) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable current = failure; current != null && visited.add(current); current = current.getCause()) {
            if (current instanceof SocketTimeoutException || current instanceof HttpTimeoutException
                || current instanceof TimeoutException) {
                return true;
            }
        }
        return false;
    }
}
