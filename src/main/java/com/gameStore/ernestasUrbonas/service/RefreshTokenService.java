package com.gameStore.ernestasUrbonas.service;

import com.gameStore.ernestasUrbonas.dto.TokenResponse;
import com.gameStore.ernestasUrbonas.exception.UnauthorizedException;
import com.gameStore.ernestasUrbonas.model.RefreshToken;
import com.gameStore.ernestasUrbonas.model.Role;
import com.gameStore.ernestasUrbonas.model.UserEntity;
import com.gameStore.ernestasUrbonas.repository.RefreshTokenRepository;
import com.gameStore.ernestasUrbonas.repository.UserRepository;
import com.gameStore.ernestasUrbonas.security.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RefreshTokenService {

    private static final String TOKEN_TYPE = "Bearer";

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;

    @Autowired
    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository, JwtUtil jwtUtil, UserRepository userRepository) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
    }

    /**
     * Create a new RefreshToken.
     *
     * @param username Owner of the token.
     * @return The raw token, which is the only time it is exposed.
     */
    public String createRefreshToken(String username) {

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUsername(username);
        refreshToken.setToken(UUID.randomUUID().toString());
        refreshToken.setExpiryDate(LocalDateTime.now().plusDays(7));
        refreshToken.setRevoked(false);

        refreshToken = refreshTokenRepository.save(refreshToken);
        return refreshToken.getToken();
    }

    public RefreshToken validateRefreshToken(String token) {
        RefreshToken refreshToken = refreshTokenRepository.findByToken(token)
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired refresh token"));

        if (refreshToken.isRevoked()) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }

        if (refreshToken.getExpiryDate().isBefore(LocalDateTime.now())) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }

        return refreshToken;
    }

    /**
     * Rotate a refresh token: the presented token is revoked and a brand new
     * access/refresh token pair is issued.
     *
     * @param token Raw refresh token sent by the client.
     * @return The new token pair.
     */
    @Transactional
    public TokenResponse rotateRefreshToken(String token) {
        RefreshToken currentToken = validateRefreshToken(token);

        currentToken.setRevoked(true);
        refreshTokenRepository.save(currentToken);

        UserEntity user = userRepository.findByUsername(currentToken.getUsername())
                .orElseThrow(() -> new UnauthorizedException("Invalid or expired refresh token"));

        List<String> roles = user.getRoleEntities().stream()
                .map(Role::getName)
                .collect(Collectors.toList());

        String accessToken = jwtUtil.generateToken(user.getUsername(), roles);
        String newRefreshToken = createRefreshToken(user.getUsername());

        return new TokenResponse(accessToken, newRefreshToken, TOKEN_TYPE, jwtUtil.getExpirationSeconds());
    }

    /**
     * Revoke a single refresh token. Idempotent: unknown tokens are ignored so
     * that logout always succeeds from the client's point of view.
     *
     * @param token Raw refresh token to revoke.
     */
    @Transactional
    public void revokeRefreshToken(String token) {
        refreshTokenRepository.findByToken(token).ifPresent(refreshToken -> {
            refreshToken.setRevoked(true);
            refreshTokenRepository.save(refreshToken);
        });
    }

    public void revokeAllForUser(String username) {
        refreshTokenRepository.deleteByUsername(username);
    }
}
