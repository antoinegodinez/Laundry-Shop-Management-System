package com.lsms.notifications;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * External integration 2: EmailJS REST API.
 * POST https://api.emailjs.com/api/v1.0/email/send with JSON:
 *   { service_id, template_id, user_id (public key), accessToken (private key), template_params }
 * EmailJS answers 200 "OK" on success, or 4xx/5xx with a short text explaining the problem.
 * Timeouts: 3 s to connect, 5 s to read. Retries once, only for timeouts and 5xx errors.
 */
@Component
public class EmailJsClient {
    private static final Logger log = LoggerFactory.getLogger(EmailJsClient.class);

    private final RestClient http;
    private final String baseUrl;
    private final String serviceId;
    private final String templateId;
    private final String publicKey;
    private final String privateKey;
    private final int maxAttempts;

    public EmailJsClient(@Value("${lsms.emailjs.base-url}") String baseUrl,
                         @Value("${lsms.emailjs.service-id:}") String serviceId,
                         @Value("${lsms.emailjs.template-id:}") String templateId,
                         @Value("${lsms.emailjs.public-key:}") String publicKey,
                         @Value("${lsms.emailjs.private-key:}") String privateKey,
                         @Value("${lsms.emailjs.connect-timeout-ms}") long connectTimeoutMs,
                         @Value("${lsms.emailjs.read-timeout-ms}") long readTimeoutMs,
                         @Value("${lsms.emailjs.max-attempts}") int maxAttempts) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.http = RestClient.builder().requestFactory(factory).build();
        this.baseUrl = baseUrl;
        this.serviceId = serviceId;
        this.templateId = templateId;
        this.publicKey = publicKey;
        this.privateKey = privateKey;
        this.maxAttempts = Math.max(1, maxAttempts);
    }

    public boolean isConfigured() {
        return !(blank(serviceId) || blank(templateId) || blank(publicKey) || blank(privateKey) || blank(baseUrl));
    }

    public EmailResult send(Map<String, String> templateParams) {
        if (!isConfigured()) {
            return new EmailResult(EmailResult.Status.FAILED, null, "NOT_CONFIGURED",
                    "Email is not configured on the server.");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service_id", serviceId);
        body.put("template_id", templateId);
        body.put("user_id", publicKey);
        body.put("accessToken", privateKey);
        body.put("template_params", templateParams);

        EmailResult last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                ResponseEntity<String> res = http.post().uri(baseUrl)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .toEntity(String.class);
                return new EmailResult(EmailResult.Status.SENT, res.getStatusCode().value(), null, "Receipt emailed.");
            } catch (HttpStatusCodeException e) {
                int code = e.getStatusCode().value();
                String providerText = shorten(e.getResponseBodyAsString());
                log.warn("EmailJS returned HTTP {} (attempt {}): {}", code, attempt, providerText);
                last = new EmailResult(EmailResult.Status.FAILED, code,
                        e.getStatusCode().is4xxClientError() ? "REJECTED" : "PROVIDER_ERROR", providerText);
                if (e.getStatusCode().is4xxClientError()) break;   // a wrong key will not fix itself: no retry
            } catch (ResourceAccessException e) {
                log.warn("EmailJS unreachable or timed out (attempt {}): {}", attempt, e.getMessage());
                last = new EmailResult(EmailResult.Status.FAILED, null, "TIMEOUT_OR_UNREACHABLE",
                        "Email service did not respond in time.");
            } catch (RestClientException e) {
                log.warn("EmailJS call failed (attempt {}): {}", attempt, e.getMessage());
                last = new EmailResult(EmailResult.Status.FAILED, null, "ERROR", "Email service error.");
            }
        }
        return last;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String shorten(String s) {
        if (s == null || s.isBlank()) return "No details from email service.";
        return s.length() > 200 ? s.substring(0, 200) : s;
    }
}
