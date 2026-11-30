package com.careerform.quality.dto;

import java.util.List;

public record RegistrySitePage(List<RegistrySiteRow> items, boolean hasMore, long nextOffset) {
    public RegistrySitePage {
        items = List.copyOf(items);
    }
}
