package com.caffeine.nabiz.model.dto;

import java.util.List;

public record AuthenticatedUser(Long userId, String username, List<String> roles) {
}
