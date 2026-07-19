package com.caffeine.nabiz.ui.backend;

import com.caffeine.nabiz.ui.security.BackendUserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BackendProxyController {

    private final BackendClient backendClient;

    public BackendProxyController(BackendClient backendClient) {
        this.backendClient = backendClient;
    }

    @RequestMapping({
            "/campaigns", "/campaigns/**",
            "/basket", "/basket/**",
            "/orders", "/orders/**",
            "/api/admin/**"
    })
    public ResponseEntity<byte[]> forward(
            HttpServletRequest request,
            @RequestBody(required = false) byte[] body,
            @AuthenticationPrincipal BackendUserPrincipal principal) {
        return backendClient.forward(request, body, principal);
    }
}
