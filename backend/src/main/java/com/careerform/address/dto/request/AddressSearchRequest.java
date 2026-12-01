package com.careerform.address.dto.request;

public record AddressSearchRequest(String query, Integer page) {
    @Override public String toString() { return "AddressSearchRequest[redacted]"; }
}
