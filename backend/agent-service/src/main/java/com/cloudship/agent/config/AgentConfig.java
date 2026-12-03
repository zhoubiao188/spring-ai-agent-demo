package com.cloudship.agent.config;

import com.cloudship.agent.tools.KnowledgeTools;
import com.cloudship.agent.tools.OrderTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentConfig {

    /**
     * 全局唯一的 ChatClient：统一注入系统提示词与工具集合。
     * 业务代码只依赖 ChatClient，不直接依赖具体模型，后续切换 Qwen / GPT / DeepSeek 只需改配置。
     */
    @Bean
    ChatClient chatClient(ChatClient.Builder builder,
                          OrderTools orderTools,
                          KnowledgeTools knowledgeTools) {
        return builder
                .defaultSystem(AgentPrompts.SYSTEM)
                .defaultTools(orderTools, knowledgeTools)
                .build();
    }
}
