package com.scenesense.equipment;

import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface UserEquipmentRepository extends MongoRepository<UserEquipment, String> {

  /** Ownership is part of the lookup, so another user's kit is simply not found. */
  Optional<UserEquipment> findByIdAndUserId(String id, String userId);

  List<UserEquipment> findByUserIdOrderByCreatedAtAsc(String userId);

  long countByUserId(String userId);

  Optional<UserEquipment> findByUserIdAndNicknameKey(String userId, String nicknameKey);

  Optional<UserEquipment> findByUserIdAndDefaultKitTrue(String userId);

  long deleteByIdAndUserId(String id, String userId);
}
