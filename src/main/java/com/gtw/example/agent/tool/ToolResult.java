package com.gtw.example.agent.tool;

/**
 * 工具执行结果的统一结构
 */
public record ToolResult(boolean ok, String summary, String content, String error) {

    public static ToolResult success(String summary, String content) {
        return new ToolResult(true, summary, content, null);
    }

    public static ToolResult failure(String summary, String error) {
        return new ToolResult(false, summary, null, error);
    }
}
