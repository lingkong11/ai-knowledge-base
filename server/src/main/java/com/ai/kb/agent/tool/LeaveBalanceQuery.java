package com.ai.kb.agent.tool;

import jakarta.validation.constraints.*;
import lombok.Data;

// —— 读工具入参：查年假余额 ——
@Data
public class LeaveBalanceQuery {
    @NotBlank(message = "employeeId 不能为空")
    @Pattern(regexp = "E\\d{4}", message = "employeeId 格式应为 E + 4位数字，如 E1001")
    private String employeeId;
    // getter / setter
}
