package com.cloudship.agent.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 轻量知识库检索工具。
 *
 * 这里故意不依赖向量数据库：用中文 bigram 重合度做召回，先把
 * "Agent 调用知识库" 这条链路跑通。后续替换为 VectorStore + Embedding
 * 时，只需要改这个类的实现，Agent 层完全不用动。
 */
@Component
public class KnowledgeTools {

    private final List<Section> sections;

    public KnowledgeTools(@Value("classpath:knowledge/faq.md") Resource resource) {
        this.sections = load(resource);
    }

    @Tool(description = "检索云舟商城售后政策知识库。用户询问退款、退货、换货、运费、发票、保修等规则时调用，返回最相关的政策片段。")
    public String searchPolicy(
            @ToolParam(description = "用户的问题，尽量保留用户的原始表述") String question) {
        if (question == null || question.isBlank()) {
            return "知识库检索失败：问题为空。";
        }
        List<Map.Entry<Section, Integer>> ranked = sections.stream()
                .map(section -> Map.entry(section, score(question, section)))
                .filter(entry -> entry.getValue() > 0)
                .sorted(Comparator.comparingInt(Map.Entry<Section, Integer>::getValue).reversed())
                .limit(3)
                .toList();

        if (ranked.isEmpty()) {
            return "知识库中未找到与该问题直接相关的政策，请如实告知用户，并建议转人工客服。";
        }

        StringBuilder result = new StringBuilder("知识库检索结果：\n\n");
        for (Map.Entry<Section, Integer> entry : ranked) {
            result.append("### ").append(entry.getKey().title()).append('\n')
                    .append(entry.getKey().content()).append("\n\n");
        }
        return result.toString().trim();
    }

    private int score(String question, Section section) {
        String q = question.replaceAll("\\s+", "");
        String text = section.title() + section.content();
        int score = text.contains(q) ? 10 : 0;
        for (int i = 0; i + 2 <= q.length(); i++) {
            if (text.contains(q.substring(i, i + 2))) {
                score++;
            }
        }
        return score;
    }

    private List<Section> load(Resource resource) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            List<Section> result = new ArrayList<>();
            String title = null;
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("## ")) {
                    if (title != null) {
                        result.add(new Section(title, body.toString().trim()));
                    }
                    title = line.substring(3).trim();
                    body.setLength(0);
                } else if (title != null) {
                    body.append(line).append('\n');
                }
            }
            if (title != null) {
                result.add(new Section(title, body.toString().trim()));
            }
            if (result.isEmpty()) {
                throw new IllegalStateException("知识库文件为空或格式不正确：" + resource);
            }
            return List.copyOf(result);
        } catch (IOException e) {
            throw new IllegalStateException("加载知识库失败：" + resource, e);
        }
    }

    private record Section(String title, String content) {
    }
}
