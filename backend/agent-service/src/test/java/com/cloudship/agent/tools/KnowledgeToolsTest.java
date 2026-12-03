package com.cloudship.agent.tools;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeToolsTest {

    private final KnowledgeTools tools = new KnowledgeTools(new ClassPathResource("knowledge/faq.md"));

    @Test
    void shouldRetrieveReturnPolicy() {
        String result = tools.searchPolicy("七天无理由退货规则是什么？");

        assertThat(result).contains("七天无理由退货");
    }

    @Test
    void shouldRetrieveInvoicePolicy() {
        String result = tools.searchPolicy("怎么开发票？");

        assertThat(result).contains("发票");
    }

    @Test
    void shouldReturnFallbackWhenNothingMatched() {
        String result = tools.searchPolicy("今天天气怎么样");

        assertThat(result).contains("未找到");
    }
}
