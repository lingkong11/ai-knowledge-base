package com.ai.kb.agent.tool;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingChatOptions;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;

import java.util.List;
import java.util.Map;

/**
 * Day6 进阶 A：注解式工具 @Tool / @ToolParam 的完整驱动 Demo。
 *
 * 与上午编程式 ToolCallingDemo 的区别只在"工具怎么定义"：
 *   上午：FunctionToolCallback.builder(name, fn) 逐个构造
 *   今天：LeaveTools 上贴 @Tool，MethodToolCallbackProvider 反射批量收集
 * 拿到 ToolCallback[] 之后，走的是同一条 ToolCallingManager 四段链路。
 *
 * 本类只负责"驱动"：造 Validator / 收集工具 / mock 模型意图 / 跑四场景 / 打印结果。
 */
public class ToolAnnotationDemo {

    public static void main(String[] args) {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        Validator validator = factory.getValidator();
        Map<String, Integer> balance = new java.util.HashMap<>(Map.of("E1001", 15, "E1002", 8));

        // 注解式：Provider 反射扫描 LeaveTools 上的 @Tool 方法，生成 ToolCallback[]
        ToolCallback[] tools = MethodToolCallbackProvider.builder()
                .toolObjects(new LeaveTools(validator, balance))
                .build()
                .getToolCallbacks();

        // 打印工具定义，亲眼看见模型拿到的 JSON Schema（含形参名 q / r）
        System.out.println("========== 生成的工具定义（JSON Schema） ==========");
        for (ToolCallback t : tools) {
            System.out.println("name=" + t.getToolDefinition().name());
            System.out.println("desc=" + t.getToolDefinition().description());
            System.out.println("inputSchema=" + t.getToolDefinition().inputSchema());
        }

        ToolCallingManager manager = DefaultToolCallingManager.builder().build();
        System.out.println("\n========== Day6 进阶A 注解式工具四场景 ==========\n");

        // 注解式 DTO 单参数：arguments 按形参名包裹 —— {"q":{...}} / {"r":{...}}
        run(manager, tools, "场景1 合法读", "queryLeaveBalance",
                "{\"q\":{\"employeeId\":\"E1001\"}}");
        run(manager, tools, "场景2 合法写", "submitLeaveRequest",
                "{\"r\":{\"employeeId\":\"E1001\",\"days\":3,\"reason\":\"家中有事\"}}");
        run(manager, tools, "场景3 days=-5 拦截", "submitLeaveRequest",
                "{\"r\":{\"employeeId\":\"E1001\",\"days\":-5,\"reason\":\"测试\"}}");
        run(manager, tools, "场景4 days=100 拦截", "submitLeaveRequest",
                "{\"r\":{\"employeeId\":\"E1002\",\"days\":100,\"reason\":\"长假\"}}");

        System.out.println("\n最终余额: " + balance);
        factory.close();
    }

    /** 手工构造"模型输出的 ToolCall 意图"，走真实 ToolCallingManager 链路。 */
    private static void run(ToolCallingManager manager, ToolCallback[] tools,
                            String title, String toolName, String arguments) {
        System.out.println("---------- " + title + " ----------");
        AssistantMessage toolCallMsg = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall("call_1", "function", toolName, arguments)))
                .build();
        ChatResponse response = new ChatResponse(List.of(new Generation(toolCallMsg)));
        Prompt prompt = Prompt.builder()
                .messages(List.<Message>of(new UserMessage("帮我处理请假")))
                .chatOptions(DefaultToolCallingChatOptions.builder().toolCallbacks(tools).build())
                .build();
        try {
            ToolExecutionResult result = manager.executeToolCalls(prompt, response);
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
}
