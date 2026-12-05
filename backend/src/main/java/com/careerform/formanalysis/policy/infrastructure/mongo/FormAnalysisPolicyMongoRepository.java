package com.careerform.formanalysis.policy.infrastructure.mongo;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface FormAnalysisPolicyMongoRepository
    extends MongoRepository<FormAnalysisPolicyDocument, String> {

    Optional<FormAnalysisPolicyDocument> findByCompanyKeyAndVersion(
        String companyKey,
        long version
    );
}
