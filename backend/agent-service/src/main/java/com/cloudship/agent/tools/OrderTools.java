package com.cloudship.agent.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 订单域工具。真实项目里这里会调用订单服务 / 物流服务，
 * 本文用内存 Mock 数据把注意力集中在 Agent 编排上。
 */
@Component
public class OrderTools {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final Map<String, OrderInfo> ORDERS = Map.of(
            "SO20261203001", new OrderInfo(
                    "SO20261203001", "已签收", "CloudShip 智能降噪耳机 Pro",
                    new BigDecimal("699.00"), "2026-12-01 10:24:00", "浙江省杭州市余杭区"),
            "SO20261202007", new OrderInfo(
                    "SO20261202007", "运输中", "CloudShip 机械键盘 K87",
                    new BigDecimal("459.00"), "2026-12-02 14:08:00", "上海市浦东新区"),
            "SO20261128012", new OrderInfo(
                    "SO20261128012", "已完成", "CloudShip 27 英寸 4K 显示器",
                    new BigDecimal("1899.00"), "2026-11-28 09:15:00", "广东省深圳市南山区")
    );

    private static final Map<String, LogisticsInfo> LOGISTICS = Map.of(
            "SO20261203001", new LogisticsInfo(
                    "SO20261203001", "顺丰速运", "SF1234567890123",
                    List.of(new LogisticsNode("2026-12-02 18:40:00", "杭州转运中心", "快件已到达，准备派送"),
                            new LogisticsNode("2026-12-03 09:12:00", "杭州余杭区仓前营业点", "快递员正在派送"),
                            new LogisticsNode("2026-12-03 11:36:00", "收件人签收", "已签收，感谢使用顺丰"))),
            "SO20261202007", new LogisticsInfo(
                    "SO20261202007", "京东物流", "JD9876543210987",
                    List.of(new LogisticsNode("2026-12-02 20:10:00", "上海分拣中心", "包裹已出库"),
                            new LogisticsNode("2026-12-03 07:45:00", "上海浦东营业部", "正在派送途中"))),
            "SO20261128012", new LogisticsInfo(
                    "SO20261128012", "中通快递", "ZT5566778899001",
                    List.of(new LogisticsNode("2026-11-30 16:20:00", "深圳南山网点", "快件已签收")))
    );

    private final Map<String, RefundTicket> refundTickets = new ConcurrentHashMap<>();
    private final AtomicInteger ticketSequence = new AtomicInteger(1000);

    @Tool(description = "根据订单号查询订单详情，包括订单状态、商品名称、实付金额、下单时间和收货地区。用户询问订单状态、金额、商品信息时调用。")
    public ToolResult<OrderInfo> queryOrder(
            @ToolParam(description = "订单号，格式如 SO20261203001") String orderNo) {
        OrderInfo order = ORDERS.get(normalize(orderNo));
        if (order == null) {
            return ToolResult.fail("未找到订单 " + orderNo + "，请让用户核对订单号是否正确。");
        }
        return ToolResult.ok("查询成功", order);
    }

    @Tool(description = "根据订单号查询物流轨迹，返回承运商、运单号和最新物流节点。用户询问快递到哪了、什么时候送达时调用。")
    public ToolResult<LogisticsInfo> queryLogistics(
            @ToolParam(description = "订单号，格式如 SO20261203001") String orderNo) {
        LogisticsInfo logistics = LOGISTICS.get(normalize(orderNo));
        if (logistics == null) {
            return ToolResult.fail("未找到订单 " + orderNo + " 的物流信息，请让用户核对订单号。");
        }
        return ToolResult.ok("查询成功", logistics);
    }

    @Tool(description = "为已签收或已完成的订单创建退款工单（演示环境为模拟操作）。只有当用户明确同意退款，并提供了订单号和退款原因时才调用。")
    public ToolResult<RefundTicket> createRefundTicket(
            @ToolParam(description = "订单号，格式如 SO20261203001") String orderNo,
            @ToolParam(description = "用户说明的退款原因，例如：耳机降噪效果不符合预期") String reason) {
        String key = normalize(orderNo);
        OrderInfo order = ORDERS.get(key);
        if (order == null) {
            return ToolResult.fail("未找到订单 " + orderNo + "，无法创建退款工单。");
        }
        if ("运输中".equals(order.status())) {
            return ToolResult.fail("订单仍在运输中，建议用户拒收，或签收后再申请退货退款。");
        }
        if (reason == null || reason.isBlank()) {
            return ToolResult.fail("缺少退款原因，请先向用户确认退款原因。");
        }
        RefundTicket existing = refundTickets.get(key);
        if (existing != null) {
            return ToolResult.ok("该订单已存在退款工单，无需重复创建。", existing);
        }
        RefundTicket ticket = new RefundTicket(
                "RF" + ticketSequence.incrementAndGet(),
                key,
                "审核中",
                reason,
                LocalDateTime.now().format(TIME_FORMAT));
        refundTickets.put(key, ticket);
        return ToolResult.ok("退款工单创建成功", ticket);
    }

    private String normalize(String orderNo) {
        return orderNo == null ? "" : orderNo.trim().toUpperCase(Locale.ROOT);
    }

    public record OrderInfo(String orderNo,
                            String status,
                            String productName,
                            BigDecimal amount,
                            String createdAt,
                            String region) {
    }

    public record LogisticsInfo(String orderNo,
                                String carrier,
                                String trackingNo,
                                List<LogisticsNode> nodes) {
    }

    public record LogisticsNode(String time, String location, String description) {
    }

    public record RefundTicket(String ticketNo,
                               String orderNo,
                               String status,
                               String reason,
                               String createdAt) {
    }
}
