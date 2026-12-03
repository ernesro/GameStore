package com.gameStore.ernestasUrbonas.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gameStore.ernestasUrbonas.dto.RefreshTokenRequest;
import com.gameStore.ernestasUrbonas.dto.TokenResponse;
import com.gameStore.ernestasUrbonas.exception.UnauthorizedException;
import com.gameStore.ernestasUrbonas.security.JwtUtil;
import com.gameStore.ernestasUrbonas.service.AuthService;
import com.gameStore.ernestasUrbonas.service.RefreshTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@AutoConfigureMockMvc
@Import(com.gameStore.ernestasUrbonas.configuration.WebSecurityConfig.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AuthService authService;

    @MockBean
    private RefreshTokenService refreshTokenService;

    @MockBean
    private JwtUtil jwtUtil;

    @Test
    void refresh_shouldReturnRotatedTokenPair() throws Exception {
        TokenResponse tokenResponse = new TokenResponse("new-access", "new-refresh", "Bearer", 900L);
        when(refreshTokenService.rotateRefreshToken("old-refresh")).thenReturn(tokenResponse);

        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest("old-refresh"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("new-access"))
                .andExpect(jsonPath("$.refreshToken").value("new-refresh"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900));

        verify(refreshTokenService).rotateRefreshToken("old-refresh");
    }

    @Test
    void refresh_shouldReturn401_whenRefreshTokenIsInvalid() throws Exception {
        when(refreshTokenService.rotateRefreshToken("invalid"))
                .thenThrow(new UnauthorizedException("Invalid or expired refresh token"));

        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest("invalid"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_shouldReturn400_whenRefreshTokenIsBlank() throws Exception {
        mockMvc.perform(post("/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(""))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void logout_shouldReturn204AndRevokeToken() throws Exception {
        mockMvc.perform(post("/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest("refresh"))))
                .andExpect(status().isNoContent());

        verify(refreshTokenService).revokeRefreshToken("refresh");
    }
}
