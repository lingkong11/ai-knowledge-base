#!/usr/bin/env python3
"""KB-AI-014 防回归：检测业务语义字符串裸字面量。

规则：
- 扫描 server/src/main/java/**/*.java 中的字符串字面量。
- 词表命中（provider / 工具名 / 审批动作 / MDC key / prompt 标签）即视为违规，
  除非该字面量位于"允许定义处"（常量类、枚举定义、注解参数、配置默认值构造器）。
- 日志模板（含 {}）、SQL 片段、纯 JSON key、测试目录不在扫描范围。
- 退出码：0 无违规；1 发现违规。
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "server" / "src" / "main" / "java"

# 业务语义字面量 -> 允许的归属常量/枚举（仅用于报错提示）
FORBIDDEN = {
    "mock": "ProviderKind.MOCK",
    "dashscope": "ProviderKind.DASHSCOPE",
    "openai": "ProviderKind.OPENAI",
    "deepseek": "ProviderKind.DEEPSEEK",
    "postgres": "CheckpointProviderKind.POSTGRES",
    "memory": "CheckpointProviderKind.MEMORY",
    "approve": "ApprovalAction.APPROVE",
    "reject": "ApprovalAction.REJECT",
    "kb_search": "BusinessConstants.TOOL_KB_SEARCH",
    "leave_apply": "BusinessConstants.TOOL_LEAVE_APPLY",
    "traceId": "BusinessConstants.MDC_TRACE_ID",
    "tenantId": "BusinessConstants.MDC_TENANT_ID",
    "userId": "BusinessConstants.MDC_USER_ID",
    "X-Trace-Id": "BusinessConstants.HEADER_TRACE_ID",
    "角色": "BusinessConstants.PROMPT_LABEL_ROLE",
    "任务": "BusinessConstants.PROMPT_LABEL_TASK",
    "格式": "BusinessConstants.PROMPT_LABEL_FORMAT",
    "用户问题": "BusinessConstants.PROMPT_LABEL_QUESTION",
}

# 允许裸写字面量的文件（常量/枚举定义处、配置绑定默认值）
ALLOWED_FILES = {
    "BusinessConstants.java",
    "ProviderKind.java",
    "CheckpointProviderKind.java",
    "ApprovalAction.java",
    "LlmProperties.java",
    "EmbeddingProperties.java",
    "JwtTokenIssuer.java",  # JWT claim key 常量定义处
}

# 允许裸写的行内上下文（注解、日志模板、SQL、配置 key 读取）
ALLOWED_LINE_PATTERNS = [
    re.compile(r"@[A-Za-z]"),                 # 注解参数
    re.compile(r"\b(log|logger)\."),          # 日志调用
    re.compile(r'"[^"]*\{\}'),                # 含 {} 的模板
    re.compile(r"\b(SELECT|INSERT|UPDATE|DELETE|CREATE|ALTER)\b", re.I),  # SQL
    re.compile(r"getenv\(|env\(|@Value\(|@ConditionalOnProperty"),         # 配置读取
    re.compile(r'"error"'),                   # JSON key
]

STRING_RE = re.compile(r'"((?:[^"\\]|\\.)*)"')


def is_allowed_line(line: str) -> bool:
    return any(p.search(line) for p in ALLOWED_LINE_PATTERNS)


def scan() -> list[str]:
    violations: list[str] = []
    if not SRC.exists():
        return violations
    for path in sorted(SRC.rglob("*.java")):
        if path.name in ALLOWED_FILES:
            continue
        for lineno, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
            line = raw.strip()
            if not line or line.startswith("//") or line.startswith("*") or is_allowed_line(line):
                continue
            for value in STRING_RE.findall(raw):
                if value in FORBIDDEN:
                    rel = path.relative_to(ROOT).as_posix()
                    violations.append(
                        f"{rel}:{lineno}: 裸字面量 \"{value}\" → 应使用 {FORBIDDEN[value]}"
                    )
    return violations


def main() -> int:
    violations = scan()
    if violations:
        print("发现业务语义裸字面量：")
        for item in violations:
            print("  " + item)
        return 1
    print("check-hardcoded-strings: clean")
    return 0


if __name__ == "__main__":
    sys.exit(main())
