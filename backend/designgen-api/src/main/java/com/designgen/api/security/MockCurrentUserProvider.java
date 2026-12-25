package com.designgen.api.security;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.designgen.shared.security.CurrentUserProvider;

@Component
@ConditionalOnProperty(name = "security.enabled", havingValue = "false", matchIfMissing = false)
public class MockCurrentUserProvider implements CurrentUserProvider {

    private static final String MOCK_USER_ID = "test-user-1";
    private static final String MOCK_EMAIL = "test@designgen.local";
    private static final List<String> MOCK_ROLES = List.of("USER", "ADMIN", "PREMIUM");

    @Override
    public String getCurrentUserId() {
        return MOCK_USER_ID;
    }

    @Override
    public String getCurrentEmail() {
        return MOCK_EMAIL;
    }

    @Override
    public boolean hasRole(String role) {
        return MOCK_ROLES.contains(role);
    }
}
