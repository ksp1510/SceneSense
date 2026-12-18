package com.scenesense.history;

import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SavedRecommendationRepository
    extends MongoRepository<SavedRecommendation, String> {

  /** Ownership is part of the lookup, so another user's recommendation is simply not found. */
  Optional<SavedRecommendation> findByIdAndUserId(String id, String userId);

  long countByUserIdAndSceneAnalysisId(String userId, String sceneAnalysisId);
}
