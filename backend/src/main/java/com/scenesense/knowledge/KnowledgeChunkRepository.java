package com.scenesense.knowledge;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface KnowledgeChunkRepository extends MongoRepository<KnowledgeChunk, String> {}
