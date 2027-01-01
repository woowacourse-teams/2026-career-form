package com.careerform.quality.domain.review;

import java.util.List;

/** 검토 장에서 같은 섹션에 놓이는 줄 묶음. */
public record SheetSection(String category, String name, List<SheetRow> rows) {

    public SheetSection {
        rows = List.copyOf(rows);
    }
}
