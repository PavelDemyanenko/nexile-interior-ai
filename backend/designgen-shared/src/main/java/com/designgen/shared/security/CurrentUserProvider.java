package com.designgen.shared.security;

public interface CurrentUserProvider {

    String getCurrentUserId();

    String getCurrentEmail();

    boolean hasRole(String role);
}
