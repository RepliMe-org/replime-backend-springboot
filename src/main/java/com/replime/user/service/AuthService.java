package com.replime.user.service;

import com.replime.shared.exception.AuthenticationException;
import com.replime.user.dto.LoginRequestDTO;
import com.replime.user.dto.LoginResponseDTO;
import com.replime.user.dto.SignupRequestDTO;
import com.replime.user.entity.AuthProvider;
import com.replime.user.entity.Role;
import com.replime.user.entity.User;
import com.replime.user.repo.UserRepo;
import com.replime.user.security.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    @Autowired
    private UserRepo userRepo;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private PasswordEncoder passwordEncoder;

    public LoginResponseDTO signup(SignupRequestDTO request) {

        if (userRepo.findByEmail(request.getEmail()).isPresent()) {
            throw new AuthenticationException("Email already exists");
        }
        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .provider(AuthProvider.LOCAL)
                .role(Role.USER)
                .build();

        userRepo.save(user);
        String token = jwtService.generateToken(user);
        LoginResponseDTO loginResponse = LoginResponseDTO.builder()
                .token(token)
                .username(user.getName())
                .role(user.getRole())
                .build();

        return loginResponse;
    }

    public LoginResponseDTO login(LoginRequestDTO request) {

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getEmail(),
                            request.getPassword()
                    )
            );
        } catch (org.springframework.security.core.AuthenticationException ex) {
            throw new AuthenticationException("Invalid email or password");
        }

        User user = userRepo.findByEmail(request.getEmail())
                .orElseThrow(() ->
                        new AuthenticationException("Invalid email or password")
                );

        String token = jwtService.generateToken(user);

        return LoginResponseDTO.builder()
                .token(token)
                .username(user.getName())
                .role(user.getRole())
                .build();
    }

    public LoginResponseDTO createAdmin(SignupRequestDTO signupRequest) {

        boolean adminExists = userRepo.existsByRole(Role.ADMIN);
        if (adminExists) {
            throw new AuthenticationException("Admin user already exists");
        }
        if (userRepo.findByEmail(signupRequest.getEmail()).isPresent()) {
            throw new AuthenticationException("Email already exists");
        }

        User admin = User.builder()
                .name(signupRequest.getName())
                .email(signupRequest.getEmail())
                .password(passwordEncoder.encode(signupRequest.getPassword()))
                .provider(AuthProvider.LOCAL)
                .role(Role.ADMIN)
                .build();

        userRepo.save(admin);

        String token = jwtService.generateToken(admin);
        LoginResponseDTO loginResponse = LoginResponseDTO.builder()
                .token(token)
                .username(admin.getName())
                .role(admin.getRole())
                .build();

        return loginResponse;
    }
}