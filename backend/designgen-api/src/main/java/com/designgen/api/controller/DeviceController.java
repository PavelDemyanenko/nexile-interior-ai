package com.designgen.api.controller;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.designgen.api.dto.request.RegisterDeviceRequest;
import com.designgen.application.service.DeviceTokenService;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;

/**
 * Self-service device-token registration for push notifications - a normal authenticated user
 * managing their own devices, not an admin action (contrast {@code MarketingAdminController}).
 */
@RestController
@RequestMapping("/api/v1/users/me/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceTokenService deviceTokenService;
    private final CurrentUserProvider currentUserProvider;

    @PostMapping
    public ResponseEntity<Void> register(@Valid @RequestBody RegisterDeviceRequest request) {
        deviceTokenService.registerToken(
                currentUserProvider.getCurrentUserId(), request.getToken(), request.getPlatform());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{token}")
    public ResponseEntity<Void> unregister(@PathVariable String token) {
        deviceTokenService.unregisterToken(currentUserProvider.getCurrentUserId(), token);
        return ResponseEntity.noContent().build();
    }
}
