package com.gtw.example.agent.chat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

    public ToolExecutor(
            ToolRegistry toolRegistry,
            ObjectMapper objectMapper
    ) {
        this.toolRegistry = toolRegistry;
        this.objectMapper = objectMapper;
    }

    /**
     * 真实决定工具怎么执行
     */
    public ToolResult execute(ToolExecutionRequest request, AgentToolContext context) {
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
}
