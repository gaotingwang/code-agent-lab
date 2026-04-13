package com.gtw.example.agent.chat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gtw.example.agent.permission.PermissionDecision;
import com.gtw.example.agent.permission.PermissionEvaluation;
import com.gtw.example.agent.permission.PermissionEvaluator;
import com.gtw.example.agent.tool.AgentToolContext;
import com.gtw.example.agent.tool.ToolResult;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import org.springframework.stereotype.Component;

/**
 * 只管真实执行工具，请求分发时通过 toolRegistry 拿到具体工具实例
 */
@Component
public class ToolExecutor {

    private final ToolRegistry toolRegistry;
    private final ObjectMapper objectMapper;
    private final PermissionEvaluator permissionEvaluator;

    public ToolExecutor(
            ToolRegistry toolRegistry,
            ObjectMapper objectMapper,
            PermissionEvaluator permissionEvaluator
    ) {
        this.toolRegistry = toolRegistry;
        this.objectMapper = objectMapper;
        this.permissionEvaluator = permissionEvaluator;
    }

    /**
     * 真实决定工具怎么执行
     */
    public ToolResult execute(ToolExecutionRequest request, AgentToolContext context) {
        // 权限判断必须发生在真实执行之前，而且要在 Runtime 主链路里
        PermissionEvaluation evaluation = permissionEvaluator.evaluate(request.name(), summarizeArguments(request));
        if (evaluation.decision() == PermissionDecision.ASK) {
            return ToolResult.failure(
                    "需要用户确认",
                    """
                    Agent 想调用工具: %s
                    参数摘要: %s
                    风险等级: %s
                    原因: %s
                    当前阶段先拦截该操作，下一步会接入真正的确认机制。
                    """.formatted(
                            evaluation.toolName(),
                            evaluation.argumentSummary(),
                            evaluation.reason().riskLevel(),
                            evaluation.reason().message()
                    ).trim()
            );
        }
        if (evaluation.decision() == PermissionDecision.DENY) {
            return ToolResult.failure("权限拒绝", evaluation.reason().message());
        }

        return switch (request.name()) {
            case "readFile" -> toolRegistry.readFileTool().execute(extractPath(request.arguments()), context);
            case "listFiles" -> toolRegistry.listFilesTool().execute(
                    extractPath(request.arguments()),
                    extractMaxDepth(request.arguments()),
                    context
            );
            case "searchCode" -> toolRegistry.searchCodeTool().execute(
                    extractKeyword(request.arguments()),
                    extractPath(request.arguments()),
                    extractMaxResults(request.arguments()),
                    context
            );
            case "editFile" -> toolRegistry.editFileTool().execute(
                    extractPath(request.arguments()),
                    extractContent(request.arguments()),
                    context
            );
            default -> ToolResult.failure("未知工具", "当前不支持工具: " + request.name());
        };
    }

    public String serialize(ToolResult toolResult) {
        try {
            return objectMapper.writeValueAsString(toolResult);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("无法序列化工具结果", exception);
        }
    }

    private String extractPath(String arguments) {
        try {
            JsonNode root = objectMapper.readTree(arguments);
            JsonNode pathNode = root.get("path");
            if (pathNode == null || pathNode.isNull() || pathNode.asText().isBlank()) {
                throw new IllegalArgumentException("工具参数里缺少 path");
            }
            return pathNode.asText();
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("无法解析工具参数: " + arguments, exception);
        }
    }

    private Integer extractMaxDepth(String arguments) {
        try {
            JsonNode root = objectMapper.readTree(arguments);
            JsonNode maxDepthNode = root.get("maxDepth");
            if (maxDepthNode == null || maxDepthNode.isNull()) {
                return null;
            }
            return maxDepthNode.asInt();
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("无法解析工具参数: " + arguments, exception);
        }
    }

    private String extractKeyword(String arguments) {
        try {
            JsonNode root = objectMapper.readTree(arguments);
            JsonNode keywordNode = root.get("keyword");
            if (keywordNode == null || keywordNode.isNull() || keywordNode.asText().isBlank()) {
                throw new IllegalArgumentException("工具参数里缺少 keyword");
            }
            return keywordNode.asText();
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("无法解析工具参数: " + arguments, exception);
        }
    }

    private Integer extractMaxResults(String arguments) {
        try {
            JsonNode root = objectMapper.readTree(arguments);
            JsonNode maxResultsNode = root.get("maxResults");
            if (maxResultsNode == null || maxResultsNode.isNull()) {
                return null;
            }
            return maxResultsNode.asInt();
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("无法解析工具参数: " + arguments, exception);
        }
    }

    private String extractContent(String arguments) {
        try {
            JsonNode root = objectMapper.readTree(arguments);
            JsonNode contentNode = root.get("content");
            if (contentNode == null || contentNode.isNull()) {
                throw new IllegalArgumentException("工具参数里缺少 content");
            }
            return contentNode.asText();
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("无法解析工具参数: " + arguments, exception);
        }
    }

    private String summarizeArguments(ToolExecutionRequest request) {
        try {
            JsonNode root = objectMapper.readTree(request.arguments());
            if (root.hasNonNull("path")) {
                return "path=" + root.get("path").asText();
            }
            if (root.hasNonNull("keyword")) {
                return "keyword=" + root.get("keyword").asText();
            }
            return request.arguments();
        } catch (JsonProcessingException exception) {
            return request.arguments();
        }
    }
}
