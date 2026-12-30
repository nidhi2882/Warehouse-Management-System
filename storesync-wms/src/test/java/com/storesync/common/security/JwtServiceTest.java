package com.storesync.common.security;

import com.storesync.user.Role;
import com.storesync.user.UserAuthSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private JwtService jwtService;
    private UserPrincipal principal;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(JsonMapper.builder().build());
        ReflectionTestUtils.setField(jwtService, "jwtSecret", "test-secret-key-at-least-32-bytes-long-123456");
        ReflectionTestUtils.setField(jwtService, "expirationMs", 1_800_000L);
        ReflectionTestUtils.setField(jwtService, "issuer", "storesync-wms");
        jwtService.init();

        UserAuthSnapshot snapshot = new UserAuthSnapshot(
                7L,
                "Test Manager",
                "mgr@storesync.local",
                "encoded",
                Role.WAREHOUSE_MANAGER,
                "9999999999",
                true,
                2,
                Set.of(1L, 3L)
        );
        principal = new UserPrincipal(snapshot);
    }

    @Test
    void generateAndValidateTokenSucceedsWithoutRoleClaim() {
        String token = jwtService.generateToken(principal);

        Optional<JwtService.JwtClaims> claims = jwtService.parseAndValidate(token);

        assertThat(claims).isPresent();
        assertThat(claims.get().userId()).isEqualTo(7L);
        assertThat(claims.get().tokenVersion()).isEqualTo(2);

        String payloadJson = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);
        assertThat(payloadJson).doesNotContain("\"role\"");
        assertThat(payloadJson).contains("\"tv\":2");
    }

    @Test
    void tamperedAndAlgNoneTokensAreRejected() {
        String token = jwtService.generateToken(principal);
        String[] parts = token.split("\\.");
        String tampered = parts[0] + "." + parts[1] + ".invalidSignature";

        String algNoneHeader = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String algNoneToken = algNoneHeader + "." + parts[1] + ".";

        assertThat(jwtService.parseAndValidate(tampered)).isEmpty();
        assertThat(jwtService.parseAndValidate(algNoneToken)).isEmpty();
        assertThat(jwtService.parseAndValidate("not-a-jwt")).isEmpty();
        assertThat(jwtService.parseAndValidate("")).isEmpty();
    }

    @Test
    void expiredAndWrongIssuerTokensAreRejected() throws Exception {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String headerB64 = encoder.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

        long pastExp = (System.currentTimeMillis() / 1000L) - 60L;
        String expiredPayload = "{\"sub\":\"7\",\"tv\":2,\"iss\":\"storesync-wms\",\"exp\":" + pastExp + "}";
        String expiredInput = headerB64 + "." + encoder.encodeToString(expiredPayload.getBytes(StandardCharsets.UTF_8));

        long futureExp = (System.currentTimeMillis() / 1000L) + 600L;
        String wrongIssuerPayload = "{\"sub\":\"7\",\"tv\":2,\"iss\":\"other-app\",\"exp\":" + futureExp + "}";
        String wrongIssuerInput = headerB64 + "." + encoder.encodeToString(wrongIssuerPayload.getBytes(StandardCharsets.UTF_8));

        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(
                "test-secret-key-at-least-32-bytes-long-123456".getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"));

        String expiredSig = encoder.encodeToString(mac.doFinal(expiredInput.getBytes(StandardCharsets.UTF_8)));
        String wrongIssuerSig = encoder.encodeToString(mac.doFinal(wrongIssuerInput.getBytes(StandardCharsets.UTF_8)));

        assertThat(jwtService.parseAndValidate(expiredInput + "." + expiredSig)).isEmpty();
        assertThat(jwtService.parseAndValidate(wrongIssuerInput + "." + wrongIssuerSig)).isEmpty();
    }
}
