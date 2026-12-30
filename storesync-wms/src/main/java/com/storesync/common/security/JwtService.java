package com.storesync.common.security;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class JwtService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    private final ObjectMapper objectMapper;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.expiration-ms:1800000}")
    private long expirationMs;

    @Value("${app.jwt.issuer:storesync-wms}")
    private String issuer;

    private SecretKeySpec secretKeySpec;

    @PostConstruct
    void init() {
        byte[] keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes for HS256");
        }
        this.secretKeySpec = new SecretKeySpec(keyBytes, HMAC_ALGORITHM);
    }

    public String generateToken(UserPrincipal principal) {
        long nowSeconds = Instant.now().getEpochSecond();
        long expSeconds = nowSeconds + Math.max(1, expirationMs / 1000);

        Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", String.valueOf(principal.getId()));
        payload.put("tv", principal.getTokenVersion());
        payload.put("iss", issuer);
        payload.put("iat", nowSeconds);
        payload.put("exp", expSeconds);

        String headerPart = URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(header));
        String payloadPart = URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(payload));
        String signingInput = headerPart + "." + payloadPart;
        String signaturePart = URL_ENCODER.encodeToString(sign(signingInput));

        return signingInput + "." + signaturePart;
    }

    public Optional<JwtClaims> parseAndValidate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            byte[] headerBytes = URL_DECODER.decode(parts[0]);
            Map<String, Object> header = objectMapper.readValue(headerBytes, new TypeReference<>() {});
            if (!"HS256".equals(header.get("alg"))) {
                return Optional.empty();
            }

            String signingInput = parts[0] + "." + parts[1];
            byte[] expectedSig = sign(signingInput);
            byte[] actualSig = URL_DECODER.decode(parts[2]);
            // Constant-time comparison prevents timing side-channel attacks on signatures.
            if (!MessageDigest.isEqual(expectedSig, actualSig)) {
                return Optional.empty();
            }

            byte[] payloadBytes = URL_DECODER.decode(parts[1]);
            Map<String, Object> payload = objectMapper.readValue(payloadBytes, new TypeReference<>() {});

            if (!issuer.equals(payload.get("iss"))) {
                return Optional.empty();
            }
            Object expObj = payload.get("exp");
            if (!(expObj instanceof Number expNum) || expNum.longValue() <= Instant.now().getEpochSecond()) {
                return Optional.empty();
            }

            Object subObj = payload.get("sub");
            Object tvObj = payload.get("tv");
            if (!(subObj instanceof String subStr) || subStr.isBlank() || !(tvObj instanceof Number tvNum)) {
                return Optional.empty();
            }

            long userId = Long.parseLong(subStr);
            return Optional.of(new JwtClaims(userId, tvNum.intValue()));
        } catch (RuntimeException ex) {
            log.debug("Rejected invalid JWT token: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public long getExpirationSeconds() {
        return Math.max(1, expirationMs / 1000);
    }

    private byte[] sign(String signingInput) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(secretKeySpec);
            return mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }

    public record JwtClaims(Long userId, int tokenVersion) {
    }
}
