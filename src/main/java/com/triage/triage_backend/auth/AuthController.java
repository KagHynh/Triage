package com.triage.triage_backend.auth;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.triage.triage_backend.auth.AutDtos.ChangePasswordRequest;
import com.triage.triage_backend.auth.AutDtos.LoginRequest;
import com.triage.triage_backend.auth.AutDtos.LoginResponse;
import com.triage.triage_backend.auth.AutDtos.UserInfo;
import com.triage.triage_backend.security.Actor;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
	private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    /** POST /api/auth/login : công khai, trả access token */
    
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest body) {
        return service.login(body);
    }

    /** GET /api/auth/me : thông tin người đang đăng nhập (cần token) */
    
    @GetMapping("/me")
    public UserInfo me(@AuthenticationPrincipal Jwt jwt) {
        return service.me(Actor.from(jwt).userId());
    }
    
    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    
    public void changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest body)
    {
    	service.changePassword(Actor.from(jwt).userId(), body);
}	

    
    
}
