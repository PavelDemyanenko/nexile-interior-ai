package com.designgen.domain.model;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "app_user", schema = "designgen")
public class User {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @NotBlank
  @Column(nullable = false, unique = true, length = 64)
  private String userId;

  @Email
  @NotBlank
  @Column(nullable = false, unique = true, length = 100)
  private String email;

  @NotBlank
  @Column(nullable = false, length = 100)
  private String username;

  @Column(length = 255)
  private String passwordHash;

  @Column(length = 100)
  private String firstName;

  @Column(length = 100)
  private String lastName;

  @Column(length = 20)
  private String phoneNumber;

  @Column(length = 50)
  private String identityHubUserId;

  @Builder.Default
  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(
      name = "user_roles",
      schema = "designgen",
      joinColumns = @JoinColumn(name = "user_id", referencedColumnName = "userId"))
  @Column(name = "role")
  private Set<String> roles = new HashSet<>();

  @Builder.Default
  @Column(nullable = false)
  private Boolean active = true;

  @Builder.Default
  @Column(nullable = false)
  private Boolean emailVerified = false;

  /** Gates only the automatic "design completed" email - an explicit resend always goes through. */
  @Builder.Default
  @Column(nullable = false)
  private Boolean emailNotificationsEnabled = true;

  /** "Новости и акции" - opt-in marketing/promo preference. Not yet read by any send path. */
  @Builder.Default
  @Column(nullable = false)
  private Boolean marketingEmailsEnabled = false;

  /** Gates push notifications - transactional parity with emailNotificationsEnabled, default on. */
  @Builder.Default
  @Column(nullable = false)
  private Boolean pushNotificationsEnabled = true;

  private LocalDateTime lastLoginAt;

  /** NULL = not yet claimed; a timestamp = claimed (also an audit trail of when). */
  private LocalDateTime freeManualGenerationClaimedAt;

  /** NULL = no deletion requested; set the moment the user asks to delete their account (deactivates
   * it and ends all sessions immediately - see AuthService#deleteAccount). The row itself is only
   * anonymized by the nightly AccountDeletionLifecycle job once anonymizedAt is still null and this
   * is older than the privacy policy's promised window. */
  private LocalDateTime deletionRequestedAt;

  /** NULL = not yet processed by AccountDeletionLifecycle; set once PII on this row has been scrubbed,
   * so the nightly job doesn't pick the same account up again. */
  private LocalDateTime anonymizedAt;

  @CreationTimestamp
  @Column(nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @UpdateTimestamp
  @Column(nullable = false)
  private LocalDateTime updatedAt;

  public void addRole(String role) {
    roles.add(role);
  }

  public void removeRole(String role) {
    roles.remove(role);
  }

  public boolean hasRole(String role) {
    return roles.contains(role);
  }

  public void activate() {
    this.active = true;
  }

  public void deactivate() {
    this.active = false;
  }

  public void updateLastLogin() {
    this.lastLoginAt = LocalDateTime.now();
  }
}
