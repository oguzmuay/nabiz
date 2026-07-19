package com.caffeine.nabiz.service;

import com.caffeine.nabiz.model.OrderStatus;
import com.caffeine.nabiz.repository.OrderListRow;
import com.caffeine.nabiz.repository.OrderRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OrderServiceTest {

    private final OrderRepository repository = mock(OrderRepository.class);
    private final OrderService service = new OrderService(repository);

    @Test
    void groupsFlatProjectionRowsWithoutLosingItemOrder() {
        List<OrderListRow> rows = List.of(
                row(9L, 91L, "Birinci"), row(9L, 92L, "İkinci"), row(8L, 81L, "Eski"));
        when(repository.findOrderRowsByCustomerId(41L)).thenReturn(rows);

        var orders = service.getCustomerOrders(41L);

        assertThat(orders).extracting(order -> order.id()).containsExactly(9L, 8L);
        assertThat(orders.getFirst().items()).extracting(item -> item.id()).containsExactly(91L, 92L);
        assertThat(orders.getFirst().items().getFirst().campaignName()).isEqualTo("Birinci");
    }

    @Test
    void customerWithoutOrdersGetsAnEmptyList() {
        when(repository.findOrderRowsByCustomerId(404L)).thenReturn(List.of());

        assertThat(service.getCustomerOrders(404L)).isEmpty();
    }

    private OrderListRow row(long orderId, long itemId, String campaignName) {
        OrderListRow row = mock(OrderListRow.class);
        when(row.getOrderId()).thenReturn(orderId);
        when(row.getOrderStatus()).thenReturn(OrderStatus.PAID);
        when(row.getOrderCreatedAt()).thenReturn(Instant.parse("2026-07-20T00:00:00Z"));
        when(row.getOrderTotalAmount()).thenReturn(new BigDecimal("100"));
        when(row.getItemId()).thenReturn(itemId);
        when(row.getProductId()).thenReturn(3L);
        when(row.getProductCode()).thenReturn("P-3");
        when(row.getProductName()).thenReturn("Ürün");
        when(row.getCampaignId()).thenReturn(5L);
        when(row.getCampaignName()).thenReturn(campaignName);
        when(row.getQuantity()).thenReturn(1);
        when(row.getBasePrice()).thenReturn(new BigDecimal("120"));
        when(row.getCampaignPrice()).thenReturn(new BigDecimal("100"));
        when(row.getUnitPrice()).thenReturn(new BigDecimal("100"));
        return row;
    }
}
