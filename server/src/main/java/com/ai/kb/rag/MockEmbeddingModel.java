package com.ai.kb.rag;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.*;

import java.util.ArrayList;
import java.util.List;

/**
 * 确定性 mock Embedding：字符 bigram 哈希到 64 维并 L2 归一化。
 * 仅供本地跑通管道；生产替换成 DashScopeEmbeddingModel（见进阶）。
 */
public class MockEmbeddingModel extends AbstractEmbeddingModel {

    private static final int DIM = 64;

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<Embedding> out = new ArrayList<>();
        List<String> texts = request.getInstructions();
        for (int i = 0; i < texts.size(); i++) {
            out.add(new Embedding(embed(texts.get(i)), i));
        }
        return new EmbeddingResponse(out);
    }

    @Override
    public float[] embed(Document document) {
        return embed(document.getText());
    }

    @Override
    public float[] embed(String text) {
        float[] v = new float[DIM];
        String s = text.replaceAll("\\s+", "");
        for (int i = 0; i < s.length() - 1; i++) {
            v[Math.abs(s.substring(i, i + 2).hashCode()) % DIM] += 1.0f;
        }
        if (s.length() == 1) v[Math.abs(s.hashCode()) % DIM] += 1.0f;
        float norm = 0;
        for (float x : v) norm += x * x;
        norm = (float) Math.sqrt(norm);
        if (norm > 0) for (int i = 0; i < DIM; i++) v[i] /= norm;
        return v;
    }

    @Override
    public int dimensions() {
        return DIM;
    }
}
