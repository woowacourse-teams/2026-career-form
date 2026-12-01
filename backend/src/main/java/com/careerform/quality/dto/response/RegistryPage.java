package com.careerform.quality.dto.response;

import java.util.List;

public record RegistryPage(List<RegistryRow> items, boolean hasMore, long nextOffset) {
    public RegistryPage {
        items = List.copyOf(items);
    }
}
