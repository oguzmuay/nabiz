package com.caffeine.nabiz.ui.backend;

import java.util.List;

/** Explicit DTO returned by the backend authentication REST endpoint. */
public record BackendUser(Long userId, String username, List<String> roles) {
}
