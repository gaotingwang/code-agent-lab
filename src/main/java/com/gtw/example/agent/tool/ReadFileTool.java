package com.gtw.example.agent.tool;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.springframework.stereotype.Component;

@Component
public class ReadFileTool {

    /**
     * 描述层要尽量简单稳定，让模型容易理解
     * 工具是描述给模型看的，不要在这个方法进行真实执行
     * @Tool 方法里直接读文件、改文件、跑命令，相当于把系统权限直接交给模型输出，风险很大。
     * 模型“想做什么”不等于系统“真的照做”。 模型只是在生成一个工具调用建议，它不是可信执行器
     */
    @Tool("Read a UTF-8 text file under the current project directory")
    public String readFile(@P("Path relative to the project root") String path) {
        return path;
    }

    /**
     * 执行层要很严格，处理边界、鉴权、日志、异常、审计
     * 这是readFile工具真实执行逻辑，最终由自己的系统控制
     * @param context 这个放置的是agent tool执行的上下文，有了上下文便于后续加权限、会话和目录的限制等
     * @return 使用ToolResult把工具执行结果收口成统一结果
     */
    public ToolResult execute(String relativePath, AgentToolContext context) {
        try {
            Path normalized = normalizePath(relativePath, context.workingDirectory());
            if (!Files.exists(normalized)) {
                return ToolResult.failure("文件不存在", "找不到文件: " + relativePath);
            }
            if (Files.isDirectory(normalized)) {
                return ToolResult.failure("路径不是文件", "目标路径是目录，不是文件: " + relativePath);
            }

            String content = Files.readString(normalized, StandardCharsets.UTF_8);
            String summary = "已读取文件: " + context.workingDirectory().relativize(normalized);
            return ToolResult.success(summary, content);
        } catch (InvalidPathException exception) {
            return ToolResult.failure("路径非法", exception.getMessage());
        } catch (IOException exception) {
            return ToolResult.failure("读取失败", exception.getMessage());
        }
    }

    private Path normalizePath(String relativePath, Path workingDirectory) {
        Path candidate = Paths.get(relativePath).normalize();
        Path resolved = workingDirectory.resolve(candidate).normalize();
        if (!resolved.startsWith(workingDirectory)) {
            throw new InvalidPathException(relativePath, "路径越界，不允许读取项目目录之外的文件");
        }
        return resolved;
    }
}
