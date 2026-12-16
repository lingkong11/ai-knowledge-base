package com.ai.kb.agent.tool;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingChatOptions;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Day6 Tool Calling 全链路 Demo（离线，不依赖真实 LLM Key）。
 *
 * 四段链路：模型输出调用意图 -> Java 端 Bean Validation 强校验 -> 执行工具 -> 结果回填会话。
 * 这里用手工构造的 AssistantMessage.ToolCall 模拟“模型输出的调用意图”（真实场景由 DashScope 返回），
 * 其余三段走 Spring AI 2.1 真实 API：FunctionToolCallback / ToolCallingManager / ToolResponseMessage。
 */
public class ToolCallingDemo {

    /** 校验失败的自定义异常：让框架把错误回填，而不是让整个调用崩溃 */
    public static class ToolValidationException extends RuntimeException {
        public ToolValidationException(String msg) { super(msg); }
    }

    /** 模拟业务数据：读工具查余额，写工具提交后扣减 */
    private static final Map<String, Integer> BALANCE = new java.util.HashMap<>(Map.of(
            "E1001", 15, "E1002", 8
    ));

    public static void main(String[] args) {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        Validator validator = factory.getValidator();

        // —— 工具1（读）：查询年假余额 ——
        ToolCallback queryBalanceTool = FunctionToolCallback
                .builder("queryLeaveBalance", (LeaveBalanceQuery q, ToolContext ctx) -> {
                    validate(validator, q);                          // ★ 执行前强校验
                    int left = BALANCE.getOrDefault(q.getEmployeeId(), 0);
                    return "员工 " + q.getEmployeeId() + " 年假余额：" + left + " 天";
                })
                .description("查询指定员工的剩余年假天数。入参 employeeId 形如 E1001。")
                .inputType(LeaveBalanceQuery.class)
                .build();

        // —— 工具2（写）：提交请假申请 ——
        ToolCallback submitLeaveTool = FunctionToolCallback
                .builder("submitLeaveRequest", (LeaveRequest r, ToolContext ctx) -> {
                    validate(validator, r);                          // ★ 执行前强校验
                    int left = BALANCE.getOrDefault(r.getEmployeeId(), 0);
                    if (r.getDays() > left) {
                        throw new ToolValidationException("余额不足：" + r.getEmployeeId()
                                + " 仅剩 " + left + " 天，申请 " + r.getDays() + " 天");
                    }
                    BALANCE.put(r.getEmployeeId(), left - r.getDays());   // 真正写操作
                    return "请假申请已提交：" + r.getEmployeeId() + " 请假 " + r.getDays()
                            + " 天，事由=" + r.getReason() + "，剩余年假 " + BALANCE.get(r.getEmployeeId()) + " 天";
                })
                .description("提交年假申请。入参 employeeId/days/reason，days 1~20。")
                .inputType(LeaveRequest.class)
                .build();

        ToolCallback[] tools = { queryBalanceTool, submitLeaveTool };
        ToolCallingManager manager = DefaultToolCallingManager.builder().build();

        System.out.println("================ Day6 Tool Calling 全链路 ================\n");

        // —— 场景1：合法读调用 ——
        run(manager, tools, "场景1 合法读：查询 E1001 年假余额",
                "queryLeaveBalance", "{\"employeeId\":\"E1001\"}");

        // —— 场景2：合法写调用 ——
        run(manager, tools, "场景2 合法写：E1001 请 3 天假",
                "submitLeaveRequest", "{\"employeeId\":\"E1001\",\"days\":3,\"reason\":\"家中有事\"}");

        // —— 场景3：非法参数（days=-5）被 Bean Validation 拦截 ——
        run(manager, tools, "场景3 非法参数：days=-5 应被校验拦截",
                "submitLeaveRequest", "{\"employeeId\":\"E1001\",\"days\":-5,\"reason\":\"测试\"}");

        // —— 场景4：业务规则校验（余额不足 / 超上限）被拦截 ——
        run(manager, tools, "场景4 业务规则：E1002 请 100 天（既超上限又超余额）",
                "submitLeaveRequest", "{\"employeeId\":\"E1002\",\"days\":100,\"reason\":\"长假\"}");

        System.out.println("\n================ 最终余额（验证写操作真实发生） ================");
        System.out.println(BALANCE);

        factory.close();
    }

    /** 手工构造“模型输出的 ToolCall 意图”，走真实 ToolCallingManager 链路 */
    private static void run(ToolCallingManager manager, ToolCallback[] tools,
                            String title, String toolName, String arguments) {
        System.out.println("---------- " + title + " ----------");
        System.out.println("模型输出意图: " + toolName + "(" + arguments + ")");

        // 模拟模型输出：AssistantMessage 带一个 ToolCall（真实场景由 LLM 返回）
        AssistantMessage toolCallMsg = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall(
                        "call_" + toolName, "function", toolName, arguments)))
                .build();
        ChatResponse response = new ChatResponse(List.of(new Generation(toolCallMsg)));

        // Prompt 携带工具定义（ToolCallingManager 从这里解析 toolCallbacks）
        Prompt prompt = Prompt.builder()
                .messages(List.<Message>of(new UserMessage("帮我处理请假")))
                .chatOptions(DefaultToolCallingChatOptions.builder()
                        .toolCallbacks(tools)
                        .build())
                .build();

        try {
            ToolExecutionResult result = manager.executeToolCalls(prompt, response);
            // 从回填后的会话历史里取 ToolResponseMessage（最后一条）
            Message last = result.conversationHistory().get(result.conversationHistory().size() - 1);
            if (last instanceof ToolResponseMessage trm) {
                for (ToolResponseMessage.ToolResponse tr : trm.getResponses()) {
                    System.out.println("回填结果: " + tr.responseData());
                }
            }
        } catch (Exception e) {
            System.out.println("异常: " + e.getClass().getSimpleName() + " - " + e.getMessage());
        }
        System.out.println();
    }

    /** 执行前强校验：违反约束直接抛异常，阻止工具体执行 */
    private static <T> void validate(Validator validator, T obj) {
        Set<ConstraintViolation<T>> violations = validator.validate(obj);
        if (!violations.isEmpty()) {
            String msg = violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .collect(Collectors.joining("; "));
            throw new ToolValidationException("参数校验失败: " + msg);
        }
    }
}
