package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.security.AppUserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** REST authentication seam used by the separately deployed UI. */
@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {

    @GetMapping("/me")
    public AuthenticatedUser me(@AuthenticationPrincipal AppUserPrincipal principal) {
        List<String> roles = principal.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .toList();
        return new AuthenticatedUser(principal.getUserId(), principal.getUsername(), roles);
    }

    public record AuthenticatedUser(Long userId, String username, List<String> roles) {
    }
}
