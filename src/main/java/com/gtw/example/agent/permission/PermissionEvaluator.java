package com.gtw.example.agent.permission;

import org.springframework.stereotype.Component;

/**
 * 第一版只做最简单的工具风险分类。
 */
@Component
public class PermissionEvaluator {

    public PermissionEvaluation evaluate(String toolName, String argumentSummary) {
        return switch (toolName) {
            case "readFile", "listFiles", "searchCode" -> new PermissionEvaluation(
                    PermissionDecision.AUTO,
                    toolName,
                    argumentSummary,
                    new PermissionReason("LOW", "读取和搜索类工具属于低风险操作，允许自动执行。")
            );
            case "editFile" -> new PermissionEvaluation(
                    PermissionDecision.ASK,
                    toolName,
                    argumentSummary,
                    new PermissionReason("MEDIUM", "修改项目文件会直接影响代码，需要先得到你的确认。")
            );
            default -> new PermissionEvaluation(
                    PermissionDecision.DENY,
                    toolName,
                    argumentSummary,
                    new PermissionReason("UNKNOWN", "未知工具默认不允许执行。")
            );
        };
    }
}
