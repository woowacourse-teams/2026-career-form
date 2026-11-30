package com.careerform.profileimport.dto;

import java.util.Map;

public record DraftResponse(int schemaVersion, Map<String, Object> profile) {
    @Override public String toString() { return "DraftResponse[redacted]"; }
}
