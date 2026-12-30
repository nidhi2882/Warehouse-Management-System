package com.storesync;

import com.storesync.inventory.InventoryService;
import com.storesync.procurement.PurchaseOrder;
import com.storesync.procurement.PurchaseOrderRepository;
import com.storesync.procurement.PurchaseOrderStatus;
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
class Cp5ProcurementCrudIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    private InventoryService inventoryService;

    @Test
    void purchaseOrderGrnAndDamageReportCrudRespectScopesAndRules() throws Exception {
        String ownerToken = login("owner@storesync.local", "Owner@12345");

        long wh1 = createWarehouse(ownerToken, "WH-CP5-1", "Mumbai CP5", "Mumbai", "Maharashtra");
        long wh2 = createWarehouse(ownerToken, "WH-CP5-2", "Pune CP5", "Pune", "Maharashtra");

        createUser(ownerToken, "WM One", "wm.cp5.1@test.local", "Pass@12345", "WAREHOUSE_MANAGER", "[" + wh1 + "]");
        createUser(ownerToken, "SM One", "sm.cp5.1@test.local", "Pass@12345", "SALES_MANAGER", "[" + wh1 + "]");
        createUser(ownerToken, "Worker One", "wrk.cp5.1@test.local", "Pass@12345", "WORKER", "[" + wh1 + "]");

        String wmToken = login("wm.cp5.1@test.local", "Pass@12345");
        String smToken = login("sm.cp5.1@test.local", "Pass@12345");
        String workerToken = login("wrk.cp5.1@test.local", "Pass@12345");

        long prod1 = createProduct(wmToken, "SKU-CP5-01", "CP5 Laptop");
        long supplier1 = createSupplier(wmToken, "Apex CP5 Supplies");

        // SM and Worker blocked from PO endpoints
        mockMvc.perform(get("/api/purchase-orders")
                        .header("Authorization", "Bearer " + smToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/purchase-orders")
                        .header("Authorization", "Bearer " + workerToken))
                .andExpect(status().isForbidden());

        // WM cannot create PO for another warehouse
        mockMvc.perform(post("/api/purchase-orders")
                        .header("Authorization", "Bearer " + wmToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplierId\":" + supplier1 + ",\"warehouseId\":" + wh2
                                + ",\"items\":[{\"productId\":" + prod1 + ",\"orderedQty\":10,\"unitCost\":500.00}]}"))
                .andExpect(status().isForbidden());

        // Create DRAFT PO
        MvcResult poRes = mockMvc.perform(post("/api/purchase-orders")
                        .header("Authorization", "Bearer " + wmToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplierId\":" + supplier1 + ",\"warehouseId\":" + wh1
                                + ",\"items\":[{\"productId\":" + prod1 + ",\"orderedQty\":10,\"unitCost\":500.00}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        JsonNode poData = objectMapper.readTree(poRes.getResponse().getContentAsString()).path("data");
        long poId = poData.path("id").asLong();

        // Update DRAFT PO (orderedQty 10 -> 12)
        MvcResult poUpdRes = mockMvc.perform(put("/api/purchase-orders/" + poId)
                        .header("Authorization", "Bearer " + wmToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplierId\":" + supplier1 + ",\"warehouseId\":" + wh1
                                + ",\"items\":[{\"productId\":" + prod1 + ",\"orderedQty\":12,\"unitCost\":480.00}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].orderedQty").value(12))
                .andReturn();
        long poItemId = objectMapper.readTree(poUpdRes.getResponse().getContentAsString())
                .path("data").path("items").get(0).path("id").asLong();

        // Creating GRN against DRAFT PO fails (422)
        mockMvc.perform(post("/api/purchase-orders/" + poId + "/grns")
                        .header("Authorization", "Bearer " + wmToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":[{\"poItemId\":" + poItemId + ",\"receivedQty\":5,\"acceptedQty\":5,\"damagedQty\":0}]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_RULE_VIOLATION"));

        // Move PO to SENT in DB for GRN CRUD test (send() is hand-written later)
        PurchaseOrder po = purchaseOrderRepository.findById(poId).orElseThrow();
        po.setStatus(PurchaseOrderStatus.SENT);
        purchaseOrderRepository.save(po);

        // Editing non-DRAFT PO fails (422)
        mockMvc.perform(put("/api/purchase-orders/" + poId)
                        .header("Authorization", "Bearer " + wmToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supplierId\":" + supplier1 + ",\"warehouseId\":" + wh1
                                + ",\"items\":[{\"productId\":" + prod1 + ",\"orderedQty\":15,\"unitCost\":480.00}]}"))
                .andExpect(status().isUnprocessableEntity());

        // Bad GRN line math (received != accepted + damaged) fails (422)
        mockMvc.perform(post("/api/purchase-orders/" + poId + "/grns")
                        .header("Authorization", "Bearer " + wmToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":[{\"poItemId\":" + poItemId + ",\"receivedQty\":5,\"acceptedQty\":4,\"damagedQty\":0}]}"))
                .andExpect(status().isUnprocessableEntity());

        // Over-receipt fails (422)
        mockMvc.perform(post("/api/purchase-orders/" + poId + "/grns")
                        .header("Authorization", "Bearer " + wmToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":[{\"poItemId\":" + poItemId + ",\"receivedQty\":13,\"acceptedQty\":13,\"damagedQty\":0}]}"))
                .andExpect(status().isUnprocessableEntity());

        // Create DRAFT GRN with 2 damaged
        MvcResult grnRes = mockMvc.perform(post("/api/purchase-orders/" + poId + "/grns")
                        .header("Authorization", "Bearer " + wmToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"Delivery 1\",\"lines\":[{\"poItemId\":" + poItemId
                                + ",\"receivedQty\":10,\"acceptedQty\":8,\"damagedQty\":2}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        JsonNode grnData = objectMapper.readTree(grnRes.getResponse().getContentAsString()).path("data");
        long grnId = grnData.path("id").asLong();
        long grnLineId = grnData.path("lines").get(0).path("id").asLong();

        // Add and list damage report
        mockMvc.perform(post("/api/grn-lines/" + grnLineId + "/damage-reports")
                        .header("Authorization", "Bearer " + wmToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2,\"reason\":\"CRUSHED\",\"description\":\"Corner bent\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.reason").value("CRUSHED"));

        mockMvc.perform(get("/api/grn-lines/" + grnLineId + "/damage-reports")
                        .header("Authorization", "Bearer " + wmToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        // Cancel DRAFT GRN (stock untouched)
        mockMvc.perform(post("/api/grns/" + grnId + "/cancel")
                        .header("Authorization", "Bearer " + wmToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        // Double cancel fails (422)
        mockMvc.perform(post("/api/grns/" + grnId + "/cancel")
                        .header("Authorization", "Bearer " + wmToken))
                .andExpect(status().isUnprocessableEntity());

        // List/get endpoints return expected data
        mockMvc.perform(get("/api/purchase-orders?warehouseId=" + wh1)
                        .header("Authorization", "Bearer " + wmToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1));

        mockMvc.perform(get("/api/purchase-orders/" + poId)
                        .header("Authorization", "Bearer " + wmToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.grns.length()").value(1));

        mockMvc.perform(get("/api/grns/" + grnId)
                        .header("Authorization", "Bearer " + wmToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines[0].damageReports.length()").value(1));
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("accessToken").asString();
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

    private long createProduct(String token, String sku, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"" + sku + "\",\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createSupplier(String token, String companyName) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/suppliers")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"" + companyName + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }
}
