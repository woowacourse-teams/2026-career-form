package com.careerform.formanalysis.repository;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.careerform.formanalysis.infrastructure.persistence.mongo.FormAnalysisPolicyDocument;

public interface FormAnalysisPolicyMongoRepository
    extends MongoRepository<FormAnalysisPolicyDocument, String> {

    public Optional<FormAnalysisPolicyDocument> findByCompanyKeyAndVersion(
        String companyKey,
        long version
    );
}
