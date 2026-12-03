package com.gameStore.ernestasUrbonas.controller;

import com.gameStore.ernestasUrbonas.dto.AuthRequest;
import com.gameStore.ernestasUrbonas.dto.AuthResponse;
import com.gameStore.ernestasUrbonas.dto.RefreshTokenRequest;
import com.gameStore.ernestasUrbonas.dto.TokenResponse;
import com.gameStore.ernestasUrbonas.service.AuthService;
import com.gameStore.ernestasUrbonas.service.RefreshTokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;

    public AuthController(AuthService authService, RefreshTokenService refreshTokenService) {
        this.authService = authService;
        this.refreshTokenService = refreshTokenService;
    }

    /**
     * Authenticate user and generate JWT token.
     *
     * @param request AuthRequest containing username and password.
     * @return AuthResponse containing JWT token.
     */
    @Operation(
            summary = "Authenticate user and generate JWT token",
            description = "Authenticates the user with provided credentials and returns a JWT token upon successful authentication.",
            operationId = "createToken",
            tags = {"authentication"},
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Authentication successful, JWT token generated",
                            content = @Content(
                                    mediaType = "application/json",
                                    schema = @Schema(implementation = AuthResponse.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = "401",
                            description = "Authentication failed, invalid credentials"
                    )
            }
    )
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody AuthRequest request) {
        AuthResponse res = authService.login(request);
        return ResponseEntity.ok(res);
    }

    /**
     * Exchange a valid refresh token for a new access/refresh token pair.
     *
     * @param request DTO containing the current refresh token.
     * @return The rotated token pair. The refresh token used in the request is revoked.
     */
    @Operation(
            summary = "Rotate refresh token",
            description = "Revokes the provided refresh token and returns a new access token and refresh token.",
            operationId = "refreshToken",
            tags = {"authentication"},
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Token rotated successfully",
                            content = @Content(
                                    mediaType = "application/json",
                                    schema = @Schema(implementation = TokenResponse.class)
                            )
                    ),
                    @ApiResponse(
                            responseCode = "401",
                            description = "Invalid, expired or revoked refresh token"
                    )
            }
    )
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(refreshTokenService.rotateRefreshToken(request.getRefreshToken()));
    }

    /**
     * Revoke the refresh token sent by the client.
     *
     * @param request DTO containing the refresh token to revoke.
     * @return 204 No Content.
     */
    @Operation(
            summary = "Logout",
            description = "Revokes the provided refresh token. The operation is idempotent.",
            operationId = "logout",
            tags = {"authentication"},
            responses = {
                    @ApiResponse(responseCode = "204", description = "Refresh token revoked")
            }
    )
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        refreshTokenService.revokeRefreshToken(request.getRefreshToken());
        return ResponseEntity.noContent().build();
    }
}
