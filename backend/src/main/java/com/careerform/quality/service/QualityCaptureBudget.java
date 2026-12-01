package com.careerform.quality.service;

import java.util.List;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.QualityCollectionService.AiCall;
import com.careerform.quality.exception.QualityAdmissionException;

@RequiredArgsConstructor
public final class QualityCaptureBudget {
    private final long limit;
    private long bytes = 4096;

    public void retain(long amount) {
        if (amount < 0 || amount > limit - bytes) { throw new QualityAdmissionException(413); }
        bytes += amount;
    }

    public String text(String value, int max) {
        if (value == null) { return null; }
        if (value.length() > max) { throw new QualityAdmissionException(413); }
        retain(128L + 16L * value.length());
        return value;
    }

    public List<AiCall> calls(List<AiCall> calls) {
        if (calls.size() > 200) { throw new QualityAdmissionException(413); }
        return calls.stream().map(call -> {
            retain(256);
            return AiCall.of(text(call.provider(), 128), text(call.operation(), 128),
                text(call.outcome(), 128), call.durationMs(), text(call.modelVersion(), 256));
        }).toList();
    }

    public long bytes() { return bytes; }
}
