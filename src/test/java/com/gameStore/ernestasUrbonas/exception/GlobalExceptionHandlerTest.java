package com.gameStore.ernestasUrbonas.exception;

import com.gameStore.ernestasUrbonas.dto.ApiError;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void badCredentials_shouldReturn401WithoutLeakingInternalMessage() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/auth/login");
        BadCredentialsException exception =
                new BadCredentialsException("Internal detail: user admin not found in database");

        ResponseEntity<ApiError> response = handler.handleAuthentication(exception, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(401);
        assertThat(response.getBody().message()).isEqualTo("Invalid username or password");
        assertThat(response.getBody().message()).doesNotContain("admin");
        assertThat(response.getBody().message()).doesNotContain("database");
        assertThat(response.getBody().path()).isEqualTo("/auth/login");
    }

    @Test
    void otherAuthenticationException_shouldReturn401WithGenericMessage() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/auth/login");
        DisabledException exception = new DisabledException("Account disabled since 2024-01-01");

        ResponseEntity<ApiError> response = handler.handleAuthentication(exception, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().message()).isEqualTo("Authentication failed");
        assertThat(response.getBody().message()).doesNotContain("2024-01-01");
    }

    @Test
    void unexpectedException_shouldReturn500WithoutLeakingInternalMessage() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/orders");
        RuntimeException exception =
                new RuntimeException("org.postgresql.util.PSQLException: password authentication failed");

        ResponseEntity<ApiError> response = handler.handleOther(exception, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(500);
        assertThat(response.getBody().message()).isEqualTo("An unexpected error occurred");
        assertThat(response.getBody().message()).doesNotContain("PSQLException");
        assertThat(response.getBody().message()).doesNotContain("password");
        assertThat(response.getBody().path()).isEqualTo("/api/orders");
    }
}
