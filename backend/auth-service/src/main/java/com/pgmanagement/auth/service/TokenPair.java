package com.pgmanagement.auth.service;

/**
 * Result of a successful login or refresh.
 *
 * @param accessToken  signed JWT, sent as "Authorization: Bearer ..."
 * @param refreshToken opaque token; returned once, stored only as a hash
 * @param expiresIn    access-token lifetime in seconds
 */
public record TokenPair(String accessToken, String refreshToken, long expiresIn) {
}
