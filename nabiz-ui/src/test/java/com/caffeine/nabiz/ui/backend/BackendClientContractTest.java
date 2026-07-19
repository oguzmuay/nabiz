package com.caffeine.nabiz.ui.backend;

import com.caffeine.nabiz.ui.security.BackendUserPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class BackendClientContractTest {

    @Test
    void campaignResponseCrossesAnExplicitUiOwnedContract() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://backend");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BackendClient client = client(builder);
        server.expect(requestTo("http://backend/campaigns"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjoxMjM0"))
                .andRespond(withSuccess("{\"campaigns\":[]}", MediaType.APPLICATION_JSON));

        var response = client.forward(request(HttpMethod.GET, "/campaigns"), null, principal());

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        server.verify();
    }

    @Test
    void malformedBusinessResponseFailsAtTheRestSeam() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://backend");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BackendClient client = client(builder);
        server.expect(requestTo("http://backend/basket/quote"))
                .andRespond(withSuccess("not-json", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.forward(request(HttpMethod.GET, "/basket/quote"), null, principal()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BasketQuote");
    }

    private BackendClient client(RestClient.Builder builder) {
        return new BackendClient(
                builder.build(),
                new ObjectMapper().findAndRegisterModules(),
                new BackendContractRegistry());
    }

    private MockHttpServletRequest request(HttpMethod method, String path) {
        return new MockHttpServletRequest(method.name(), path);
    }

    private BackendUserPrincipal principal() {
        return new BackendUserPrincipal(
                new BackendUser(7L, "user", List.of("ROLE_USER")), "user", "1234");
    }
}
