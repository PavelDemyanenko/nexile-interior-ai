package com.designgen.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.designgen.domain.model.DeviceToken;
import com.designgen.domain.repository.DeviceTokenRepository;

/**
 * A token belongs to exactly one current owner - re-registering it under a different userId
 * (re-login as another account on the same device) must reassign the row rather than duplicate
 * it, otherwise the previous owner would keep receiving push meant for whoever is logged in now.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("DeviceTokenService registration upsert")
class DeviceTokenServiceTest {

  @Mock private DeviceTokenRepository deviceTokenRepository;
  @InjectMocks private DeviceTokenService deviceTokenService;

  @Test
  @DisplayName("first registration of a new token inserts a row")
  void newTokenIsInserted() {
    when(deviceTokenRepository.updateOwner("tok-1", "user-a", "ANDROID")).thenReturn(0);

    deviceTokenService.registerToken("user-a", "tok-1", "ANDROID");

    ArgumentCaptor<DeviceToken> captor = ArgumentCaptor.forClass(DeviceToken.class);
    verify(deviceTokenRepository).save(captor.capture());
    DeviceToken saved = captor.getValue();
    assertThat(saved.getToken()).isEqualTo("tok-1");
    assertThat(saved.getUserId()).isEqualTo("user-a");
    assertThat(saved.getPlatform()).isEqualTo("ANDROID");
  }

  @Test
  @DisplayName("re-registering an existing token under a different user reassigns ownership, no duplicate row")
  void existingTokenReassignsOwnership() {
    when(deviceTokenRepository.updateOwner("tok-1", "user-b", "ANDROID")).thenReturn(1);

    deviceTokenService.registerToken("user-b", "tok-1", "ANDROID");

    verify(deviceTokenRepository, never()).save(any());
  }
}
