package com.caffeine.nabiz.ui.security;

import com.caffeine.nabiz.ui.backend.BackendUser;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** UI session identity plus the credential used only by its backend REST adapter. */
public final class BackendUserPrincipal extends User {

    private final Long userId;
    private final String authorizationHeader;

    public BackendUserPrincipal(BackendUser user, String username, String password) {
        super(user.username(), "", user.roles().stream().map(SimpleGrantedAuthority::new).toList());
        this.userId = user.userId();
        this.authorizationHeader = "Basic " + Base64.getEncoder().encodeToString(
                (username + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    public Long userId() {
        return userId;
    }

    public String authorizationHeader() {
        return authorizationHeader;
    }
}
