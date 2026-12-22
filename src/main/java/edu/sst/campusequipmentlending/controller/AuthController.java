package edu.sst.campusequipmentlending.controller;

import edu.sst.campusequipmentlending.dto.AuthResponse;
import edu.sst.campusequipmentlending.dto.LoginRequest;
import edu.sst.campusequipmentlending.dto.RegisterRequest;
import edu.sst.campusequipmentlending.dto.UserResponse;
import edu.sst.campusequipmentlending.security.AuthenticatedUser;
import edu.sst.campusequipmentlending.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registerStudent(body));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest body) {
        return ResponseEntity.ok(service.login(body));
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(service.getCurrentUser(currentUser.getId()));
    }
}
