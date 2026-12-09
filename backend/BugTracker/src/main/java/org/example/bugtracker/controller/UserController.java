package org.example.bugtracker.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.bugtracker.DTOs.*;
import org.example.bugtracker.security.UserContextProvider;
import org.example.bugtracker.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import org.springframework.security.access.AccessDeniedException;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final UserContextProvider userContextProvider;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminUserResponse createUser(
            @Valid @RequestBody UserData data
    ) {
        return AdminUserResponse.mapToResponse(
                userService.createUser(
                        userContextProvider.getCurrentUser(),
                        data
                )
        );
    }

    @GetMapping
    public List<AdminUserResponse> getUsers() {

        return userService.getUsers(
                        userContextProvider.getCurrentUser()
                )
                .stream()
                .map(AdminUserResponse::mapToResponse)
                .toList();
    }

    @PutMapping("/{userId}")
    public AdminUserResponse updateUser(
            @PathVariable UUID userId,
            @Valid @RequestBody UserUpdateData data
    ) {
        return AdminUserResponse.mapToResponse(
                userService.updateUser(
                        userContextProvider.getCurrentUser(),
                        userId,
                        data
                )
        );
    }

    @PatchMapping("/{userId}/active")
    public AdminUserResponse setActive(
            @PathVariable UUID userId,
            @Valid @RequestBody UserActiveRequest request
    ) {
        return AdminUserResponse.mapToResponse(
                userService.setActive(
                        userContextProvider.getCurrentUser(),
                        userId,
                        request.active()
                )
        );
    }

    @PatchMapping("/{userId}/locked")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setAccountLocked(
            @PathVariable UUID userId,
            @Valid @RequestBody UserLockRequest request
    ) {
        userService.setAccountLocked(
                userContextProvider.getCurrentUser(),
                userId,
                request.locked()
        );
    }
}
