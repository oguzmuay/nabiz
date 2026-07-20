package com.caffeine.nabiz.model.dto.auth;

import java.util.List;

public record AuthenticatedUser(Long userId, String username, List<String> roles) {
}
