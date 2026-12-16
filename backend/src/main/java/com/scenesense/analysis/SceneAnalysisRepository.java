package com.scenesense.analysis;

import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SceneAnalysisRepository extends MongoRepository<SceneAnalysis, String> {

  /** Ownership is part of the lookup, so another user's analysis is simply not found. */
  Optional<SceneAnalysis> findByIdAndUserId(String id, String userId);
}
