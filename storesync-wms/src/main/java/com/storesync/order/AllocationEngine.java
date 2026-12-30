package com.storesync.order;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class AllocationEngine {

    private AllocationEngine() {
    }

    public record Slice(Long warehouseId, int qty) {
    }

    public static List<Slice> allocateLine(Long originId, int required, Map<Long, Integer> available) {
        if (required <= 0 || available == null || available.isEmpty()) {
            return List.of();
        }

        // Rule 1: Origin warehouse covers full quantity
        int originQty = Math.max(0, available.getOrDefault(originId, 0));
        if (originQty >= required) {
            return List.of(new Slice(originId, required));
        }

        // Sort other warehouses: highest available first, tie-break by lowest warehouseId
        Comparator<Map.Entry<Long, Integer>> byStockDescThenIdAsc =
                Comparator.<Map.Entry<Long, Integer>>comparingInt(Map.Entry::getValue).reversed()
                        .thenComparingLong(Map.Entry::getKey);

        List<Map.Entry<Long, Integer>> others = available.entrySet().stream()
                .filter(e -> e.getKey() != null && !e.getKey().equals(originId))
                .filter(e -> e.getValue() != null && e.getValue() > 0)
                .sorted(byStockDescThenIdAsc)
                .toList();

        // Rule 2: Another active same-city warehouse covers full quantity
        if (!others.isEmpty() && others.get(0).getValue() >= required) {
            return List.of(new Slice(others.get(0).getKey(), required));
        }

        // Rule 3: Split across origin first, then highest-stock same-city warehouses
        int remaining = required;
        List<Slice> result = new ArrayList<>();

        if (originQty > 0) {
            int take = Math.min(remaining, originQty);
            result.add(new Slice(originId, take));
            remaining -= take;
        }

        for (Map.Entry<Long, Integer> entry : others) {
            if (remaining == 0) {
                break;
            }
            int take = Math.min(remaining, entry.getValue());
            result.add(new Slice(entry.getKey(), take));
            remaining -= take;
        }

        // Rule 4: Still short -> discard partial proposals (NEEDS_MANUAL)
        return (remaining == 0) ? result : List.of();
    }
}