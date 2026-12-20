package com.lsms.auth;

import com.lsms.common.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

/**
 * External integration 1: Google Sign-In.
 * Calls GET https://oauth2.googleapis.com/tokeninfo?id_token=... to verify the ID token the browser received
 * from Google, then checks that the token was issued for OUR client ID, by Google, for a verified email.
 */
@Component
public class GoogleTokenClient {
    private static final Logger log = LoggerFactory.getLogger(GoogleTokenClient.class);
    private static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");

    private final RestClient http;
    private final String tokenInfoUrl;
    private final String clientId;

    public GoogleTokenClient(@Value("${lsms.google.tokeninfo-url}") String tokenInfoUrl,
                             @Value("${lsms.google.client-id:}") String clientId,
                             @Value("${lsms.google.connect-timeout-ms}") long connectTimeoutMs,
                             @Value("${lsms.google.read-timeout-ms}") long readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.http = RestClient.builder().requestFactory(factory).build();
        this.tokenInfoUrl = tokenInfoUrl;
        this.clientId = clientId;
    }

    public GoogleIdentity verify(String idToken) {
        if (clientId == null || clientId.isBlank()) {
            throw new AppException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Google sign-in is not configured on the server. Staff can still log in with username and password.");
        }
        Map<String, Object> info;
        try {
            info = http.get()
                    .uri(tokenInfoUrl + "?id_token={token}", idToken)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {});
        } catch (HttpClientErrorException e) {
            // Google answers 400 for invalid or expired tokens.
            throw new AppException(HttpStatus.UNAUTHORIZED, "Google sign-in could not be verified. Please try again.");
        } catch (ResourceAccessException e) {
            log.warn("Google tokeninfo unreachable or timed out: {}", e.getMessage());
            throw googleDown();
        } catch (RestClientException e) {
            log.warn("Google tokeninfo error: {}", e.getMessage());
            throw googleDown();
        }
        if (info == null) throw googleDown();

        String aud = String.valueOf(info.get("aud"));
        String iss = String.valueOf(info.get("iss"));
        boolean emailVerified = "true".equals(String.valueOf(info.get("email_verified")));
        long exp = Long.parseLong(String.valueOf(info.getOrDefault("exp", "0")));
        if (!clientId.equals(aud) || !ISSUERS.contains(iss) || !emailVerified
                || Instant.ofEpochSecond(exp).isBefore(Instant.now())) {
            throw new AppException(HttpStatus.UNAUTHORIZED, "Google sign-in could not be verified. Please try again.");
        }
        return new GoogleIdentity(String.valueOf(info.get("sub")), String.valueOf(info.get("email")).toLowerCase(),
                (String) info.get("name"), (String) info.get("picture"));
    }

    private AppException googleDown() {
        return new AppException(HttpStatus.SERVICE_UNAVAILABLE,
                "Google sign-in is temporarily unavailable. Staff can still log in with username and password.");
    }
}
