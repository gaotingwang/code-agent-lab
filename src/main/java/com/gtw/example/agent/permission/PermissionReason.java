package com.gtw.example.agent.permission;

/**
 * 审批结果里保留“为什么”，不要只返回 allow/deny。
 */
public record PermissionReason(
        String riskLevel,
        String message
) {
}
