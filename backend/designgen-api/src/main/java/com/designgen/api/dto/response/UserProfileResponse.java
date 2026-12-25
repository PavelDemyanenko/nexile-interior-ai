package com.designgen.api.dto.response;

import java.time.LocalDateTime;
import java.util.Set;

import com.designgen.domain.model.User;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserProfileResponse {

    private String userId;
    private String email;
    private String username;
    private String firstName;
    private String lastName;
    private String phoneNumber;
    private Set<String> roles;
    private Boolean emailVerified;
    private Boolean active;
    private Boolean emailNotificationsEnabled;
    private Boolean marketingEmailsEnabled;
    private Boolean pushNotificationsEnabled;
    private LocalDateTime createdAt;
    private LocalDateTime lastLoginAt;

    public static UserProfileResponse from(User user) {
        if (user == null) return null;
        return UserProfileResponse.builder()
                .userId(user.getUserId())
                .email(user.getEmail())
                .username(user.getUsername())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .phoneNumber(user.getPhoneNumber())
                .roles(user.getRoles())
                .emailVerified(user.getEmailVerified())
                .active(user.getActive())
                .emailNotificationsEnabled(user.getEmailNotificationsEnabled())
                .marketingEmailsEnabled(user.getMarketingEmailsEnabled())
                .pushNotificationsEnabled(user.getPushNotificationsEnabled())
                .createdAt(user.getCreatedAt())
                .lastLoginAt(user.getLastLoginAt())
                .build();
    }
}
