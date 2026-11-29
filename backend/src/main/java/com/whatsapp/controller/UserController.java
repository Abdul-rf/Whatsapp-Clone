package com.whatsapp.controller;

import com.whatsapp.dto.ContactSyncRequest;
import com.whatsapp.dto.UpdateUserRequest;
import com.whatsapp.dto.UserRequest;
import com.whatsapp.dto.UserResponse;
import com.whatsapp.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    // POST /users
    @PostMapping
    public UserResponse createUser(@Valid @RequestBody UserRequest request) {
        return userService.registerUser(request);
    }

    // GET /users
    @GetMapping
    public List<UserResponse> getAllUsers() {
        return userService.getAllUsers();
    }

    // GET /users/me
    @GetMapping("/me")
    public UserResponse getCurrentUser(Authentication authentication) {
        return userService.getCurrentUser(authentication.getName());
    }

    // PUT /users/me
    @PutMapping("/me")
    public UserResponse updateCurrentUser(
            @Valid @RequestBody UpdateUserRequest request,
            Authentication authentication) {

        return userService.updateCurrentUser(authentication.getName(), request);
    }

    // GET /users/search?query=...
    @GetMapping("/search")
    public List<UserResponse> searchUsers(
            @RequestParam(defaultValue = "") String query,
            Authentication authentication) {

        return userService.searchUsers(query, authentication.getName());
    }

    // POST /users/contacts/sync
    @PostMapping("/contacts/sync")
    public List<UserResponse> syncContacts(
            @Valid @RequestBody ContactSyncRequest request,
            Authentication authentication) {

        return userService.syncContacts(request.getPhones(), authentication.getName());
    }

    // GET /users/{id}
    @GetMapping("/{id}")
    public UserResponse getUserById(@PathVariable Long id) {
        return userService.getUserById(id);
    }

    // DELETE /users/{id}
    @DeleteMapping("/{id}")
    public String deleteUser(
            @PathVariable Long id,
            Authentication authentication) {

        userService.deleteUser(id, authentication.getName());
        return "User deleted successfully";
    }
}
