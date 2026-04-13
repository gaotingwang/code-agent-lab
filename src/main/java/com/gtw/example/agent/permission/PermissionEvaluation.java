package com.gtw.example.agent.permission;

/**
 * 收口一次工具执行前的权限判断结果。
 */
public record PermissionEvaluation(
        PermissionDecision decision,
        String toolName,
        String argumentSummary,
        PermissionReason reason
) {
}
