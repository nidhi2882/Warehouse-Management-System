package com.storesync;

import com.storesync.common.exception.BusinessRuleException;
import com.storesync.inventory.InventoryService;
import com.storesync.notification.NotificationService;
import com.storesync.support.InventoryInvariantChecker;
import com.storesync.task.TaskService;
import com.storesync.task.TaskType;
import com.storesync.task.dto.CreateTaskCommand;
import com.storesync.task.dto.TaskResponse;
import com.storesync.user.Role;
import com.storesync.warehouse.LocationType;
import com.storesync.warehouse.StorageLocationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class Cp4TaskAndNotificationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TaskService taskService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private StorageLocationService storageLocationService;

    @Autowired
    private InventoryInvariantChecker invariantChecker;

    @Test
    void notificationsTasksTransitionsAndDay1FixesWorkEndToEnd() throws Exception {
        String ownerToken = login("owner@storesync.local", "Owner@12345");

        long wh1 = createWarehouse(ownerToken, "WH-CP4-1", "Mumbai CP4", "Mumbai", "Maharashtra");
        long wh2 = createWarehouse(ownerToken, "WH-CP4-2", "Pune CP4", "Pune", "Maharashtra");

        long mgr1Id = createUser(ownerToken, "Mgr One", "mgr.cp4.1@test.local", "Pass@12345", "WAREHOUSE_MANAGER", "[" + wh1 + "]");
        long worker1Id = createUser(ownerToken, "Worker One", "wrk.cp4.1@test.local", "Pass@12345", "WORKER", "[" + wh1 + "]");
        long worker1bId = createUser(ownerToken, "Worker One B", "wrk.cp4.1b@test.local", "Pass@12345", "WORKER", "[" + wh1 + "]");
        long worker2Id = createUser(ownerToken, "Worker Two", "wrk.cp4.2@test.local", "Pass@12345", "WORKER", "[" + wh2 + "]");

        String mgr1Token = login("mgr.cp4.1@test.local", "Pass@12345");
        String worker1Token = login("wrk.cp4.1@test.local", "Pass@12345");
        String worker1bToken = login("wrk.cp4.1b@test.local", "Pass@12345");

        long rcv1 = storageLocationService.getSystemLocationId(wh1, LocationType.RECEIVING);
        long bin1 = createLocation(mgr1Token, wh1, "BIN-CP4");
        long prod1 = createProduct(mgr1Token, "SKU-CP4-01", "CP4 Widget");

        // Day 1 fix: Worker blocked from reorder levels (403)
        mockMvc.perform(get("/api/warehouses/" + wh1 + "/reorder-levels")
                        .header("Authorization", "Bearer " + worker1Token))
                .andExpect(status().isForbidden());

        // Day 1 fix: Empty body on product/supplier status returns 400 VALIDATION_ERROR
        mockMvc.perform(patch("/api/products/" + prod1 + "/status")
                        .header("Authorization", "Bearer " + mgr1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        // Creating task with worker from another warehouse fails (422)
        assertThatThrownBy(() -> taskService.createTask(new CreateTaskCommand(
                TaskType.PUTAWAY, wh1, prod1, 5, rcv1, bin1, worker2Id, mgr1Id, "GRN_LINE", 1L, "Wrong WH")))
                .isInstanceOf(BusinessRuleException.class);

        // Receive 10 into RCV (not sellable yet)
        inventoryService.receive(prod1, wh1, rcv1, 10, "GRN_LINE", 10L, mgr1Id);
        assertThat(inventoryService.getAvailableStock(prod1, wh1)).isZero();

        // Create PUTAWAY task for worker1 -> sends TASK_ASSIGNED notification
        TaskResponse putaway = taskService.createTask(new CreateTaskCommand(
                TaskType.PUTAWAY, wh1, prod1, 10, rcv1, bin1, worker1Id, mgr1Id, "GRN_LINE", 10L, "Put away box"));

        // Notifications check
        notificationService.notifyRoleInWarehouse(
                Role.WAREHOUSE_MANAGER, wh1, "LOW_STOCK", "Test alert", "PRODUCT", prod1);

        MvcResult notifRes = mockMvc.perform(get("/api/notifications?unreadOnly=true")
                        .header("Authorization", "Bearer " + worker1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andReturn();
        long notifId = objectMapper.readTree(notifRes.getResponse().getContentAsString())
                .path("data").path("content").get(0).path("id").asLong();

        mockMvc.perform(patch("/api/notifications/" + notifId + "/read")
                        .header("Authorization", "Bearer " + worker1bToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/notifications/" + notifId + "/read")
                        .header("Authorization", "Bearer " + worker1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true));
        mockMvc.perform(patch("/api/notifications/read-all")
                        .header("Authorization", "Bearer " + mgr1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updated").value(1));

        // Task scoping checks
        mockMvc.perform(get("/api/tasks/" + putaway.id())
                        .header("Authorization", "Bearer " + worker1bToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/tasks/" + putaway.id() + "/start")
                        .header("Authorization", "Bearer " + worker1bToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/tasks/" + putaway.id() + "/cancel")
                        .header("Authorization", "Bearer " + worker1Token))
                .andExpect(status().isForbidden());

        // ASSIGNED -> COMPLETED rejected (422)
        mockMvc.perform(post("/api/tasks/" + putaway.id() + "/complete")
                        .header("Authorization", "Bearer " + worker1Token))
                .andExpect(status().isUnprocessableEntity());

        // Start PUTAWAY -> IN_PROGRESS, double start rejected (422)
        mockMvc.perform(post("/api/tasks/" + putaway.id() + "/start")
                        .header("Authorization", "Bearer " + worker1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));
        mockMvc.perform(post("/api/tasks/" + putaway.id() + "/start")
                        .header("Authorization", "Bearer " + worker1Token))
                .andExpect(status().isUnprocessableEntity());

        // Short complete on PUTAWAY rejected (422)
        mockMvc.perform(post("/api/tasks/" + putaway.id() + "/short")
                        .header("Authorization", "Bearer " + worker1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completedQty\":6,\"notes\":\"Missing\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Complete PUTAWAY -> stock moves RCV -> BIN, now available == 10
        mockMvc.perform(post("/api/tasks/" + putaway.id() + "/complete")
                        .header("Authorization", "Bearer " + worker1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.completedQty").value(10));
        assertThat(inventoryService.getAvailableStock(prod1, wh1)).isEqualTo(10);

        // Double complete rejected (422)
        mockMvc.perform(post("/api/tasks/" + putaway.id() + "/complete")
                        .header("Authorization", "Bearer " + worker1Token))
                .andExpect(status().isUnprocessableEntity());

        // Reserve 10, create PICK task, reassign, start, short-complete(6) -> releases 4 back to available
        inventoryService.reserve(prod1, wh1, 10, "ORDER_ALLOCATION", 99L, mgr1Id);
        assertThat(inventoryService.getAvailableStock(prod1, wh1)).isZero();

        TaskResponse pick = taskService.createTask(new CreateTaskCommand(
                TaskType.PICK, wh1, prod1, 10, null, null, worker1Id, mgr1Id, "ORDER_ALLOCATION", 99L, "Pick order"));

        mockMvc.perform(patch("/api/tasks/" + pick.id() + "/assign")
                        .header("Authorization", "Bearer " + mgr1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workerId\":" + worker1bId + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedWorkerId").value(worker1bId));

        mockMvc.perform(post("/api/tasks/" + pick.id() + "/start")
                        .header("Authorization", "Bearer " + worker1bToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/tasks/" + pick.id() + "/short")
                        .header("Authorization", "Bearer " + worker1bToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completedQty\":6,\"notes\":\"4 damaged on shelf\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SHORT"))
                .andExpect(jsonPath("$.data.completedQty").value(6));

        assertThat(inventoryService.getAvailableStock(prod1, wh1)).isEqualTo(4);
        invariantChecker.assertLedgerMatchesInventory(prod1);

        // Cancel flow on fresh task
        TaskResponse extra = taskService.createTask(new CreateTaskCommand(
                TaskType.PUTAWAY, wh1, prod1, 2, rcv1, bin1, worker1Id, mgr1Id, "GRN_LINE", 11L, "Extra"));
        mockMvc.perform(post("/api/tasks/" + extra.id() + "/cancel")
                        .header("Authorization", "Bearer " + mgr1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Duplicate\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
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

    private long createUser(String token, String name, String email, String password, String role, String warehousesJson) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"name\":\"%s\",\"email\":\"%s\",\"password\":\"%s\",\"role\":\"%s\",\"warehouseIds\":%s}",
                                name, email, password, role, warehousesJson)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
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
