package com.replime.user.controller;

import com.replime.user.dto.LoginRequestDTO;
import com.replime.user.dto.LoginResponseDTO;
import com.replime.user.dto.SignupRequestDTO;
import com.replime.user.service.AuthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("auth")
public class AuthController {
    @Autowired
    private AuthService authService;

    @PostMapping("signup")
    public ResponseEntity<LoginResponseDTO> signup(@RequestBody SignupRequestDTO signupRequest) {
        LoginResponseDTO loginResponse = authService.signup(signupRequest);
        return ResponseEntity.ok(loginResponse);
    }

    @PostMapping("login")
    public ResponseEntity<LoginResponseDTO> login(@RequestBody LoginRequestDTO request){
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("signup/admin")
    public ResponseEntity<LoginResponseDTO> signupAdmin(@RequestBody SignupRequestDTO signupRequest)
    {
        LoginResponseDTO loginResponse = authService.createAdmin(signupRequest);
        return ResponseEntity.ok(loginResponse);
    }

    @GetMapping("loggedin")
    public String loggedin(){
        return "successfully logged in";
    }

    //TODO: add admin from the admin panel
}