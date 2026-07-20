package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.security.SecurityConfig;
import com.caffeine.nabiz.model.OrderStatus;
import com.caffeine.nabiz.model.dto.order.OrderModels.OrderView;
import com.caffeine.nabiz.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import(SecurityConfig.class)
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @Test
    void authenticatedUserReceivesProjectedOrders() throws Exception {
        when(orderService.getCustomerOrders(41L)).thenReturn(java.util.List.of(
                new OrderView(7L, OrderStatus.PAID, java.time.Instant.parse("2026-07-20T00:00:00Z"),
                        new java.math.BigDecimal("125.00"), java.util.List.of())));

        mockMvc.perform(get("/orders")
                        .param("customerId", "41")
                        .with(user("user").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].status").value("PAID"))
                .andExpect(jsonPath("$[0].totalAmount").value(125.00));

        verify(orderService).getCustomerOrders(41L);
    }
}
