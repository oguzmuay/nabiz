package com.caffeine.nabiz.ui.security;

import com.caffeine.nabiz.ui.backend.BackendClient;
import com.caffeine.nabiz.ui.backend.BackendUser;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;

@Component
public class BackendAuthenticationProvider implements AuthenticationProvider {

    private final BackendClient backendClient;

    public BackendAuthenticationProvider(BackendClient backendClient) {
        this.backendClient = backendClient;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String username = authentication.getName();
        String password = authentication.getCredentials().toString();
        BackendUser user = backendClient.authenticate(username, password);
        BackendUserPrincipal principal = new BackendUserPrincipal(user, username, password);
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, principal.authorizationHeader(), principal.getAuthorities());
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
