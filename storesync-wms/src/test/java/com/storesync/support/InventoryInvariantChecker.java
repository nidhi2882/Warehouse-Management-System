package com.storesync.support;

import com.storesync.inventory.Inventory;
import com.storesync.inventory.InventoryRepository;
import com.storesync.inventory.StockMovement;
import com.storesync.inventory.StockMovementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Component
@RequiredArgsConstructor
public class InventoryInvariantChecker {

    private final InventoryRepository inventoryRepository;
    private final StockMovementRepository stockMovementRepository;

    public void assertLedgerMatchesInventory(Long productId) {
        List<Inventory> inventories = inventoryRepository.findByProductId(productId);
        List<StockMovement> movements = stockMovementRepository.findByProductIdOrderByIdAsc(productId);

        Map<Long, Integer> ledgerOnHand = new HashMap<>();
        Map<Long, Integer> ledgerReserved = new HashMap<>();

        for (StockMovement m : movements) {
            switch (m.getMovementType()) {
                case RECEIVE -> ledgerOnHand.merge(m.getToLocation(), m.getQuantity(), Integer::sum);
                case PUTAWAY, TRANSFER_IN, TRANSFER_OUT -> {
                    ledgerOnHand.merge(m.getFromLocation(), -m.getQuantity(), Integer::sum);
                    ledgerOnHand.merge(m.getToLocation(), m.getQuantity(), Integer::sum);
                }
                case ADJUST -> {
                    if (m.getToLocation() != null) {
                        ledgerOnHand.merge(m.getToLocation(), m.getQuantity(), Integer::sum);
                    }
                    if (m.getFromLocation() != null) {
                        ledgerOnHand.merge(m.getFromLocation(), -m.getQuantity(), Integer::sum);
                    }
                }
                case RESERVE -> ledgerReserved.merge(m.getFromLocation(), m.getQuantity(), Integer::sum);
                case RELEASE -> ledgerReserved.merge(m.getFromLocation(), -m.getQuantity(), Integer::sum);
                case DEDUCT, PICK -> {
                    ledgerOnHand.merge(m.getFromLocation(), -m.getQuantity(), Integer::sum);
                    ledgerReserved.merge(m.getFromLocation(), -m.getQuantity(), Integer::sum);
                }
            }
        }

        for (Inventory inv : inventories) {
            assertThat(inv.getOnHand())
                    .as("on_hand >= 0 for inventory id=%s loc=%s", inv.getId(), inv.getLocationId())
                    .isGreaterThanOrEqualTo(0);
            assertThat(inv.getReserved())
                    .as("0 <= reserved <= on_hand for inventory id=%s loc=%s", inv.getId(), inv.getLocationId())
                    .isBetween(0, inv.getOnHand());
            assertThat(inv.getOnHand())
                    .as("on_hand matches ledger for product=%s loc=%s", productId, inv.getLocationId())
                    .isEqualTo(ledgerOnHand.getOrDefault(inv.getLocationId(), 0));
            assertThat(inv.getReserved())
                    .as("reserved matches ledger for product=%s loc=%s", productId, inv.getLocationId())
                    .isEqualTo(ledgerReserved.getOrDefault(inv.getLocationId(), 0));
        }
    }

    public void assertAllProductsValid() {
        List<Inventory> all = inventoryRepository.findAll();
        all.stream()
                .map(Inventory::getProductId)
                .distinct()
                .forEach(this::assertLedgerMatchesInventory);
    }
}
