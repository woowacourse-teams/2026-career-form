package com.careerform.formanalysis.adapter.preparation.api.dto.request;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** 확장 프로그램이 처리할 수 있다고 알린 기능. 모르는 기능의 응답은 보내지 않는다. */
public record ClientCapabilities(Set<String> names) {

    private static final String ADDRESS_SEARCH = "address-search-v1";

    public ClientCapabilities {
        names = Set.copyOf(names);
    }

    /** 쉼표로 이어진 헤더 값을 읽는다. 헤더가 없으면 지원하는 기능이 없다. */
    public static ClientCapabilities from(String header) {
        if (header == null) {
            return none();
        }
        return new ClientCapabilities(Arrays.stream(header.split(","))
            .map(String::trim)
            .collect(Collectors.toSet()));
    }

    public static ClientCapabilities none() {
        return new ClientCapabilities(Set.of());
    }

    public boolean addressSearch() {
        return names.contains(ADDRESS_SEARCH);
    }
}
