package com.ai.kb.shared.domain;

/**
 * 跨模块固定业务标识集中定义。JDK-only。
 */
public final class BusinessConstants {

    private BusinessConstants() {
    }

    public static final String TOOL_KB_SEARCH = "kb_search";
    public static final String TOOL_LEAVE_APPLY = "leave_apply";

    public static final String HEADER_TRACE_ID = "X-Trace-Id";
    public static final String MDC_TRACE_ID = "traceId";
    public static final String MDC_TENANT_ID = "tenantId";
    public static final String MDC_USER_ID = "userId";

    public static final String PROMPT_LABEL_ROLE = "角色";
    public static final String PROMPT_LABEL_TASK = "任务";
    public static final String PROMPT_LABEL_FORMAT = "格式";
    public static final String PROMPT_LABEL_CONTEXT = "上下文";
    public static final String PROMPT_LABEL_QUESTION = "用户问题";

    public static final String ERR_NOT_AUTHENTICATED = "未认证";
    public static final String ERR_UNKNOWN_APPROVAL_ACTION = "未知审批动作: ";
}
