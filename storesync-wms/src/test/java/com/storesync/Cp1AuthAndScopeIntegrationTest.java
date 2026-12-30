package com.storesync;

import com.storesync.auth.LoginRateLimiter;
import com.storesync.common.api.ApiResponse;
import com.storesync.common.audit.AuditLogRepository;
import com.storesync.common.security.SecurityUtils;
import com.storesync.user.Role;
import com.storesync.user.User;
import com.storesync.user.UserRepository;
import com.storesync.warehouse.Warehouse;
import com.storesync.warehouse.WarehouseRepository;
import com.storesync.warehouse.WarehouseScopeService;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(Cp1AuthAndScopeIntegrationTest.TestSecurityController.class)
class Cp1AuthAndScopeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WarehouseRepository warehouseRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private LoginRateLimiter loginRateLimiter;

    @BeforeEach
    void resetRateLimiter() {
        loginRateLimiter.clearAll();
    }

    @TestConfiguration
    static class TestSecurityConfig {
    }

    @RestController
    @RequestMapping("/api/test-cp1")
    @RequiredArgsConstructor
    static class TestSecurityController {

        private final WarehouseScopeService warehouseScopeService;

        @GetMapping("/manager-only")
        @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER')")
        public ApiResponse<String> managerOnly() {
            return ApiResponse.ok("manager-access-granted");
        }

        @GetMapping("/warehouses/{warehouseId}/scope-check")
        @PreAuthorize("hasAnyRole('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER')")
        public ApiResponse<String> checkScope(@PathVariable Long warehouseId) {
            warehouseScopeService.assertAccess(SecurityUtils.currentUserId(), warehouseId);
            return ApiResponse.ok("warehouse-access-granted");
        }
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void unauthenticatedRequestReturns401ApiResponse() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    @Test
    void seededOwnerCanLoginAndReceivesV3JwtPayloadAndAuditLog() throws Exception {
        long beforeAuditCount = auditLogRepository.count();

        String token = loginAndGetToken("owner@storesync.local", "Owner@12345");
        assertThat(token).isNotBlank();
        assertThat(auditLogRepository.count()).isGreaterThan(beforeAuditCount);

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.email").value("owner@storesync.local"))
                .andExpect(jsonPath("$.data.role").value("OWNER"))
                .andExpect(jsonPath("$.data.allWarehouses").value(true))
                .andExpect(jsonPath("$.data.warehouseIds").isEmpty());
    }

    @Test
    void unknownPropertiesValidationErrorsAndRateLimitReturnExpectedStatuses() throws Exception {
        // Unknown JSON field rejected with 400 (G8)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"owner@storesync.local\",\"password\":\"Owner@12345\",\"extraField\":\"bad\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());

        // 5 failed logins -> 6th attempt returns 429 TOO_MANY_REQUESTS
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"owner@storesync.local\",\"password\":\"WrongPass\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid email or password"));
        }

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"owner@storesync.local\",\"password\":\"Owner@12345\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("TOO_MANY_REQUESTS"));
    }

    @Test
    void changePasswordEnforcesPolicyAndInvalidatesOldTokensViaTokenVersion() throws Exception {
        User user = new User(
                "Pwd User",
                "pwd.user@test.local",
                passwordEncoder.encode("OldPass@1234"),
                Role.WORKER,
                null
        );
        userRepository.saveAndFlush(user);

        String oldToken = loginAndGetToken("pwd.user@test.local", "OldPass@1234");

        // Wrong old password
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"WrongOldPass1\",\"newPassword\":\"NewPass@1234\"}"))
                .andExpect(status().isUnprocessableEntity());

        // New password same as old
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"OldPass@1234\",\"newPassword\":\"OldPass@1234\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Weak password (no digit)
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"OldPass@1234\",\"newPassword\":\"OnlyLettersLong\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Valid password change bumps token_version -> oldToken immediately rejected with 401
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"OldPass@1234\",\"newPassword\":\"NewPass@1234\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());

        String newToken = loginAndGetToken("pwd.user@test.local", "NewPass@1234");
        assertThat(newToken).isNotBlank();
    }

    @Test
    void inactiveUserCannotLoginAndDeactivatedTokenIsRejected() throws Exception {
        User user = new User(
                "Temp Staff",
                "temp.staff@test.local",
                passwordEncoder.encode("Pass@12345"),
                Role.WORKER,
                null
        );
        user = userRepository.saveAndFlush(user);

        String token = loginAndGetToken("temp.staff@test.local", "Pass@12345");

        user.setActive(false);
        userRepository.saveAndFlush(user);

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"temp.staff@test.local\",\"password\":\"Pass@12345\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    @Test
    void roleChangeAppliesImmediatelyFromDbOnNextRequest() throws Exception {
        User worker = new User(
                "Promoted Staff",
                "promo.staff@test.local",
                passwordEncoder.encode("Pass@12345"),
                Role.WORKER,
                null
        );
        worker = userRepository.saveAndFlush(worker);

        String token = loginAndGetToken("promo.staff@test.local", "Pass@12345");

        mockMvc.perform(get("/api/test-cp1/manager-only")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        worker.setRole(Role.SALES_MANAGER);
        userRepository.saveAndFlush(worker);

        mockMvc.perform(get("/api/test-cp1/manager-only")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void managerScopeAllowsAssignedWarehouseAndBlocksOtherWarehouseWhileOwnerBypasses() throws Exception {
        Warehouse whA = warehouseRepository.saveAndFlush(
                new Warehouse("CP1-A", "CP1 Warehouse A", "Addr A", "Mumbai", "Maharashtra"));
        Warehouse whB = warehouseRepository.saveAndFlush(
                new Warehouse("CP1-B", "CP1 Warehouse B", "Addr B", "Pune", "Maharashtra"));

        User manager = new User(
                "Manager A",
                "mgr.a@test.local",
                passwordEncoder.encode("Manager@1234"),
                Role.WAREHOUSE_MANAGER,
                null
        );
        manager.getWarehouses().add(whA);
        userRepository.saveAndFlush(manager);

        String managerToken = loginAndGetToken("mgr.a@test.local", "Manager@1234");

        mockMvc.perform(get("/api/test-cp1/warehouses/" + whA.getId() + "/scope-check")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("warehouse-access-granted"));

        mockMvc.perform(get("/api/test-cp1/warehouses/" + whB.getId() + "/scope-check")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        String ownerToken = loginAndGetToken("owner@storesync.local", "Owner@12345");

        mockMvc.perform(get("/api/test-cp1/warehouses/" + whB.getId() + "/scope-check")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("warehouse-access-granted"));
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.expiresIn").value(1800))
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("accessToken").asString();
    }
}
