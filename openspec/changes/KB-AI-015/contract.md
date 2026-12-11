# KB-AI-015 契约

## 1. HTTP

所有端点基路径 `/api`。除注册/登录/健康外，均要求 `Authorization: Bearer <jwt>`。

| 端点 | 请求 | 成功 | 失败 |
|---|---|---|---|
| `POST /auth/register` | `{"username":"string(3-32)","password":"string(>=8)"}` | 200 `{"token","tokenType":"Bearer","expiresIn":7200000,"userId","tenantId","role":"ADMIN"}` | 400 `{"error":"..."}`；409 `{"error":"用户名已存在"}` |
| `POST /auth/login` | 原样保留 | 200 原样 | 401 原样 |
| `POST /knowledge-bases` | `{"name":"string(1-100)","description":"string(<=500)","chunkSize":800,"chunkOverlap":80}` | 201 `{"id","name","description","chunkSize","chunkOverlap","status":"ACTIVE","createdAt","tenantId"}` | 400 参数非法；401 未认证 |
| `GET /knowledge-bases` | 无 | 200 `{"items":[<KB>...]}`（仅本租户） | 401 |
| `GET /knowledge-bases/{id}` | 无 | 200 `<KB>` | 404 `{"error":"知识库不存在"}`（含跨租户） |
| `POST /knowledge-bases/{kbId}/documents` | `multipart/form-data`，字段名 `file`，≤100MB，类型 pdf/doc/docx/xls/xlsx/md/txt/html | 201 `{"documentId","kbId","fileName","status":"COMPLETED\|FAILED","chunkCount":N,"error":""}` | 400 文件非法/超大；404 kb 不存在或跨租户；502 基础设施不可用 |
| `GET /knowledge-bases/{kbId}/documents` | 无 | 200 `{"items":[{"id","fileName","status","chunkCount","error","createdAt"}]}` | 404 跨租户；401 |

## 2. 租户来源规则

- `tenantId` 唯一来源：`TenantResolver.requirePrincipal().tenantId()`。
- 请求体/查询参数中的 `tenantId` 一律忽略；跨租户 `kbId` / `docId` 返回 404，不区分“不存在”与“无权限”。
- `document.tenant_id` 从 principal 写入；`PgVectorChunkStore.save` 继续从 `document` 行复制 tenant_id / kb_id / doc_type 到切片。
- 检索链路 `FilterSpec.tenantId()` 保持 principal 来源，不放宽既有 KB-AI-011 契约。

## 3. 领域类型（JDK-only，domain 层）

```java
record RegisterCommand(String username, String password) {}
record KnowledgeBase(String id, String tenantId, String name, String description,
                     int chunkSize, int chunkOverlap, String status, Instant createdAt) {}
interface KnowledgeBaseStore {
    void save(KnowledgeBase kb);
    Optional<KnowledgeBase> findById(String id, String tenantId);
    List<KnowledgeBase> listByTenant(String tenantId);
}
record DocumentRecord(String id, String tenantId, String kbId, String fileName,
                      String objectKey, String status, String error,
                      int chunkCount, Instant createdAt) {}
interface DocumentStore {
    void save(DocumentRecord doc);
    void updateStatus(String id, String tenantId, String status, String error, int chunkCount);
    Optional<DocumentRecord> findById(String id, String tenantId);
    List<DocumentRecord> listByKb(String kbId, String tenantId);
}
interface PasswordVerifier {
    boolean matches(String raw, String hash);
    String encode(String raw);          // 本 change 新增
}
interface TenantStore { void save(String tenantId); }
```

## 4. 入库时序

1. 校验 kbId 属于当前租户，否则 404。
2. 生成 `docId = UUID`；计算 `objectKey = <tenantId>/<kbId>/<docId>/<fileName>`，写入 `KNOWLEDGE_UPLOAD_DIR`。
3. `INSERT document`，状态 `PENDING`。
4. `TikaTextParser.parse(byte[])` 取纯文本（不走旧 `ParsedDocument.rawText` 路径）。
5. `ChunkingPolicy.chunk(text, fileName, kb.chunkSize, kb.chunkOverlap)`。
6. `EmbedPort.embed(contents)`，逐条校验维度，复用 `IngestUseCase` 的语义。
7. `PgVectorChunkStore.save(docId, drafts)`（幂等键 `(doc_id, chunk_index)`）。
8. `UPDATE document SET status='COMPLETED', chunk_count=?`；任一步失败则 `status='FAILED', error=<message>`，响应仍为 201 并带失败状态。

## 5. 数据变更

- `kb_tenant`：注册时插入新租户行（`prompt_spec_code` 默认 `KB_ASSISTANT`）。
- `kb_user`：注册时插入，role=`ADMIN`，status=`ACTIVE`，password_hash 由 BCrypt 生成。
- `knowledge_base` / `document` / `document_chunk`：沿用 `docs/docker/init.sql:14-49` 现有表；T3 给 `document` 增 `chunk_count INT NOT NULL DEFAULT 0`，供列表直接展示切片数，避免计数时扫描 `document_chunk`。
- `document.object_key` 存本地相对路径；上传根目录由 `KNOWLEDGE_UPLOAD_DIR` 配置，默认 `./uploads`，加入 `.gitignore`。

## 6. 前端契约

- token key：`kb.token`；请求头：`Authorization: Bearer <token>`。
- 新增路由 `/login`、`/register`；未登录访问受保护路由重定向 `/login`。
- `KnowledgeView`：GET/POST `/api/knowledge-bases`，新建表单字段与 §1 一致。
- `DocumentsView`：从路由 query 取 `kbId`；POST multipart 上传；GET 文档列表并展示 status/chunkCount/error。
- 登出：清除 `kb.token` 并跳转 `/login`。

## 7. 错误约定

| 状态 | 场景 |
|---|---|
| 400 | 用户名/口令/KB 参数/文件类型或大小非法 |
| 401 | 无 token / token 失效 |
| 404 | KB/文档不存在或跨租户 |
| 409 | 注册用户名重复 |
| 201 + status=FAILED | 单文档解析/切片/向量化/入库失败，error 非空 |
| 502 | 基础设施不可用（如文件存储写失败） |
