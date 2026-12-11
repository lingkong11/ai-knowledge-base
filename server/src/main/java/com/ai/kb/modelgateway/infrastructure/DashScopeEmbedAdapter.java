package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.knowledge.domain.EmbedPort;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingModel;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * DashScope 文本向量适配器，只走 SAA 标准 EmbeddingModel，不手写 HTTP。
 * KB-FIX-003：DashScope 单次 input 上限 25 条，按 batchSize 分批调用后合并结果。
 */
public class DashScopeEmbedAdapter implements EmbedPort {

    /** 底层批量向量函数，便于注入测试替身。 */
    interface EmbedFunction {
        List<float[]> apply(List<String> texts);
    }

    private final EmbedFunction embedFunction;
    private final int dim;
    private final int batchSize;

    public DashScopeEmbedAdapter(DashScopeEmbeddingModel model, int dim, int batchSize) {
        this(model::embed, dim, batchSize);
    }

    /** 包内可见：供测试注入模拟底层函数。 */
    DashScopeEmbedAdapter(EmbedFunction embedFunction, int dim, int batchSize) {
        if (dim <= 0) {
            throw new IllegalArgumentException("dim 必须为正整数");
        }
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize 必须为正整数");
        }
        this.embedFunction = embedFunction;
        this.dim = dim;
        this.batchSize = batchSize;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        if (texts.isEmpty()) {
            return List.of();
        }
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += batchSize) {
            int to = Math.min(from + batchSize, texts.size());
            List<float[]> part = embedFunction.apply(texts.subList(from, to));
            for (float[] vector : part) {
                if (vector.length != dim) {
                    throw new IllegalStateException("DashScope 返回维度 " + vector.length + " 与配置 " + dim + " 不一致");
                }
            }
            vectors.addAll(part);
        }
        return vectors;
    }

    @Override
    public int dim() {
        return dim;
    }

    @Override
    public String provider() {
        return com.ai.kb.shared.domain.ProviderKind.DASHSCOPE.configValue();
    }

    public static DashScopeEmbeddingOptions options(String modelName, int dim) {
        return DashScopeEmbeddingOptions.builder()
                .model(modelName)
                .dimensions(dim)
                .build();
    }
}
