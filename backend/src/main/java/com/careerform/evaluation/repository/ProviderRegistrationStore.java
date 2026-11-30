package com.careerform.evaluation.repository;

import java.util.List;
import java.util.Optional;

import com.careerform.evaluation.domain.ProviderChange;
import com.careerform.evaluation.domain.ProviderRegistration;

/** 평가 공급자 등록과 변경 기록 저장소. */
public interface ProviderRegistrationStore {

    public Optional<ProviderRegistration> find(String name);

    /** 이름 순서. */
    public List<ProviderRegistration> list();

    public void save(ProviderRegistration registration);

    public void appendChange(ProviderChange change);

    /** 오래된 순서. */
    public List<ProviderChange> changes(String name);
}
