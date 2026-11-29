package com.whatsapp.service;

import com.whatsapp.dto.PresenceEvent;
import com.whatsapp.dto.UpdateUserRequest;
import com.whatsapp.dto.UserRequest;
import com.whatsapp.dto.UserResponse;
import com.whatsapp.entity.User;
import com.whatsapp.exception.DuplicateResourceException;
import com.whatsapp.exception.UserNotFoundException;
import com.whatsapp.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public UserResponse registerUser(UserRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateResourceException("Email already registered");
        }
        if (userRepository.existsByPhone(request.getPhone())) {
            throw new DuplicateResourceException("Phone number already registered");
        }

        User user = new User();
        user.setName(request.getName());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());
        user.setPassword(
                passwordEncoder.encode(request.getPassword())
        );

        User savedUser = userRepository.save(user);
        return toUserResponse(savedUser);
    }

    public List<UserResponse> getAllUsers() {
        return userRepository.findAll()
                .stream()
                .map(this::toUserResponse)
                .toList();
    }

    public UserResponse getUserById(Long id) {
        return toUserResponse(findUserById(id));
    }

    public UserResponse getCurrentUser(String email) {
        return toUserResponse(findUserByEmail(email));
    }

    public UserResponse updateCurrentUser(String email, UpdateUserRequest request) {
        User user = findUserByEmail(email);

        if (!user.getPhone().equals(request.getPhone())
                && userRepository.existsByPhone(request.getPhone())) {
            throw new DuplicateResourceException("Phone number already registered");
        }

        user.setName(request.getName());
        user.setPhone(request.getPhone());

        if (request.getAbout() != null) {
            user.setAbout(request.getAbout());
        }
        if (request.getProfilePictureUrl() != null) {
            user.setProfilePictureUrl(request.getProfilePictureUrl());
        }

        User updatedUser = userRepository.save(user);
        return toUserResponse(updatedUser);
    }

    public List<UserResponse> searchUsers(String query, String authenticatedEmail) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        return userRepository.searchUsers(query.trim(), authenticatedEmail)
                .stream()
                .map(this::toUserResponse)
                .toList();
    }

    public List<UserResponse> syncContacts(List<String> phones, String authenticatedEmail) {
        if (phones == null || phones.isEmpty()) {
            return List.of();
        }
        return userRepository.findByPhoneInAndEmailNot(phones, authenticatedEmail)
                .stream()
                .map(this::toUserResponse)
                .toList();
    }

    @Transactional
    public PresenceEvent updateOnlineStatus(String email, boolean online) {
        User user = findUserByEmail(email);
        user.setOnline(online);
        if (!online) {
            user.setLastSeen(LocalDateTime.now());
        }
        User saved = userRepository.save(user);

        PresenceEvent event = new PresenceEvent();
        event.setUserId(saved.getId());
        event.setEmail(saved.getEmail());
        event.setOnline(saved.isOnline());
        event.setLastSeen(saved.getLastSeen());
        return event;
    }

    public void deleteUser(Long id, String authenticatedEmail) {
        User user = findUserById(id);

        if (!user.getEmail().equals(authenticatedEmail)) {
            throw new AccessDeniedException("You can only delete your own account");
        }

        userRepository.delete(user);
    }

    /**
     * Loads a managed User entity by ID for internal service-to-service workflows.
     */
    public User findUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() ->
                        new UserNotFoundException("User not found with id: " + id));
    }

    /**
     * Loads a managed User entity by email for internal service-to-service workflows.
     */
    public User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new UserNotFoundException("User not found with email: " + email));
    }

    public UserResponse toUserResponse(User user) {
        UserResponse response = new UserResponse();
        response.setId(user.getId());
        response.setName(user.getName());
        response.setEmail(user.getEmail());
        response.setPhone(user.getPhone());
        response.setAbout(user.getAbout());
        response.setProfilePictureUrl(user.getProfilePictureUrl());
        response.setOnline(user.isOnline());
        response.setLastSeen(user.getLastSeen());
        response.setCreatedAt(user.getCreatedAt());
        return response;
    }
}
