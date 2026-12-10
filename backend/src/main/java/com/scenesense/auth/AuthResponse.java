package com.scenesense.auth;

import com.scenesense.users.UserResponse;

/** Returned by login and refresh. The refresh token travels only in its httpOnly cookie. */
public record AuthResponse(
    String accessToken, String tokenType, long expiresIn, UserResponse user) {}
