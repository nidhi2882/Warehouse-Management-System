package com.storesync;

import com.storesync.common.exception.InvalidStateException;
import com.storesync.order.OrderAllocationStatus;
import com.storesync.order.SalesOrderItemStatus;
import com.storesync.order.SalesOrderStatus;
import com.storesync.order.ShipmentStatus;
import com.storesync.procurement.GrnStatus;
import com.storesync.procurement.PurchaseOrderStatus;
import com.storesync.task.TaskStatus;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StatusTransitionsTest {

    @Test
    void taskStatusMatrix() {
        verifyMatrix(TaskStatus.values(), TaskStatus::allowedNext, TaskStatus::assertCanMoveTo);
    }

    @Test
    void purchaseOrderStatusMatrix() {
        verifyMatrix(PurchaseOrderStatus.values(), PurchaseOrderStatus::allowedNext, PurchaseOrderStatus::assertCanMoveTo);
    }

    @Test
    void grnStatusMatrix() {
        verifyMatrix(GrnStatus.values(), GrnStatus::allowedNext, GrnStatus::assertCanMoveTo);
    }

    @Test
    void salesOrderStatusMatrix() {
        verifyMatrix(SalesOrderStatus.values(), SalesOrderStatus::allowedNext, SalesOrderStatus::assertCanMoveTo);
    }

    @Test
    void salesOrderItemStatusMatrix() {
        verifyMatrix(SalesOrderItemStatus.values(), SalesOrderItemStatus::allowedNext, SalesOrderItemStatus::assertCanMoveTo);
    }

    @Test
    void orderAllocationStatusMatrix() {
        verifyMatrix(OrderAllocationStatus.values(), OrderAllocationStatus::allowedNext, OrderAllocationStatus::assertCanMoveTo);
    }

    @Test
    void shipmentStatusMatrix() {
        verifyMatrix(ShipmentStatus.values(), ShipmentStatus::allowedNext, ShipmentStatus::assertCanMoveTo);
    }

    @Test
    void invalidTransitionReturns422BusinessRuleViolation() {
        assertThatThrownBy(() -> PurchaseOrderStatus.DRAFT.assertCanMoveTo(PurchaseOrderStatus.RECEIVED))
                .isInstanceOf(InvalidStateException.class)
                .satisfies(ex -> {
                    InvalidStateException ise = (InvalidStateException) ex;
                    assertThat(ise.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                    assertThat(ise.getErrorCode()).isEqualTo("BUSINESS_RULE_VIOLATION");
                });
    }

    private <E extends Enum<E>> void verifyMatrix(
            E[] values,
            Function<E, Set<E>> allowedFn,
            BiConsumer<E, E> assertFn
    ) {
        for (E from : values) {
            Set<E> allowed = allowedFn.apply(from);
            for (E to : values) {
                if (from == to || allowed.contains(to)) {
                    assertThatCode(() -> assertFn.accept(from, to)).doesNotThrowAnyException();
                } else {
                    assertThatThrownBy(() -> assertFn.accept(from, to))
                            .isInstanceOf(InvalidStateException.class)
                            .satisfies(ex -> {
                                InvalidStateException ise = (InvalidStateException) ex;
                                assertThat(ise.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
                                assertThat(ise.getErrorCode()).isEqualTo("BUSINESS_RULE_VIOLATION");
                            });
                }
            }
            assertThatThrownBy(() -> assertFn.accept(from, null))
                    .isInstanceOf(InvalidStateException.class);
        }
    }
}
