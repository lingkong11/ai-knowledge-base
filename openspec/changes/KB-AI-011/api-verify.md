# KB-AI-011 API 签名核验

## 本 change 新增第三方 API 签名（javap 已核验）

来源：`E:/repo/io/jsonwebtoken/jjwt-api/0.12.3/jjwt-api-0.12.3.jar`，核验命令：
`D:/Install/JDK17/bin/javap.exe -classpath <jar> <class>`

| 签名 | 用途 |
|---|---|
| `Jwts.builder() : JwtBuilder` | 签发 |
| `JwtBuilder.subject(String)` / `.claim(String,Object)` / `.issuedAt(Date)` / `.expiration(Date)` / `.signWith(Key) : JwtBuilder` | 构造 claims |
| `JwtBuilder.compact() : String` | 序列化 |
| `Jwts.parser() : JwtParserBuilder` | 解析 |
| `JwtParserBuilder.verifyWith(SecretKey)` / `.build() : JwtParser` | 验签 |
| `JwtParser.parseSignedClaims(String) : Jws<Claims>` | 解析并验签 |
| `Claims.get(String, Class<T>)` / `.getSubject()` / `.getExpiration()` | 读取 claims |
| `Keys.hmacShaKeyFor(byte[]) : SecretKey` | HS256 密钥 |

## 复用签名（已核验，非本 change 新引入）

| 签名 | 来源 | 核验方式 |
|---|---|---|
| `FilterSpec(String, List<String>, List<String>, int)` | KB-AI-002 | 源码 + 构造器校验 |
| `HybridRetrievalUseCase.search(FilterSpec, String)` | KB-AI-003 | 源码 |
| `BCryptPasswordEncoder.matches(CharSequence,String)` / `.encode(CharSequence)` | spring-security-crypto（starter-security 传递依赖） | 编译期校验 |

## 未覆盖

- 未接真实 PG / 真实登录流量；本机无 PG daemon，H2 + MockMvc 验证。
- 前端未接线；本 change 只交付后端 API。
