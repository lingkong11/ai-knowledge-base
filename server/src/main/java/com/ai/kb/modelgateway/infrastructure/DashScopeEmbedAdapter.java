package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.knowledge.domain.EmbedPort;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingModel;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingOptions;

import java.util.List;

/**
 * DashScope 文本向量适配器，只走 SAA 标准 EmbeddingModel，不手写 HTTP。
 */
public class DashScopeEmbedAdapter implements EmbedPort {

    private final DashScopeEmbeddingModel model;
    private final int dim;

    public DashScopeEmbedAdapter(DashScopeEmbeddingModel model, int dim) {
        this.model = model;
        this.dim = dim;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        List<float[]> vectors = model.embed(texts);
        for (float[] vector : vectors) {
            if (vector.length != dim) {
                throw new IllegalStateException("DashScope 返回维度 " + vector.length + " 与配置 " + dim + " 不一致");
            }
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
