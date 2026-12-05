package com.careerform.quality.filter;

import com.careerform.quality.service.QualityAccess;
import java.util.Optional;

public final class QualityApiFilters {
    private QualityApiFilters() {
    }

    public static QualityApiFilter of(QualityAccess access) {
        return new QualityApiFilter(Optional.ofNullable(access));
    }
}
