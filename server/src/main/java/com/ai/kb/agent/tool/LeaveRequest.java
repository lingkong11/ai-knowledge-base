package com.ai.kb.agent.tool;

import jakarta.validation.constraints.*;
import lombok.Data;

// —— 写工具入参：提交请假 ——
@Data
public class LeaveRequest {
    @NotBlank(message = "employeeId 不能为空")
    @Pattern(regexp = "E\\d{4}", message = "employeeId 格式应为 E + 4位数字")
    private String employeeId;

    @NotNull(message = "days 不能为空")
    @Min(value = 1, message = "days 至少为 1 天")
    @Max(value = 20, message = "days 不能超过 20 天")
    private Integer days;

    @NotBlank(message = "reason 不能为空")
    @Size(max = 100, message = "reason 不能超过 100 字")
    private String reason;
}
