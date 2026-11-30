package com.careerform.formanalysis.repository;

import java.util.List;

import com.careerform.formanalysis.dto.PolicyVersionEntry;

/** 회사별 시드 버전과 DB 버전을 짝지어 돌려준다. */
public interface PolicyVersionSource {

    public List<PolicyVersionEntry> entries();
}
