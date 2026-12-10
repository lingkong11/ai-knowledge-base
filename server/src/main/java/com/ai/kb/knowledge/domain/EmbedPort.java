package com.ai.kb.knowledge.domain;

import java.util.List;

/**
 * Embedding 端口。application 只依赖此接口，provider 切换不写入库逻辑。
 */
public interface EmbedPort {

    List<float[]> embed(List<String> texts);

    int dim();

    String provider();
}
