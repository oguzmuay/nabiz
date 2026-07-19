package com.caffeine.nabiz.ui.backend;

import com.caffeine.nabiz.ui.security.BackendUserPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.util.Optional;

@Component
public class BackendClient {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final BackendContractRegistry contractRegistry;

    public BackendClient(
            RestClient nabizBackendRestClient,
            ObjectMapper objectMapper,
            BackendContractRegistry contractRegistry) {
        this.restClient = nabizBackendRestClient;
        this.objectMapper = objectMapper;
        this.contractRegistry = contractRegistry;
    }

    public BackendUser authenticate(String username, String password) {
        try {
            BackendUser user = restClient.get()
                    .uri("/api/auth/me")
                    .headers(headers -> headers.setBasicAuth(username, password))
                    .retrieve()
                    .body(BackendUser.class);
            if (user == null) {
                throw new AuthenticationServiceException("Backend boş kimlik yanıtı döndürdü");
            }
            return user;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 401) {
                throw new BadCredentialsException("Kullanıcı adı veya parola hatalı", exception);
            }
            throw new AuthenticationServiceException("Backend kimlik doğrulama isteğini reddetti", exception);
        } catch (RestClientException exception) {
            throw new AuthenticationServiceException("Backend kimlik servisine erişilemiyor", exception);
        }
    }

    public ResponseEntity<byte[]> forward(
            HttpServletRequest request,
            byte[] body,
            BackendUserPrincipal principal) {
        String target = request.getRequestURI()
                + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
        org.springframework.http.HttpMethod method = org.springframework.http.HttpMethod.valueOf(request.getMethod());
        Optional<BackendContractRegistry.Contract> contract = contractRegistry.find(method, request.getRequestURI());
        contract.map(BackendContractRegistry.Contract::requestType)
                .filter(type -> body != null && body.length > 0)
                .ifPresent(type -> validateContract(body, type, "istek"));
        RestClient.RequestBodySpec outgoing = restClient
                .method(method)
                .uri(target)
                .header(HttpHeaders.AUTHORIZATION, principal.authorizationHeader())
                .accept(MediaType.APPLICATION_JSON);
        String contentType = request.getContentType();
        if (contentType != null) {
            outgoing.contentType(MediaType.parseMediaType(contentType));
        }
        if (body != null && body.length > 0) {
            outgoing.body(body);
        }
        return outgoing.exchange((outgoingRequest, incoming) -> {
            HttpHeaders headers = new HttpHeaders();
            if (incoming.getHeaders().getContentType() != null) {
                headers.setContentType(incoming.getHeaders().getContentType());
            }
            if (incoming.getHeaders().getLocation() != null) {
                headers.setLocation(incoming.getHeaders().getLocation());
            }
            try {
                byte[] responseBody = incoming.getBody().readAllBytes();
                if (incoming.getStatusCode().is2xxSuccessful() && responseBody.length > 0) {
                    contract.map(BackendContractRegistry.Contract::responseType)
                            .ifPresent(type -> validateContract(responseBody, type, "yanıt"));
                }
                return new ResponseEntity<>(responseBody, headers, incoming.getStatusCode());
            } catch (IOException exception) {
                throw new IllegalStateException("Backend yanıtı okunamadı", exception);
            }
        });
    }

    private void validateContract(byte[] payload, Class<?> type, String direction) {
        try {
            objectMapper.readValue(payload, type);
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Backend REST " + direction + " sözleşmesiyle uyuşmuyor: " + type.getSimpleName(),
                    exception);
        }
    }
}
