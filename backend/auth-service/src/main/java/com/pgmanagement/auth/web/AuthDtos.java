package com.pgmanagement.auth.web;

import com.pgmanagement.auth.domain.Role;
import com.pgmanagement.auth.domain.UserAccount;
import com.pgmanagement.auth.service.TokenPair;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Request and response bodies for the auth endpoints. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 128) String password) {
    }

    public record RefreshRequest(
            @NotBlank @Size(max = 512) String refreshToken) {
    }

    public record CreateUserRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 128) String password,
            @NotEmpty List<@NotNull Role> roles) {
    }

    public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {

        public static TokenResponse from(TokenPair pair) {
            return new TokenResponse(pair.accessToken(), pair.refreshToken(), "Bearer", pair.expiresIn());
        }
    }

    public record UserResponse(String id, String email, List<String> roles) {

        public static UserResponse from(UserAccount user) {
            return new UserResponse(user.getId(), user.getEmail(),
                    user.getRoles().stream().map(Enum::name).toList());
        }
    }
}
