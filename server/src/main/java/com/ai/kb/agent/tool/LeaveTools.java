package com.ai.kb.agent.tool;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class LeaveTools {
    private final Validator validator;
    private final Map<String, Integer> balance;

    LeaveTools(Validator validator, Map<String, Integer> balance) {
        this.validator = validator;
        this.balance = balance;
    }

    private <T> void validate(T obj) {
        Set<ConstraintViolation<T>> violations = validator.validate(obj);
        if (!violations.isEmpty()) {
            String msg = violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .collect(Collectors.joining("; "));
            throw new ToolCallingDemo.ToolValidationException("参数校验失败: " + msg);
        }
    }

    /**
     * // —— 工具1（读）：查询年假余额 ——
     *         ToolCallback queryBalanceTool = FunctionToolCallback
     *                 .builder("queryLeaveBalance", (LeaveBalanceQuery q, ToolContext ctx) -> {
     *                     validate(validator, q);                          // ★ 执行前强校验
     *                     int left = BALANCE.getOrDefault(q.getEmployeeId(), 0);
     *                     return "员工 " + q.getEmployeeId() + " 年假余额：" + left + " 天";
     *                 })
     *                 .description("查询指定员工的剩余年假天数。入参 employeeId 形如 E1001。")
     *                 .inputType(LeaveBalanceQuery.class)
     *                 .build();
     */
    @Tool(name = "queryLeaveBalance", description = "查询指定员工的剩余年假天数。")
    public String query(@ToolParam(description = "员工号，形如 E1001") LeaveBalanceQuery q) {
        validate(q);                              // ★ 执行前强校验，注解式也绝不能省
        int left = balance.getOrDefault(q.getEmployeeId(), 0);
        return "员工 " + q.getEmployeeId() + " 年假余额：" + left + " 天";
    }

    @Tool(name = "submitLeaveRequest", description = "提交年假申请，days 1~20。")
    public String submit(@ToolParam(description = "请假请求：employeeId/days/reason") LeaveRequest r) {
        validate(r);                              // ★ 执行前强校验
        int left = balance.getOrDefault(r.getEmployeeId(), 0);
        if (r.getDays() > left) {
            throw new ToolCallingDemo.ToolValidationException("余额不足：" + r.getEmployeeId()
                    + " 仅剩 " + left + " 天，申请 " + r.getDays() + " 天");
        }
        balance.put(r.getEmployeeId(), left - r.getDays());
        return "请假申请已提交：" + r.getEmployeeId() + " 请假 " + r.getDays()
                + " 天，事由=" + r.getReason() + "，剩余年假 " + balance.get(r.getEmployeeId()) + " 天";
    }
}
