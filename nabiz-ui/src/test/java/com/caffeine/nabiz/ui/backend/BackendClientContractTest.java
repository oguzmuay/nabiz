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
        server.expect(requestTo("http://backend/basket"))
                .andRespond(withSuccess("not-json", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.forward(request(HttpMethod.GET, "/basket"), null, principal()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BasketQuote");
    }

    @Test
    void basketMutationResponseCrossesTheMessageContract() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://backend");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BackendClient client = client(builder);
        server.expect(requestTo("http://backend/basket/reserve?campaignId=11"))
                .andRespond(withSuccess(
                        "{\"message\":\"Basket item reserved successfully\"}",
                        MediaType.APPLICATION_JSON));
        MockHttpServletRequest request = request(HttpMethod.POST, "/basket/reserve");
        request.setQueryString("campaignId=11");

        var response = client.forward(request, null, principal());

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isNotEmpty();
        server.verify();
    }

    @Test
    void malformedBasketMutationMessageFailsAtTheRestSeam() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://backend");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BackendClient client = client(builder);
        server.expect(requestTo("http://backend/basket/pay"))
                .andRespond(withSuccess("not-json", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.forward(request(HttpMethod.POST, "/basket/pay"), null, principal()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MessageResponse");
    }

    @Test
    void userOrdersMessageUsesTheResponseContract() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://backend");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BackendClient client = client(builder);
        server.expect(requestTo("http://backend/orders?userId=7"))
                .andRespond(withSuccess(
                        "{\"message\":\"User orders retrieved successfully\"}",
                        MediaType.APPLICATION_JSON));
        MockHttpServletRequest request = request(HttpMethod.GET, "/orders");
        request.setQueryString("userId=7");

        var response = client.forward(request, null, principal());

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        server.verify();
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
