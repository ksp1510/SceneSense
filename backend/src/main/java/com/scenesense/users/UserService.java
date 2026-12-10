package com.scenesense.users;

import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import org.springframework.stereotype.Service;

@Service
public class UserService {

  private final UserRepository users;

  public UserService(UserRepository users) {
    this.users = users;
  }

  /**
   * The active user behind an access token. A deleted or disabled account is treated as an invalid
   * token, so that its remaining access tokens stop working immediately.
   */
  public User requireActive(String userId) {
    return users
        .findById(userId)
        .filter(User::isActive)
        .orElseThrow(
            () -> new ApiException(ErrorCode.TOKEN_INVALID, "The account is not available."));
  }
}
