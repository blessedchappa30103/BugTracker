package org.example.bugtracker.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.LoginRequest;
import org.example.bugtracker.DTOs.PasswordChangeRequest;
import org.example.bugtracker.DTOs.UserRequest;
import org.example.bugtracker.DTOs.UserResponse;
import org.example.bugtracker.security.UserContextProvider;
import org.example.bugtracker.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.AccessDeniedException;
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final UserContextProvider userContextProvider;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(
            @Valid @RequestBody UserRequest request
    ) {
        return authService.register(request);
    }

    @PostMapping("/login")
    public void login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        authService.login(
                request,
                httpRequest,
                httpResponse
        );
    }

    @GetMapping("/me")
    public UserResponse me() {
        return authService.me(
                userContextProvider.getCurrentUser()
        );
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        authService.logout(request, response);
    }

    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(
            @Valid @RequestBody PasswordChangeRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    )  {
        authService.changePassword(
                userContextProvider.getCurrentUser(),
                request.oldPassword(),
                request.newPassword()
        );

        authService.logout(httpRequest, httpResponse);
    }
}