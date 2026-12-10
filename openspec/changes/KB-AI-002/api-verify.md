# KB-AI-002 API 签名核验

> 用 javap 直接核验本地仓库 jar，不凭记忆写 builder。JDK 17.0.10 @ D:\Install\JDK17。

## 核验命令

```bash
JAVAP="D:/Install/JDK17/bin/javap.exe"
CP="E:/repo/com/alibaba/cloud/ai/spring-ai-alibaba-dashscope/2.1.0.1/spring-ai-alibaba-dashscope-2.1.0.1.jar"
javap -classpath "$CP" com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingModel
javap -classpath "$CP" 'com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingOptions$Builder'
javap -classpath "$CP" 'com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingOptions$AbstractBuilder'
```

## 核验结论（与实现一致）

| 类/方法 | javap 实测签名 | 实现用法 |
|---|---|---|
| `DashScopeEmbeddingModel.builder()` | `static Builder builder()` | `new DashScopeEmbeddingModel(api, MetadataMode.NONE, options, new RetryTemplate(), ObservationRegistry.NOOP)`（构造器 5 参，实测存在） |
| `DashScopeEmbeddingModel.embed(List<String>)` | `List<float[]> embed(java.util.List<java.lang.String>)` | `DashScopeEmbedAdapter.embed` 直接调用 |
| `DashScopeEmbeddingModel.dimensions()` | `int dimensions()` | 返回向量维度，实现用配置 dim 做运行时校验 |
| `DashScopeEmbeddingOptions.builder()` | `static Builder builder()` | `DashScopeEmbedAdapter.options()` |
| `Options.Builder.model(String)` | 返回 `AbstractBuilder`（泛型自返回 B） | `.model(...).dimensions(1024).build()` 链式可行 |
| `Options.Builder.dimensions(Integer)` | 返回 `AbstractBuilder` | 传 1024，对应 qwen3.7-text-embedding-flash 默认维度 |
| `AbstractBuilder.build()` | `abstract O build()` | 链尾可调用 |

## 模型维度核实

- 阿里云百炼官方文档：`qwen3.7-text-embedding-flash` 支持 256/512/768/1024 维，**默认 1024 维**，与 `vector(1024)` schema 一致。
- 来源：`https://docs.bailian.console.aliyun.com/zh/model-studio/qwen3-7-text-embedding-flash`

## 踩坑记录

- 初次误用包名 `com.alibaba.cloud.ai.dashscope.embedding.DashScopeEmbeddingModel`（缺 `.text`），javap 报"找不到类"；用 `unzip -l` 列出 jar 内 embedding 类后确认正确包名为 `...embedding.text.*`。
- `DashScopeEmbeddingOptions.builder()` 的方法返回父类 `AbstractBuilder` 而非 `Builder`，靠泛型自返回 `B` 保证链式 `.build()` 可用；已通过编译验证。
