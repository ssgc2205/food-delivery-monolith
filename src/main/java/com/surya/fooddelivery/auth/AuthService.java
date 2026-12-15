package com.surya.fooddelivery.auth;

import com.surya.fooddelivery.auth.AuthDtos.AuthResponse;
import com.surya.fooddelivery.auth.AuthDtos.LoginRequest;
import com.surya.fooddelivery.auth.AuthDtos.RegisterRequest;
import com.surya.fooddelivery.common.BadRequestException;
import com.surya.fooddelivery.security.JwtService;
import com.surya.fooddelivery.user.User;
import com.surya.fooddelivery.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new BadRequestException("Email already registered");
        }
        User user = new User(
                request.name(),
                request.email(),
                passwordEncoder.encode(request.password()), // store the hash only
                request.role());
        userRepository.save(user);
        return toResponse(user);
    }

    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new BadRequestException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            // Same message as above so attackers can't tell which emails exist
            throw new BadRequestException("Invalid email or password");
        }
        return toResponse(user);
    }

    private AuthResponse toResponse(User user) {
        return new AuthResponse(jwtService.generateToken(user), user.getId(), user.getName(), user.getRole());
    }
}
