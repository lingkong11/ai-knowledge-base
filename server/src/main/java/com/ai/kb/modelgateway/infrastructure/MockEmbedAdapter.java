package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.knowledge.domain.EmbedPort;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 无 key 时的确定性向量适配器：同一文本每次得到同一向量，便于幂等与测试复现。
 */
public class MockEmbedAdapter implements EmbedPort {

    private final int dim;

    public MockEmbedAdapter(int dim) {
        this.dim = dim;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        List<float[]> out = new ArrayList<>();
        for (String text : texts) {
            out.add(vectorFor(text));
        }
        return out;
    }

    @Override
    public int dim() {
        return dim;
    }

    @Override
    public String provider() {
        return com.ai.kb.shared.domain.ProviderKind.MOCK.configValue();
    }

    private float[] vectorFor(String text) {
        float[] vector = new float[dim];
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < dim; i++) {
            int value = bytes[i % bytes.length] & 0xff;
            vector[i] = value / 255.0f;
        }
        return vector;
    }
}
