package com.scenesense.users;

import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface UserRepository extends MongoRepository<User, String> {

  /** Looks up by normalised email; see {@link EmailAddresses#normalise(String)}. */
  Optional<User> findByEmail(String email);
}
