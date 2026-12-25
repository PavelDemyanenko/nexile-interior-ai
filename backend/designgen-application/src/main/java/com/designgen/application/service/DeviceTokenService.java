package com.designgen.application.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.designgen.domain.model.DeviceToken;
import com.designgen.domain.repository.DeviceTokenRepository;

import lombok.RequiredArgsConstructor;

/**
 * Pure CRUD around {@link DeviceToken} - mirrors {@code NotificationService}'s role relative to
 * {@code AppNotification} (a thin persistence wrapper, no send/dispatch logic of its own).
 */
@Service
@RequiredArgsConstructor
public class DeviceTokenService {

  private final DeviceTokenRepository deviceTokenRepository;

  /**
   * Registers or reassigns a device token. A token belongs to exactly one current owner - if it's
   * already registered (e.g. under a different account that previously logged in on this device),
   * {@link DeviceTokenRepository#updateOwner} reassigns the existing row; otherwise a new row is
   * inserted. Not wrapped in a single upsert SQL statement to stay portable with the rest of this
   * codebase's conditional-update convention (see {@code UserRepository.claimFreeManualGeneration}).
   */
  public void registerToken(String userId, String token, String platform) {
    int updated = deviceTokenRepository.updateOwner(token, userId, platform);
    if (updated == 0) {
      deviceTokenRepository.save(
          DeviceToken.builder().token(token).userId(userId).platform(platform).build());
    }
  }

  public void unregisterToken(String userId, String token) {
    deviceTokenRepository.deleteByUserIdAndToken(userId, token);
  }

  /** Removes every registered device of the user (sign out everywhere, password reset). */
  public int unregisterAllTokens(String userId) {
    return deviceTokenRepository.deleteAllByUserId(userId);
  }

  public List<DeviceToken> getTokensForUser(String userId) {
    return deviceTokenRepository.findByUserId(userId);
  }
}
