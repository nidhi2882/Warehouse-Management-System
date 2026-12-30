package com.storesync;

import com.storesync.common.audit.AuditLogRepository;
import com.storesync.common.exception.BusinessRuleException;
import com.storesync.common.exception.InsufficientStockException;
import com.storesync.inventory.AdjustmentReason;
import com.storesync.inventory.Inventory;
import com.storesync.inventory.InventoryRepository;
import com.storesync.inventory.InventoryService;
import com.storesync.inventory.MovementType;
import com.storesync.inventory.dto.StockAdjustmentRequest;
import com.storesync.support.InventoryInvariantChecker;
import com.storesync.product.Product;
import com.storesync.product.ProductRepository;
import com.storesync.user.Role;
import com.storesync.user.User;
import com.storesync.user.UserRepository;
import com.storesync.warehouse.LocationType;
import com.storesync.warehouse.StorageLocation;
import com.storesync.warehouse.StorageLocationRepository;
import com.storesync.warehouse.Warehouse;
import com.storesync.warehouse.WarehouseRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class Cp3InventoryConcurrencyAndFlowTest {

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private InventoryInvariantChecker invariantChecker;

    @Autowired
    private WarehouseRepository warehouseRepository;

    @Autowired
    private StorageLocationRepository storageLocationRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long warehouseId;
    private Long rcvLocationId;
    private Long bin1Id;
    private Long bin2Id;
    private Long productId;
    private Long ownerId;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        ownerId = userRepository.findWithWarehousesByEmailIgnoreCase("owner@storesync.local")
                .map(User::getId)
                .orElseThrow();

        Warehouse wh = warehouseRepository.save(
                new Warehouse("CP3-" + suffix, "CP3 Warehouse " + suffix, "Addr", "Mumbai", "Maharashtra"));
        warehouseId = wh.getId();

        StorageLocation rcv = storageLocationRepository.save(
                new StorageLocation(warehouseId, "RCV", LocationType.RECEIVING, null, null, null, null));
        StorageLocation trn = storageLocationRepository.save(
                new StorageLocation(warehouseId, "TRN", LocationType.IN_TRANSIT, null, null, null, null));
        StorageLocation bin1 = storageLocationRepository.save(
                new StorageLocation(warehouseId, "BIN-1", LocationType.STORAGE, "A", "1", "1", "1"));
        StorageLocation bin2 = storageLocationRepository.save(
                new StorageLocation(warehouseId, "BIN-2", LocationType.STORAGE, "A", "1", "1", "2"));

        rcvLocationId = rcv.getId();
        bin1Id = bin1.getId();
        bin2Id = bin2.getId();

        Product product = productRepository.save(
                new Product("SKU-CP3-" + suffix, "CP3 Product " + suffix, "Test", "PCS",
                        new BigDecimal("100.00"), new BigDecimal("70.00")));
        productId = product.getId();
    }

    @AfterEach
    void tearDown() {
        if (productId != null) {
            jdbcTemplate.update("DELETE FROM stock_movement WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM inventory WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
        }
        if (warehouseId != null) {
            jdbcTemplate.update("DELETE FROM audit_logs WHERE entity_id = ? OR details LIKE ?",
                    warehouseId, "%warehouseId=" + warehouseId + "%");
            jdbcTemplate.update("DELETE FROM storage_locations WHERE warehouse_id = ?", warehouseId);
            jdbcTemplate.update("DELETE FROM warehouses WHERE id = ?", warehouseId);
        }
    }

    @Test
    void twentyConcurrentReservationsForTenUnitsYieldExactlyTenSuccesses() throws InterruptedException {
        inventoryService.receive(productId, warehouseId, rcvLocationId, 10, "GRN_LINE", 1L, ownerId);
        inventoryService.move(productId, warehouseId, rcvLocationId, bin1Id, 10, MovementType.PUTAWAY, "TASK", 1L, ownerId);

        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);

        AtomicInteger successes = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();
        AtomicInteger unexpected = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            final long orderAllocId = i + 1L;
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    inventoryService.reserve(productId, warehouseId, 1, "ORDER_ALLOCATION", orderAllocId, ownerId);
                    successes.incrementAndGet();
                } catch (InsufficientStockException ex) {
                    insufficient.incrementAndGet();
                } catch (Exception ex) {
                    unexpected.incrementAndGet();
                } finally {
                    done.countDown();
                }
            });
        }

        ready.await();
        start.countDown();
        done.await();
        pool.shutdown();

        assertThat(unexpected.get()).isZero();
        assertThat(successes.get()).isEqualTo(10);
        assertThat(insufficient.get()).isEqualTo(10);

        Inventory binInv = inventoryRepository.findByWarehouseId(warehouseId).stream()
                .filter(i -> i.getLocationId().equals(bin1Id))
                .findFirst()
                .orElseThrow();

        assertThat(binInv.getOnHand()).isEqualTo(10);
        assertThat(binInv.getReserved()).isEqualTo(10);
        assertThat(binInv.getAvailable()).isZero();

        invariantChecker.assertLedgerMatchesInventory(productId);
    }

    @Test
    void multiBinFlowAndLedgerConsistencyAndGuardsWork() {
        // Receive into RCV: sellable available must stay 0
        inventoryService.receive(productId, warehouseId, rcvLocationId, 10, "GRN_LINE", 101L, ownerId);
        assertThat(inventoryService.getAvailableStock(productId, warehouseId)).isZero();

        // Putaway 6 into BIN-1 and 4 into BIN-2
        inventoryService.move(productId, warehouseId, rcvLocationId, bin1Id, 6, MovementType.PUTAWAY, "TASK", 101L, ownerId);
        inventoryService.move(productId, warehouseId, rcvLocationId, bin2Id, 4, MovementType.PUTAWAY, "TASK", 102L, ownerId);
        assertThat(inventoryService.getAvailableStock(productId, warehouseId)).isEqualTo(10);

        // Reserve 8 (spans BIN-1 and BIN-2)
        inventoryService.reserve(productId, warehouseId, 8, "ORDER_ALLOCATION", 201L, ownerId);
        assertThat(inventoryService.getAvailableStock(productId, warehouseId)).isEqualTo(2);

        // Reserve more than available fails cleanly
        assertThatThrownBy(() -> inventoryService.reserve(productId, warehouseId, 3, "ORDER_ALLOCATION", 202L, ownerId))
                .isInstanceOf(InsufficientStockException.class);

        // Release 3 and deduct 5
        inventoryService.release(productId, warehouseId, 3, "ORDER_ALLOCATION", 201L, ownerId);
        inventoryService.deduct(productId, warehouseId, 5, "SHIPMENT", 301L, ownerId);
        assertThat(inventoryService.getAvailableStock(productId, warehouseId)).isEqualTo(5);

        // Adjustment rules
        inventoryService.adjust(warehouseId,
                new StockAdjustmentRequest(productId, bin1Id, 5, AdjustmentReason.FOUND, "Found extra box"),
                ownerId);
        assertThat(inventoryService.getAvailableStock(productId, warehouseId)).isEqualTo(10);

        // Adjustment dropping below 0 or below reserved fails
        assertThatThrownBy(() -> inventoryService.adjust(warehouseId,
                new StockAdjustmentRequest(productId, bin1Id, -99, AdjustmentReason.LOSS, null), ownerId))
                .isInstanceOf(InsufficientStockException.class);

        // Adjustment of 0 fails
        assertThatThrownBy(() -> inventoryService.adjust(warehouseId,
                new StockAdjustmentRequest(productId, bin1Id, 0, AdjustmentReason.COUNT_CORRECTION, null), ownerId))
                .isInstanceOf(BusinessRuleException.class);

        // Adjustment on RECEIVING location fails
        assertThatThrownBy(() -> inventoryService.adjust(warehouseId,
                new StockAdjustmentRequest(productId, rcvLocationId, 1, AdjustmentReason.FOUND, null), ownerId))
                .isInstanceOf(BusinessRuleException.class);

        invariantChecker.assertLedgerMatchesInventory(productId);
    }
}
