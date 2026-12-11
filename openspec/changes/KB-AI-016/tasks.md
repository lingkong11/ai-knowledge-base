# KB-AI-016 — 卡表

## T1 — 红灯：AOP 接口日志测试

- [ ] 新增 `server/src/test/java/com/ai/kb/shared/infrastructure/ApiLogAspectTest.java`
- [ ] Mockito 驱动 ProceedingJoinPoint：成功/异常/MDC 写入清理/无上下文回退/敏感信息不记录。
- [ ] 捕获红灯 EXIT=1（ApiLogAspect 类不存在）。

## T2 — 实现切面与装配

- [ ] 新增 `shared/infrastructure/ApiLogAspect.java`：`@Around("@within(...RestController)")`。
- [ ] `ObservabilityConfig` 装配切面 Bean。
- [ ] 新增 `logback-spring.xml`，pattern 追加 MDC 三字段。
- [ ] 定向测试转绿，lint staged 零 block，commit。

## T3 — G4 收口

- [ ] 后端全量测试 + JaCoCo ≥90.1%；前端门禁；lint dupes。
- [ ] 真实 HTTP 冒烟：控制台日志行 + api_call_log HTTP 记录。
- [ ] evidence.md 汇总；合并需用户确认。
