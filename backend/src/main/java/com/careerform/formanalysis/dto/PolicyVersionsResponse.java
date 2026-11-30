package com.careerform.formanalysis.dto;

import java.util.List;

import com.careerform.formanalysis.infrastructure.persistence.mongo.PolicyVersionReport.Entry;

public record PolicyVersionsResponse(List<Entry> companies) {}
