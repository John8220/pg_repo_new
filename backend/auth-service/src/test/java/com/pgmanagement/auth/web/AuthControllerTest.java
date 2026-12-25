package com.pgmanagement.auth.web;

import com.pgmanagement.auth.config.KeyConfig;
import com.pgmanagement.auth.config.SecurityConfig;
import com.pgmanagement.auth.domain.Role;
import com.pgmanagement.auth.domain.UserAccount;
import com.pgmanagement.common.security.JsonAuthErrors;
import com.pgmanagement.common.security.SecurityExceptionAdvice;
import com.pgmanagement.auth.service.AuthService;
import com.pgmanagement.auth.service.TokenPair;
import com.pgmanagement.auth.support.TestKeys;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Exercises the real security chain (JWT decoder, URL rules, method security, error bodies) with the service mocked.
 */
@WebMvcTest(controllers = AuthController.class)
@Import({SecurityConfig.class, KeyConfig.class, JsonAuthErrors.class, SecurityExceptionAdvice.class})
class AuthControllerTest {

    private static final String LOGIN_BODY =
            "{\"email\":\"alice@example.com\",\"password\":\"correct-horse-battery\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthService auth;

    @DynamicPropertySource
    static void keys(DynamicPropertyRegistry registry) {
        TestKeys.register(registry);
    }

    @Test
    void loginReturnsTheTokenPairWithoutAuthentication() throws Exception {
        when(auth.login("alice@example.com", "correct-horse-battery"))
                .thenReturn(new TokenPair("access-1", "refresh-1", 900));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-1"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-1"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900));
    }

    @Test
    void wrongCredentialsReturn401WithTheInvalidCredentialsCode() throws Exception {
        when(auth.login(anyString(), anyString()))
                .thenThrow(new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password"));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void invalidLoginBodyReturns400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void refreshReturnsANewTokenPair() throws Exception {
        when(auth.refresh("old-refresh")).thenReturn(new TokenPair("access-2", "refresh-2", 900));

        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"old-refresh\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").value("refresh-2"));
    }

    @Test
    void logoutReturns204() throws Exception {
        mvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"anything\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void creatingAUserWithoutATokenReturns401() throws Exception {
        mvc.perform(post("/api/auth/users").contentType(MediaType.APPLICATION_JSON).content(newUserBody("RESIDENT")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void creatingAUserAsManagerReturns403() throws Exception {
        mvc.perform(post("/api/auth/users")
                        .header("Authorization", "Bearer " + TestKeys.tokenFor("m-1", List.of("MANAGER")))
                        .contentType(MediaType.APPLICATION_JSON).content(newUserBody("RESIDENT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void creatingAUserAsAdminReturns201() throws Exception {
        UserAccount created = new UserAccount("bob@example.com", "hash", List.of(Role.RESIDENT));
        ReflectionTestUtils.setField(created, "id", "u-7");
        when(auth.createUser(eq("bob@example.com"), anyString(), anyList())).thenReturn(created);

        mvc.perform(post("/api/auth/users")
                        .header("Authorization", "Bearer " + TestKeys.tokenFor("admin-1", List.of("ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON).content(newUserBody("RESIDENT")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("u-7"))
                .andExpect(jsonPath("$.roles[0]").value("RESIDENT"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void creatingAUserWithAShortPasswordReturns400() throws Exception {
        mvc.perform(post("/api/auth/users")
                        .header("Authorization", "Bearer " + TestKeys.tokenFor("admin-1", List.of("ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bob@example.com\",\"password\":\"short\",\"roles\":[\"RESIDENT\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void unknownRoleNameReturns400NotA500() throws Exception {
        mvc.perform(post("/api/auth/users")
                        .header("Authorization", "Bearer " + TestKeys.tokenFor("admin-1", List.of("ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON).content(newUserBody("SUPERUSER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void meReturnsTheIdentityFromTheToken() throws Exception {
        mvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + TestKeys.tokenFor("u-9", List.of("RESIDENT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("u-9"))
                .andExpect(jsonPath("$.roles[0]").value("RESIDENT"));
    }

    @Test
    void meWithoutATokenReturns401() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    private static String newUserBody(String role) {
        return "{\"email\":\"bob@example.com\",\"password\":\"a-long-password-1\",\"roles\":[\"" + role + "\"]}";
    }
}
