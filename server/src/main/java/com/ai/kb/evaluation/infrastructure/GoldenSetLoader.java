package com.ai.kb.evaluation.infrastructure;

import com.ai.kb.evaluation.domain.GoldenCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * 从 classpath 读取 Golden Set；缺文件时失败而非静默返回空集。
 */
public class GoldenSetLoader {

    private final ObjectMapper mapper = new ObjectMapper();

    public Loaded load(String resource) {
        try (InputStream input = new ClassPathResource(resource).getInputStream()) {
            Dataset dataset = mapper.readValue(input, Dataset.class);
            List<GoldenCase> cases = dataset.cases().stream()
                    .map(item -> new GoldenCase(item.question(), item.relevantDocIds()))
                    .toList();
            return new Loaded(dataset.version(), cases, dataset.cases());
        } catch (IOException e) {
            throw new IllegalStateException("读取 Golden Set 失败: " + resource, e);
        }
    }

    public record Loaded(String version, List<GoldenCase> cases, List<CaseItem> items) {
    }

    public record Dataset(String version, List<CaseItem> cases) {
    }

    public record CaseItem(String question, List<String> relevantDocIds, List<String> candidates) {
    }
}
