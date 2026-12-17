package com.ai.kb.agent.react;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.model.tool.DefaultToolCallingChatOptions;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

public class ReActDemo {

    public static void main(String[] args) {
        System.out.println("================ Day7 受控 ReAct 循环 离线实测 ================");

        // 场景1：正常收敛——第1轮查余额，第2轮给最终回答
        System.out.println("\n========== 场景1 正常收敛 ==========");
        ReActResult r1 = run("E1001 还有几天年假？",
                new ScriptedChatModel(List.of(
                        toolIntent("queryLeaveBalance", "{\"employeeId\":\"E1001\"}"))),
                new GuardConfig(5, 100000, 3));
        printResult(r1);

        // 场景2：判重熔断——模型反复用同一参数调同一工具（死循环）
        System.out.println("\n========== 场景2 判重熔断（同工具同参数） ==========");
        ReActResult r2 = run("查 E1002 余额（模型陷入重复）",
                new ScriptedChatModel(List.of(
                        toolIntent("queryLeaveBalance", "{\"employeeId\":\"E1002\"}"),
                        toolIntent("queryLeaveBalance", "{ \"employeeId\" : \"E1002\" }"), // 仅空白不同
                        toolIntent("queryLeaveBalance", "{\"employeeId\":\"E1002\"}"),
                        toolIntent("queryLeaveBalance", "{\"employeeId\":\"E1002\"}"))),
                new GuardConfig(8, 100000, 2)); // 阈值2：第3次触发
        printResult(r2);

        // 场景3：Token 预算降级——每轮输出超长文本
        System.out.println("\n========== 场景3 Token 预算降级 ==========");
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 60; i++) longText.append("这是一段很长的思考文本用于消耗预算");
        ReActResult r3 = run("一个会超预算的问题",
                new ScriptedChatModel(List.of(textAnswer(longText.toString()))),
                new GuardConfig(5, 100, 3)); // 预算100，第1轮就超
        printResult(r3);

