package com.cloudship.agent.tools;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OrderToolsTest {

    private final OrderTools tools = new OrderTools();

    @Test
    void shouldQueryExistingOrder() {
        ToolResult<OrderTools.OrderInfo> result = tools.queryOrder("so20261203001");

        assertThat(result.success()).isTrue();
        assertThat(result.data().status()).isEqualTo("已签收");
    }

    @Test
    void shouldReturnFailureForUnknownOrder() {
        ToolResult<OrderTools.OrderInfo> result = tools.queryOrder("SO00000000000");

        assertThat(result.success()).isFalse();
        assertThat(result.message()).contains("未找到订单");
    }

    @Test
    void shouldRejectRefundForInTransitOrder() {
        ToolResult<OrderTools.RefundTicket> result =
                tools.createRefundTicket("SO20261202007", "不想要了");

        assertThat(result.success()).isFalse();
        assertThat(result.message()).contains("运输中");
    }

    @Test
    void shouldCreateRefundTicketIdempotently() {
        ToolResult<OrderTools.RefundTicket> first =
                tools.createRefundTicket("SO20261203001", "降噪效果不符合预期");
        ToolResult<OrderTools.RefundTicket> second =
                tools.createRefundTicket("SO20261203001", "降噪效果不符合预期");

        assertThat(first.success()).isTrue();
        assertThat(first.data().ticketNo()).startsWith("RF");
        assertThat(second.success()).isTrue();
        assertThat(second.data().ticketNo()).isEqualTo(first.data().ticketNo());
    }
}
