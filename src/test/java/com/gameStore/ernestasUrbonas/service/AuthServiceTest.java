package com.gameStore.ernestasUrbonas.service;

import com.gameStore.ernestasUrbonas.dto.AuthResponse;
import com.gameStore.ernestasUrbonas.dto.RegisterRequest;
import com.gameStore.ernestasUrbonas.exception.ConflictException;
import com.gameStore.ernestasUrbonas.model.Role;
import com.gameStore.ernestasUrbonas.model.UserEntity;
import com.gameStore.ernestasUrbonas.repository.UserRepository;
import com.gameStore.ernestasUrbonas.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AuthenticationManager authManager;

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private RoleService roleService;

    @InjectMocks
    private AuthService authService;

    private RegisterRequest registerRequest;
    private Role userRole;

    @BeforeEach
    void setUp() {
        registerRequest = new RegisterRequest("newuser", "newuser@example.com", "password123");

        userRole = new Role();
        userRole.setId(2L);
        userRole.setName("USER");
    }

    @Test
    void register_shouldCreateUserWithUserRoleAndReturnTokens() {
        // ARRANGE
        UserEntity savedUser = new UserEntity();
        savedUser.setId(1L);
        savedUser.setUsername(registerRequest.getUsername());
        savedUser.setEmail(registerRequest.getEmail());
        savedUser.setRoleEntities(java.util.Set.of(userRole));

        when(userRepository.existsByUsername("newuser")).thenReturn(false);
        when(userRepository.existsByEmail("newuser@example.com")).thenReturn(false);
        when(roleService.getRoleByName("USER")).thenReturn(userRole);
        when(passwordEncoder.encode("password123")).thenReturn("encoded-password");
        when(userRepository.save(any(UserEntity.class))).thenReturn(savedUser);
        when(jwtUtil.generateToken(anyString(), any())).thenReturn("access-token");
        when(refreshTokenService.createRefreshToken("newuser")).thenReturn("refresh-token");

        // ACT
        AuthResponse response = authService.register(registerRequest);

        // ASSERT
        assertThat(response.getToken()).isEqualTo("access-token");
        assertThat(response.getRefreshToken()).isEqualTo("refresh-token");
        assertThat(response.getUsername()).isEqualTo("newuser");
        assertThat(response.getRoles()).containsExactly("USER");

        verify(passwordEncoder).encode("password123");
        verify(userRepository).save(any(UserEntity.class));
    }

    @Test
    void register_shouldThrowConflict_whenUsernameAlreadyExists() {
        when(userRepository.existsByUsername("newuser")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(registerRequest))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Username");

        verify(userRepository, never()).save(any());
    }

    @Test
    void register_shouldThrowConflict_whenEmailAlreadyExists() {
        when(userRepository.existsByUsername("newuser")).thenReturn(false);
        when(userRepository.existsByEmail("newuser@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(registerRequest))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Email");

        verify(userRepository, never()).save(any());
    }

    @Test
    void login_shouldThrowUnauthorized_whenUserDisappearsAfterAuthentication() {
        when(userRepository.findByUsername("newuser")).thenReturn(Optional.empty());

        var authRequest = new com.gameStore.ernestasUrbonas.dto.AuthRequest();
        authRequest.setUsername("newuser");
        authRequest.setPassword("password123");

        assertThatThrownBy(() -> authService.login(authRequest))
                .isInstanceOf(com.gameStore.ernestasUrbonas.exception.UnauthorizedException.class);
    }
}
