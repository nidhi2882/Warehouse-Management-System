package com.storesync;

import com.storesync.inventory.InventoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class Cp3InventoryApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InventoryService inventoryService;

    @Test
    void inventoryEndpointsEnforceScopesRolesPaginationAndStockDeactivationRules() throws Exception {
        String ownerToken = login("owner@storesync.local", "Owner@12345");

        long wh1 = createWarehouse(ownerToken, "WH-INV-1", "Mumbai Inv", "Mumbai", "Maharashtra");
        long wh2 = createWarehouse(ownerToken, "WH-INV-2", "Pune Inv", "Pune", "Maharashtra");

        createUser(ownerToken, "Mgr One", "mgr.inv1@test.local", "Pass@12345", "WAREHOUSE_MANAGER", "[" + wh1 + "]");
        createUser(ownerToken, "Sales One", "sales.inv1@test.local", "Pass@12345", "SALES_MANAGER", "[" + wh1 + "]");
        createUser(ownerToken, "Worker One", "wrk.inv1@test.local", "Pass@12345", "WORKER", "[" + wh1 + "]");

        String mgrToken = login("mgr.inv1@test.local", "Pass@12345");
        String salesToken = login("sales.inv1@test.local", "Pass@12345");
        String workerToken = login("wrk.inv1@test.local", "Pass@12345");

        long bin1 = createLocation(mgrToken, wh1, "S-01");
        long prod1 = createProduct(mgrToken, "SKU-INV-01", "Widget One");
        long prod2 = createProduct(mgrToken, "SKU-INV-02", "Widget Low");

        // Set reorder levels: prod1 level 5, prod2 level 10 (with 0 stock)
        mockMvc.perform(put("/api/warehouses/" + wh1 + "/reorder-levels/" + prod1)
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"level\":5}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/warehouses/" + wh1 + "/reorder-levels/" + prod2)
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"level\":10}"))
                .andExpect(status().isOk());

        // Adjust +12 for prod1 in bin1
        mockMvc.perform(post("/api/warehouses/" + wh1 + "/stock/adjustments")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + prod1 + ",\"locationId\":" + bin1
                                + ",\"quantity\":12,\"reason\":\"FOUND\",\"note\":\"Opening count\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.onHand").value(12))
                .andExpect(jsonPath("$.data.available").value(12));

        // Deactivating a location or warehouse that holds stock is blocked (422)
        mockMvc.perform(patch("/api/locations/" + bin1 + "/status")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_RULE_VIOLATION"));

        mockMvc.perform(patch("/api/warehouses/" + wh1 + "/status")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_RULE_VIOLATION"));

        // Warehouse stock (paginated)
        mockMvc.perform(get("/api/warehouses/" + wh1 + "/stock?page=0&size=20")
                        .header("Authorization", "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].available").value(12));

        // Cross-warehouse stock access -> 403
        mockMvc.perform(get("/api/warehouses/" + wh2 + "/stock")
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());

        // Max page size > 100 rejected
        mockMvc.perform(get("/api/warehouses/" + wh1 + "/stock?size=101")
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isBadRequest());

        // Low stock list includes prod2 (0 <= 10) and excludes prod1 (12 > 5)
        mockMvc.perform(get("/api/warehouses/" + wh1 + "/stock/low")
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].productSku").value("SKU-INV-02"))
                .andExpect(jsonPath("$.data.content[0].deficit").value(10));

        // Sales manager and worker cannot access low stock or adjustments
        mockMvc.perform(get("/api/warehouses/" + wh1 + "/stock/low")
                        .header("Authorization", "Bearer " + salesToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/warehouses/" + wh1 + "/stock/adjustments")
                        .header("Authorization", "Bearer " + salesToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + prod1 + ",\"locationId\":" + bin1
                                + ",\"quantity\":1,\"reason\":\"FOUND\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/warehouses/" + wh1 + "/stock")
                        .header("Authorization", "Bearer " + workerToken))
                .andExpect(status().isForbidden());

        // Owner stock summary across warehouses
        mockMvc.perform(get("/api/stock/summary?productId=" + prod1)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].available").value(12));

        mockMvc.perform(get("/api/stock/summary?productId=" + prod1)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());

        // Product movements history (scoped)
        mockMvc.perform(get("/api/products/" + prod1 + "/movements?warehouseId=" + wh1)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].movementType").value("ADJUST"));

        mockMvc.perform(get("/api/products/" + prod1 + "/movements?warehouseId=" + wh2)
                        .header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("accessToken").asString();
    }

    private long createWarehouse(String token, String code, String name, String city, String state) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"code\":\"%s\",\"name\":\"%s\",\"city\":\"%s\",\"state\":\"%s\"}",
                                code, name, city, state)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private void createUser(String token, String name, String email, String password, String role, String warehousesJson) throws Exception {
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"name\":\"%s\",\"email\":\"%s\",\"password\":\"%s\",\"role\":\"%s\",\"warehouseIds\":%s}",
                                name, email, password, role, warehousesJson)))
                .andExpect(status().isCreated());
    }

    private long createLocation(String token, long whId, String code) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/warehouses/" + whId + "/locations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createProduct(String token, String sku, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"" + sku + "\",\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }
}
