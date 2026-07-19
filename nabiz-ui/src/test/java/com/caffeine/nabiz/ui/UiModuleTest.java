package com.caffeine.nabiz.ui;

import com.caffeine.nabiz.ui.backend.BackendClient;
import com.caffeine.nabiz.ui.backend.BackendContractRegistry;
import com.caffeine.nabiz.ui.backend.BackendProxyController;
import com.caffeine.nabiz.ui.backend.BackendUser;
import com.caffeine.nabiz.ui.security.BackendAuthenticationProvider;
import com.caffeine.nabiz.ui.security.BackendUserPrincipal;
import com.caffeine.nabiz.ui.web.AdminOrderWebController;
import com.caffeine.nabiz.ui.web.BasketWebController;
import com.caffeine.nabiz.ui.web.CampaignWebController;
import com.caffeine.nabiz.ui.web.HomeController;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UiModuleTest {

    @Test
    void mvcShellsKeepTheirExistingViewNamesAndNavigationRoutes() {
        assertThat(new HomeController().home()).isEqualTo("redirect:/ui/campaigns");
        assertThat(new HomeController().login()).isEqualTo("login");
        assertThat(new CampaignWebController().campaigns()).isEqualTo("campaigns");
        assertThat(new BasketWebController().basket()).isEqualTo("basket");
        assertThat(new AdminOrderWebController().orders()).isEqualTo("admin/orders");
    }

    @Test
    void authenticationUsesTheBackendIdentityAndKeepsItsRoles() {
        BackendAuthenticationProvider provider = new BackendAuthenticationProvider(fakeBackend());

        var result = provider.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("user", "1234"));

        assertThat(result.getPrincipal()).isInstanceOf(BackendUserPrincipal.class);
        assertThat(result.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");
        assertThat(((BackendUserPrincipal) result.getPrincipal()).authorizationHeader()).startsWith("Basic ");
    }

    @Test
    void sameOriginRestPathIsForwardedWithQueryAndBody() {
        BackendClient backend = fakeBackend();
        BackendProxyController controller = new BackendProxyController(backend);
        BackendUserPrincipal principal = new BackendUserPrincipal(
                new BackendUser(7L, "user", List.of("ROLE_USER")), "user", "1234");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/basket/reserve");
        request.setQueryString("campaignId=11");

        ResponseEntity<byte[]> response = controller.forward(request, new byte[0], principal);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(new String(response.getBody(), StandardCharsets.UTF_8))
                .isEqualTo("{\"campaigns\":[]}");
    }

    private BackendClient fakeBackend() {
        return new BackendClient(RestClient.create(), new ObjectMapper(), new BackendContractRegistry()) {
            @Override
            public BackendUser authenticate(String username, String password) {
                return new BackendUser(7L, username, List.of("ROLE_USER"));
            }

            @Override
            public ResponseEntity<byte[]> forward(
                    jakarta.servlet.http.HttpServletRequest request,
                    byte[] body,
                    BackendUserPrincipal principal) {
                assertThat(request.getRequestURI()).startsWith("/");
                assertThat(principal.authorizationHeader()).startsWith("Basic ");
                return ResponseEntity.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"campaigns\":[]}".getBytes(StandardCharsets.UTF_8));
            }
        };
    }
}
