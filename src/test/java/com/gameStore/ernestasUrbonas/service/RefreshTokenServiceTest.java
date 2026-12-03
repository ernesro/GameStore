package com.gameStore.ernestasUrbonas.service;

import com.gameStore.ernestasUrbonas.dto.TokenResponse;
import com.gameStore.ernestasUrbonas.exception.UnauthorizedException;
import com.gameStore.ernestasUrbonas.model.RefreshToken;
import com.gameStore.ernestasUrbonas.model.Role;
import com.gameStore.ernestasUrbonas.model.UserEntity;
import com.gameStore.ernestasUrbonas.repository.RefreshTokenRepository;
import com.gameStore.ernestasUrbonas.repository.UserRepository;
import com.gameStore.ernestasUrbonas.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private RefreshTokenService refreshTokenService;

    private RefreshToken storedToken;
    private UserEntity user;

    @BeforeEach
    void setUp() {
        storedToken = new RefreshToken(
                1L,
                "old-refresh-token",
                "user",
                LocalDateTime.now().plusDays(1),
                false
        );

        Role userRole = new Role();
        userRole.setId(2L);
        userRole.setName("USER");

        user = new UserEntity();
        user.setId(1L);
        user.setUsername("user");
        user.setRoleEntities(Set.of(userRole));
    }

    @Test
    void rotateRefreshToken_shouldRevokeOldTokenAndReturnNewPair() {
        // ARRANGE
        when(refreshTokenRepository.findByToken("old-refresh-token")).thenReturn(Optional.of(storedToken));
        when(userRepository.findByUsername("user")).thenReturn(Optional.of(user));
        when(jwtUtil.generateToken("user", List.of("USER"))).thenReturn("new-access-token");
        when(jwtUtil.getExpirationSeconds()).thenReturn(900L);
        when(refreshTokenRepository.save(any(RefreshToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // ACT
        TokenResponse response = refreshTokenService.rotateRefreshToken("old-refresh-token");

        // ASSERT
        assertThat(storedToken.isRevoked()).isTrue();
        assertThat(response.getAccessToken()).isEqualTo("new-access-token");
        assertThat(response.getRefreshToken()).isNotBlank();
        assertThat(response.getRefreshToken()).isNotEqualTo("old-refresh-token");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getExpiresIn()).isEqualTo(900L);

        verify(refreshTokenRepository, times(2)).save(any(RefreshToken.class));
    }

    @Test
    void rotateRefreshToken_shouldThrowUnauthorized_whenTokenDoesNotExist() {
        when(refreshTokenRepository.findByToken("unknown")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> refreshTokenService.rotateRefreshToken("unknown"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Invalid or expired refresh token");

        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void rotateRefreshToken_shouldThrowUnauthorized_whenTokenIsRevoked() {
        storedToken.setRevoked(true);
        when(refreshTokenRepository.findByToken("old-refresh-token")).thenReturn(Optional.of(storedToken));

        assertThatThrownBy(() -> refreshTokenService.rotateRefreshToken("old-refresh-token"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Invalid or expired refresh token");

        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void rotateRefreshToken_shouldThrowUnauthorized_whenTokenIsExpired() {
        storedToken.setExpiryDate(LocalDateTime.now().minusMinutes(1));
        when(refreshTokenRepository.findByToken("old-refresh-token")).thenReturn(Optional.of(storedToken));

        assertThatThrownBy(() -> refreshTokenService.rotateRefreshToken("old-refresh-token"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Invalid or expired refresh token");

        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void revokeRefreshToken_shouldMarkTokenAsRevoked() {
        when(refreshTokenRepository.findByToken("old-refresh-token")).thenReturn(Optional.of(storedToken));
        when(refreshTokenRepository.save(any(RefreshToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        refreshTokenService.revokeRefreshToken("old-refresh-token");

        assertThat(storedToken.isRevoked()).isTrue();
        verify(refreshTokenRepository).save(storedToken);
    }

    @Test
    void revokeRefreshToken_shouldBeIdempotent_whenTokenDoesNotExist() {
        when(refreshTokenRepository.findByToken("unknown")).thenReturn(Optional.empty());

        refreshTokenService.revokeRefreshToken("unknown");

        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void createRefreshToken_shouldPersistTokenWithExpiry() {
        when(refreshTokenRepository.save(any(RefreshToken.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String token = refreshTokenService.createRefreshToken("user");

        assertThat(token).isNotBlank();
        verify(refreshTokenRepository).save(argThat(saved ->
                "user".equals(saved.getUsername())
                        && saved.getToken().equals(token)
                        && !saved.isRevoked()
                        && saved.getExpiryDate().isAfter(LocalDateTime.now())
        ));
    }
}