        // 场景4：最大轮次熔断——每轮参数不同绕过判重，但始终不收敛
        System.out.println("\n========== 场景4 最大轮次熔断（始终不收敛） ==========");
        List<AssistantMessage> loopScript = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            loopScript.add(toolIntent("queryLeaveBalance",
                    "{\"employeeId\":\"E100" + (i % 2 + 1) + "\",\"nonce\":" + i + "}"));
        }
        ReActResult r4 = run("一个永远答不完的问题",
                new ScriptedChatModel(loopScript),
                new GuardConfig(3, 100000, 3)); // 最大3轮；每轮 nonce 不同→argsHash 不同→绕过判重
        printResult(r4);

        System.out.println("\n================ 最终余额 ================");
        System.out.println(BALANCE);
    }

    static void printResult(ReActResult r) {
        System.out.println("  >>> 停止原因: " + r.reason + " | " + r.reason.desc);
        System.out.println("  >>> 轮次: " + r.rounds + " | 累计tokens≈" + r.tokensUsed);
        System.out.println("  >>> 最终输出: " + r.finalAnswer);
    }

    // 护栏配置：三个数字，对应三道护栏
    static class GuardConfig {
        final int maxRounds;       // ① 最大轮次
        final int maxTokens;       // ② Token 预算
        final int repeatThreshold; // ③ 同一 tool+argsHash 允许的最大次数，超过熔断
        GuardConfig(int maxRounds, int maxTokens, int repeatThreshold) {
            this.maxRounds = maxRounds;
            this.maxTokens = maxTokens;
            this.repeatThreshold = repeatThreshold;
        }
    }

    // 停止原因：一次运行为什么结束，全部枚举出来
    enum StopReason {
        ANSWER("模型给出最终回答，正常收敛"),
        MAX_ROUNDS("达到最大轮次上限，强制熔断"),
        TOKEN_BUDGET("Token 预算耗尽，降级退出"),
        REPEAT_BREAKER("检测到同工具同参数重复调用，判重熔断");
        final String desc;
        StopReason(String desc) { this.desc = desc; }
    }

    // 一次运行的返回结果
    static class ReActResult {
        StopReason reason;
        int rounds;
        int tokensUsed;
        String finalAnswer;
        ReActResult(StopReason reason, int rounds, int tokensUsed, String finalAnswer) {
            this.reason = reason;
            this.rounds = rounds;
            this.tokensUsed = tokensUsed;
            this.finalAnswer = finalAnswer;
        }
    }

    // 熔断异常（备用：也可直接在循环里 return，这里定义出来便于理解意图）
    static class CircuitBreakException extends RuntimeException {
        final StopReason reason;
        CircuitBreakException(StopReason reason, String msg) { super(msg); this.reason = reason; }
    }

    static class ScriptedChatModel {
        private final Deque<AssistantMessage> script;
        ScriptedChatModel(List<AssistantMessage> script) { this.script = new ArrayDeque<>(script); }

        ChatResponse call() {
            AssistantMessage output = !script.isEmpty() ? script.poll()
                    : AssistantMessage.builder().content("（模型最终回答）已根据工具结果完成处理。").build();
            return new ChatResponse(List.of(new Generation(output)));
        }
    }

    // 构造"模型想调用工具"的意图（模拟 Day6 里模型返回的 ToolCall）
    static AssistantMessage toolIntent(String toolName, String argsJson) {
        return AssistantMessage.builder()
                .toolCalls(List.of(new AssistantMessage.ToolCall(
                        "call_" + toolName + "_" + Math.abs(argsJson.hashCode()),
                        "function", toolName, argsJson)))
                .build();
    }

    static AssistantMessage textAnswer(String text) {
        return AssistantMessage.builder().content(text).build();
    }

    static String argsHash(String argsJson) {
        String canonical = argsJson.replaceAll("\\s+", "");   // 规范化：去空白
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString().substring(0, 16); // 取前16位展示足够
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    static int estimateTokens(Message msg) {
        String text = (msg instanceof AssistantMessage am)
                ? (am.getText() == null ? "" : am.getText())
                + (am.getToolCalls() == null ? "" : am.getToolCalls().toString())
                : msg.getText();
        return text.length() / 2;   // 字符数/2 近似，只为演示机制
    }

    private static final Map<String, Integer> BALANCE = new HashMap<>(Map.of("E1001", 15, "E1002", 8));

    static ToolCallback queryBalanceTool() {
        return FunctionToolCallback.builder("queryLeaveBalance",
                        (Map<String, Object> args, ToolContext ctx) -> {
                            String emp = String.valueOf(args.get("employeeId"));
                            return "员工 " + emp + " 年假余额：" + BALANCE.getOrDefault(emp, 0) + " 天";
                        })
                .description("查询指定员工年假余额")
                .inputType(Map.class)
                .build();
    }

    static ToolCallback submitLeaveTool() {
        return FunctionToolCallback.builder("submitLeaveRequest",
                        (Map<String, Object> args, ToolContext ctx) -> {
                            String emp = String.valueOf(args.get("employeeId"));
                            int days = Integer.parseInt(String.valueOf(args.get("days")));
                            int left = BALANCE.getOrDefault(emp, 0);
                            BALANCE.put(emp, left - days);
                            return "提交成功：" + emp + " 请假 " + days + " 天，余额 " + (left - days) + " 天";
                        })
                .description("提交请假申请")
                .inputType(Map.class)
                .build();
    }

    // 把 Day6 的"意图→执行→回填"原子能力封成一步
    static List<Message> executeTools(List<Message> history, AssistantMessage assistant,
                                      ToolCallingManager manager) {
        ChatResponse response = new ChatResponse(List.of(new Generation(assistant)));
        var options = DefaultToolCallingChatOptions.builder()
                .toolCallbacks(queryBalanceTool(), submitLeaveTool())
                .build();
        var frameworkPrompt = new org.springframework.ai.chat.prompt.Prompt(history, options);
        ToolExecutionResult result = manager.executeToolCalls(frameworkPrompt, response);
        return result.conversationHistory();   // 回填后的消息列表，交给下一轮
    }

    static ReActResult run(String question, ScriptedChatModel model, GuardConfig cfg) {
        List<Message> history = new ArrayList<>();
        history.add(new UserMessage(question));

        // 判重台账：key = 工具名 + "#" + argsHash
        Map<String, Integer> callLedger = new HashMap<>();
        ToolCallingManager manager = DefaultToolCallingManager.builder().build();

        int tokensUsed = 0;

        // ★护栏①：最大轮次——循环次数硬上限，写死在 for 条件里
        for (int round = 1; round <= cfg.maxRounds; round++) {
            System.out.println("\n  --- 第 " + round + " 轮 ---");

            // 1) 调模型（此处 mock；真实项目换成 chatModel.call(prompt)）
            ChatResponse response = model.call();
            AssistantMessage output = response.getResult().getOutput();
            history.add(output);

            // 2) ★护栏②：Token 预算——累加本轮消耗，超预算立即降级
            int thisTurnTokens = (output.getToolCalls() == null)
                    ? estimateTokens(output)
                    : output.getToolCalls().stream().mapToInt(tc -> tc.arguments().length() / 2).sum()
                    + estimateTokens(output);
            tokensUsed += thisTurnTokens;
            System.out.println("  模型输出: " + brief(output) + "  [累计tokens≈" + tokensUsed + "/" + cfg.maxTokens + "]");
            if (tokensUsed > cfg.maxTokens) {
                return new ReActResult(StopReason.TOKEN_BUDGET, round, tokensUsed,
                        "（降级回答）预算不足，已停止推理");
            }

            // 3) 没有工具调用 → 最终回答，正常收敛
            if (output.getToolCalls() == null || output.getToolCalls().isEmpty()) {
                return new ReActResult(StopReason.ANSWER, round, tokensUsed, output.getText());
            }

            // 4) ★护栏③：tool+argsHash 判重熔断
            for (AssistantMessage.ToolCall tc : output.getToolCalls()) {
                String key = tc.name() + "#" + argsHash(tc.arguments());
                int count = callLedger.merge(key, 1, Integer::sum);   // 登记并计数
                System.out.println("  调用意图: " + tc.name() + "(" + tc.arguments() + ")"
                        + "  argsHash=" + argsHash(tc.arguments()) + "  第" + count + "次");
                if (count > cfg.repeatThreshold) {
                    return new ReActResult(StopReason.REPEAT_BREAKER, round, tokensUsed,
                            "（熔断）检测到同工具同参数重复调用 " + count + " 次，已停止");
                }
            }

            // 5) 执行工具并回填，进入下一轮
            history = executeTools(history, output, manager);
        }

        // for 正常走完都没 return → 达到轮次上限
        return new ReActResult(StopReason.MAX_ROUNDS, cfg.maxRounds, tokensUsed,
                "（熔断）达到最大轮次 " + cfg.maxRounds + "，强制停止");
    }

    static String brief(AssistantMessage am) {
        if (am.getToolCalls() != null && !am.getToolCalls().isEmpty()) {
            return "[TOOL_CALL] " + am.getToolCalls().get(0).name();
        }
        return "[TEXT] " + am.getText();
    }

}
