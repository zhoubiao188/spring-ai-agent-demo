package com.cloudship.agent.service;

import com.cloudship.agent.dto.ChatEvent;
import com.cloudship.agent.dto.ChatResult;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 演示模式：不调用大模型，用固定脚本模拟流式输出。
 * 作用是在没有 API Key 的情况下也能完整体验 SSE、网关透传和前端渲染链路。
 */
@Service
public class DemoChatService {

    private final ConversationStore conversationStore;

    public DemoChatService(ConversationStore conversationStore) {
        this.conversationStore = conversationStore;
    }

    public Flux<ChatEvent> stream(String conversationId, String message) {
        String cid = AgentChatService.normalize(conversationId);
        String reply = replyFor(message);
        List<String> chunks = chunk(reply, 3);

        return Flux.concat(
                        Flux.just(ChatEvent.meta(cid)),
                        Flux.fromIterable(chunks)
                                .delayElements(Duration.ofMillis(18))
                                .map(ChatEvent::delta),
                        Flux.just(ChatEvent.done()))
                .doOnComplete(() -> conversationStore.append(cid, message, reply));
    }

    public Mono<ChatResult> complete(String conversationId, String message) {
        String cid = AgentChatService.normalize(conversationId);
        String reply = replyFor(message);
        conversationStore.append(cid, message, reply);
        return Mono.just(ChatResult.ok(cid, reply));
    }

    private String replyFor(String message) {
        String text = message == null ? "" : message;

        if (text.contains("SO20261203001") && (text.contains("退款") || text.contains("退货"))) {
            return """
                    好的，我先帮你核对订单 **SO20261203001**：

                    - 商品：CloudShip 智能降噪耳机 Pro
                    - 状态：已签收（2026-12-03 11:36）
                    - 实付：¥699.00

                    该订单在签收后 7 天内，符合七天无理由退货的申请条件。需要提醒你两点：

                    1. 耳机属于已拆封的贴身使用商品，如果影响二次销售，可能无法全额退款；
                    2. 无理由退货的寄回运费需要你承担，若购买了运费险可按保险规则理赔。

                    如果你确认要退款，请回复「确认退款」并补充退款原因，我再为你创建退款工单。当前是演示模式，工单不会真实提交。
                    """;
        }

        if (text.contains("SO20261203001")) {
            return """
                    已为你查到订单 **SO20261203001**：

                    | 字段 | 内容 |
                    | --- | --- |
                    | 商品 | CloudShip 智能降噪耳机 Pro |
                    | 状态 | 已签收 |
                    | 实付金额 | ¥699.00 |
                    | 下单时间 | 2026-12-01 10:24 |
                    | 收货地区 | 浙江省杭州市余杭区 |

                    物流显示包裹已于 **2026-12-03 11:36** 签收。如果你对降噪效果不满意，可以告诉我，我帮你确认是否支持退货。
                    """;
        }

        if (text.contains("SO20261202007")) {
            return """
                    订单 **SO20261202007** 当前状态为「运输中」：

                    - 承运商：京东物流
                    - 运单号：JD9876543210987
                    - 最新轨迹：2026-12-03 07:45 上海浦东营业部，正在派送途中

                    预计今天可以送达。如果临时不需要了，建议在派送时直接拒收，包裹会原路退回。
                    """;
        }

        if (text.contains("退款") || text.contains("退货")) {
            return """
                    云舟商城的退款/退货规则如下：

                    1. **七天无理由退货**：自签收之日起 7 个自然日内，商品完好且不影响二次销售可申请；定制商品、生鲜、已拆封耳机等除外。
                    2. **退款时效**：商品验收通过后 1-3 个工作日原路退回；银行卡可能需要 3-7 个工作日。
                    3. **运费承担**：质量问题由商家承担往返运费；无理由退货运费由消费者承担。

                    你可以把订单号发给我，我先帮你核对订单状态和可退金额。
                    """;
        }

        if (text.contains("物流") || text.contains("快递") || text.contains("到哪")) {
            return """
                    可以的，请把订单号发给我（例如 `SO20261203001`），我帮你查询实时物流轨迹。

                    如果不知道订单号，可以在「我的订单」列表里复制，或者提供收件人手机号后四位，我引导你进一步核对。
                    """;
        }

        return """
                你好，我是「云舟商城」售后智能客服 Agent 👋

                我可以帮你处理这些事：

                - **查订单**：状态、商品、金额、下单时间
                - **查物流**：承运商、运单号、最新轨迹
                - **查规则**：退货、退款、换货、运费、发票、保修
                - **建工单**：确认退款意向后创建售后工单（演示环境为模拟操作）

                你可以试试：
                > 帮我查一下订单 SO20261203001 的状态
                > 订单 SO20261202007 的物流到哪了？
                > 七天无理由退货的规则是什么？

                *当前为 DEMO 模式，回复由本地脚本生成，不会调用大模型。*
                """;
    }

    private List<String> chunk(String text, int size) {
        List<String> chunks = new ArrayList<>();
        for (int i = 0; i < text.length(); i += size) {
            chunks.add(text.substring(i, Math.min(text.length(), i + size)));
        }
        return chunks;
    }
}
