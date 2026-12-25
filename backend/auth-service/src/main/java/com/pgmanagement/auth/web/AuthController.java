package com.pgmanagement.auth.web;

import com.pgmanagement.auth.service.AuthService;
import com.pgmanagement.auth.service.TokenPair;
import com.pgmanagement.auth.web.AuthDtos.CreateUserRequest;
import com.pgmanagement.auth.web.AuthDtos.LoginRequest;
import com.pgmanagement.auth.web.AuthDtos.RefreshRequest;
import com.pgmanagement.auth.web.AuthDtos.TokenResponse;
import com.pgmanagement.auth.web.AuthDtos.UserResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return TokenResponse.from(auth.login(request.email(), request.password()));
    }

    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        TokenPair pair = auth.refresh(request.refreshToken());
        return TokenResponse.from(pair);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        auth.logout(request.refreshToken());
    }

    /** Admin-only. The URL rule in SecurityConfig and this annotation both enforce it. */
    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse createUser(@Valid @RequestBody CreateUserRequest request) {
        return UserResponse.from(auth.createUser(request.email(), request.password(), request.roles()));
    }

    /** The caller's identity, read from the verified token. No database call. */
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return new UserResponse(jwt.getSubject(), jwt.getClaimAsString("email"),
                jwt.getClaimAsStringList("roles"));
    }
}
