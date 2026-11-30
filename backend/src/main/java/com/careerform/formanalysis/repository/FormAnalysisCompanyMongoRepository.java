package com.careerform.formanalysis.repository;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.careerform.formanalysis.infrastructure.persistence.mongo.FormAnalysisCompanyDocument;

public interface FormAnalysisCompanyMongoRepository
    extends MongoRepository<FormAnalysisCompanyDocument, String> {

    public Optional<FormAnalysisCompanyDocument> findByCompanyKey(String companyKey);

    public Optional<FormAnalysisCompanyDocument> findByHost(String host);
}
