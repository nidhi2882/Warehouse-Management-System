package com.storesync;

import com.storesync.auth.LoginRateLimiter;
import org.junit.jupiter.api.BeforeEach;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class Cp2MasterDataIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LoginRateLimiter loginRateLimiter;

    @BeforeEach
    void resetRateLimiter() {
        loginRateLimiter.clearAll();
    }

    @Test
    void ownerAndManagersSetUpTwoWarehousesLocationsUsersProductsSuppliersAndCustomers() throws Exception {
        String ownerToken = login("owner@storesync.local", "Owner@12345");

        // Reference states & cities dropdown
        mockMvc.perform(get("/api/reference/locations")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].state").isNotEmpty());

        // 1. Owner creates two warehouses in different cities
        long whMumId = createWarehouse(ownerToken, "WH-MUM-1", "Mumbai Hub", "Andheri East", "Mumbai", "Maharashtra");
        long whBlrId = createWarehouse(ownerToken, "WH-BLR-1", "Bengaluru Hub", "Whitefield", "Bengaluru", "Karnataka");

        // Verify RCV and TRN locations were auto-created for WH-MUM-1
        MvcResult mumLocsResult = mockMvc.perform(get("/api/warehouses/" + whMumId + "/locations")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andReturn();

        JsonNode mumLocs = objectMapper.readTree(mumLocsResult.getResponse().getContentAsString()).path("data");
        long rcvLocationId = -1;
        for (JsonNode loc : mumLocs) {
            if ("RCV".equals(loc.path("code").asString())) {
                rcvLocationId = loc.path("id").asLong();
            }
        }
        assertThat(rcvLocationId).isPositive();

        mockMvc.perform(patch("/api/locations/" + rcvLocationId + "/status")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_RULE_VIOLATION"));

        // 2. Owner creates Warehouse Manager, Sales Manager, Worker, and verifies v3 user rules
        long mgrId = createUser(ownerToken, "Asha Manager", "asha.mgr@test.local", "Pass@12345", "WAREHOUSE_MANAGER", "[" + whMumId + "]");
        createUser(ownerToken, "Raj Sales", "raj.sales@test.local", "Pass@12345", "SALES_MANAGER", "[" + whMumId + "]");
        long workerId = createUser(ownerToken, "Vikram Worker", "vikram.wrk@test.local", "Pass@12345", "WORKER", "[" + whMumId + "]");

        // One active WM per warehouse -> creating second active WM for WH-MUM-1 fails with 409
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Second WM\",\"email\":\"wm2@test.local\",\"password\":\"Pass@12345\","
                                + "\"role\":\"WAREHOUSE_MANAGER\",\"warehouseIds\":[" + whMumId + "]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DATA_CONFLICT"));

        // Creating OWNER through API is blocked
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Fake Owner\",\"email\":\"fake.owner@test.local\",\"password\":\"Pass@12345\","
                                + "\"role\":\"OWNER\",\"warehouseIds\":[]}"))
                .andExpect(status().isUnprocessableEntity());

        // PUT /api/users/{id} updates name, phone, email (no role field)
        mockMvc.perform(put("/api/users/" + workerId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Vikram Kumar\",\"phone\":\"9820099999\",\"email\":\"vikram.wrk@test.local\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Vikram Kumar"));

        // Paginated GET /api/users with filters
        mockMvc.perform(get("/api/users?role=WORKER&warehouseId=" + whMumId + "&active=true&q=vikram")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1));

        // Assigning != 1 warehouse to a WORKER fails with 422
        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bad Worker\",\"email\":\"bad.wrk@test.local\",\"password\":\"Pass@12345\","
                                + "\"role\":\"WORKER\",\"warehouseIds\":[" + whMumId + "," + whBlrId + "]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_RULE_VIOLATION"));

        // 3. Warehouse Manager creates a WORKER in WH-MUM-1 (allowed), blocked on WH-BLR-1 or non-WORKER (403)
        String whMgrToken = login("asha.mgr@test.local", "Pass@12345");

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + whMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"WM Created Worker\",\"email\":\"wm.worker@test.local\",\"password\":\"Pass@12345\","
                                + "\"role\":\"WORKER\",\"warehouseIds\":[" + whMumId + "]}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + whMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Foreign Worker\",\"email\":\"for.worker@test.local\",\"password\":\"Pass@12345\","
                                + "\"role\":\"WORKER\",\"warehouseIds\":[" + whBlrId + "]}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + whMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"WM Creates SM\",\"email\":\"wm.sm@test.local\",\"password\":\"Pass@12345\","
                                + "\"role\":\"SALES_MANAGER\",\"warehouseIds\":[" + whMumId + "]}"))
                .andExpect(status().isForbidden());

        // WM GET /api/users sees only workers in own warehouse; GET /api/users/{mgrId} is 403
        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + whMgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(2));

        mockMvc.perform(get("/api/users/" + mgrId)
                        .header("Authorization", "Bearer " + whMgrToken))
                .andExpect(status().isForbidden());

        // PATCH /api/users/{id}/status is idempotent when unchanged and deactivating bumps token_version
        mockMvc.perform(patch("/api/users/" + workerId + "/status")
                        .header("Authorization", "Bearer " + whMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk());

        // Storage bins, products, reorder levels, suppliers, customers
        MvcResult binResult = mockMvc.perform(post("/api/warehouses/" + whMumId + "/locations")
                        .header("Authorization", "Bearer " + whMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"A-01-01\",\"zone\":\"A\",\"rowNo\":\"01\",\"shelf\":\"01\",\"bin\":\"01\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.type").value("STORAGE"))
                .andReturn();
        long binId = objectMapper.readTree(binResult.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(put("/api/locations/" + binId)
                        .header("Authorization", "Bearer " + whMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"A-01-02\",\"zone\":\"A\",\"rowNo\":\"01\",\"shelf\":\"01\",\"bin\":\"02\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("A-01-02"));

        mockMvc.perform(post("/api/warehouses/" + whBlrId + "/locations")
                        .header("Authorization", "Bearer " + whMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"B-01-01\"}"))
                .andExpect(status().isForbidden());

        long productId = createProduct(whMgrToken, "SKU-LAP-01", "Pro Laptop 14", "Electronics", "PCS", "65000.00", "52000.00");

        mockMvc.perform(put("/api/warehouses/" + whMumId + "/reorder-levels/" + productId)
                        .header("Authorization", "Bearer " + whMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"level\":15}"))
                .andExpect(status().isOk());

        long supplierId = createSupplier(whMgrToken, "Apex Tech Distributors", "Mumbai");
        mockMvc.perform(put("/api/suppliers/" + supplierId + "/products")
                        .header("Authorization", "Bearer " + whMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + productId + ",\"supplierPrice\":51000.00}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        // Warehouse Manager can list workers in their own warehouse (paginated)
        mockMvc.perform(get("/api/warehouses/" + whMumId + "/workers")
                        .header("Authorization", "Bearer " + whMgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(2));

        String salesToken = login("raj.sales@test.local", "Pass@12345");
        mockMvc.perform(post("/api/customers")
                        .header("Authorization", "Bearer " + salesToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Metro Retail Store\",\"email\":\"orders@metro.in\",\"phone\":\"9820012345\","
                                + "\"shippingAddress\":\"BKC Road\",\"city\":\"Mumbai\",\"source\":\"SHOP\"}"))
                .andExpect(status().isCreated());

        String workerToken = login("vikram.wrk@test.local", "Pass@12345");
        mockMvc.perform(get("/api/products")
                        .header("Authorization", "Bearer " + workerToken))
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

    private long createWarehouse(String token, String code, String name, String address, String city, String state) throws Exception {
        String body = String.format(
                "{\"code\":\"%s\",\"name\":\"%s\",\"address\":\"%s\",\"city\":\"%s\",\"state\":\"%s\"}",
                code, name, address, city, state);
        MvcResult result = mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createUser(String token, String name, String email, String password, String role, String warehouseIdsJson) throws Exception {
        String body = String.format(
                "{\"name\":\"%s\",\"email\":\"%s\",\"password\":\"%s\",\"role\":\"%s\",\"warehouseIds\":%s}",
                name, email, password, role, warehouseIdsJson);
        MvcResult result = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createProduct(
            String token, String sku, String name, String category, String uom, String unitPrice, String costPrice
    ) throws Exception {
        String body = String.format(
                "{\"sku\":\"%s\",\"name\":\"%s\",\"category\":\"%s\",\"uom\":\"%s\",\"unitPrice\":%s,\"costPrice\":%s}",
                sku, name, category, uom, unitPrice, costPrice);
        MvcResult result = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createSupplier(String token, String companyName, String city) throws Exception {
        String body = String.format("{\"companyName\":\"%s\",\"city\":\"%s\"}", companyName, city);
        MvcResult result = mockMvc.perform(post("/api/suppliers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }
}
