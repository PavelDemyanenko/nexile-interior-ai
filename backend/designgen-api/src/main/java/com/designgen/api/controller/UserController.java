package com.designgen.api.controller;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.designgen.api.dto.request.UpdateProfileRequest;
import com.designgen.api.dto.response.UserProfileResponse;
import com.designgen.api.security.AuthService;
import com.designgen.domain.model.User;
import com.designgen.domain.repository.UserRepository;
import com.designgen.shared.exception.BusinessException;
import com.designgen.shared.exception.ErrorCodes;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserRepository userRepository;
    private final CurrentUserProvider currentUserProvider;
    private final AuthService authService;

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> getProfile() {
        String userId = currentUserProvider.getCurrentUserId();
        User user = userRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException("User not found", ErrorCodes.USER_NOT_FOUND));
        return ResponseEntity.ok(UserProfileResponse.from(user));
    }

    @PutMapping("/me")
    public ResponseEntity<UserProfileResponse> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        String userId = currentUserProvider.getCurrentUserId();
        User user = userRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException("User not found", ErrorCodes.USER_NOT_FOUND));

        if (request.getUsername() != null && !request.getUsername().isBlank()) {
            user.setUsername(request.getUsername());
        }
        if (request.getFirstName() != null) {
            user.setFirstName(request.getFirstName());
        }
        if (request.getLastName() != null) {
            user.setLastName(request.getLastName());
        }
        if (request.getPhoneNumber() != null) {
            user.setPhoneNumber(request.getPhoneNumber());
        }
        if (request.getEmailNotificationsEnabled() != null) {
            user.setEmailNotificationsEnabled(request.getEmailNotificationsEnabled());
        }
        if (request.getMarketingEmailsEnabled() != null) {
            user.setMarketingEmailsEnabled(request.getMarketingEmailsEnabled());
        }
        if (request.getPushNotificationsEnabled() != null) {
            user.setPushNotificationsEnabled(request.getPushNotificationsEnabled());
        }

        User saved = userRepository.save(user);
        log.info("Profile updated: userId={}", userId);
        return ResponseEntity.ok(UserProfileResponse.from(saved));
    }

    /**
     * In-app account deletion. Deactivates the account and ends every session immediately;
     * the row itself is anonymized by a nightly job within the window promised by the privacy
     * policy (see AuthService#deleteAccount). Idempotent.
     */
    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteAccount() {
        authService.deleteAccount();
        return ResponseEntity.ok().build();
    }
}
