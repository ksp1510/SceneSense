package com.scenesense.analysis;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface AiUsageRepository extends MongoRepository<AiUsageRecord, String> {}
