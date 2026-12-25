package com.designgen.domain.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One row per physical device/install (not per user - a user can have several devices). The
 * unique constraint is on {@code token} alone: a token belongs to exactly one current owner at a
 * time, so re-registering the same token under a different {@code userId} (re-login as another
 * account on the same device) must reassign the row rather than duplicate it - see
 * {@code DeviceTokenRepository.updateOwner}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "device_token", schema = "designgen")
public class DeviceToken {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotBlank
  @Column(nullable = false, unique = true, length = 4096)
  private String token;

  /** "ANDROID" | "IOS". */
  @NotBlank
  @Column(nullable = false, length = 10)
  private String platform;

  @NotBlank
  @Column(name = "user_id", nullable = false, length = 64)
  private String userId;

  @CreationTimestamp
  @Column(nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @UpdateTimestamp
  @Column(nullable = false)
  private LocalDateTime updatedAt;
}
