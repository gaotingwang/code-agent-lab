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
public class EditFileTool {

    @Tool("Propose replacing the full UTF-8 text content of a file under the current project directory; runtime will request confirmation before the write is actually executed")
    public String editFile(
            @P("Path relative to the project root") String path,
            @P("The complete new file content") String content
    ) {
        return path;
    }

    public ToolResult execute(String relativePath, String newContent, AgentToolContext context) {
        try {
            Path normalized = normalizePath(relativePath, context.workingDirectory());
            Path parent = normalized.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(normalized, newContent, StandardCharsets.UTF_8);
            String summary = "已写入文件: " + context.workingDirectory().relativize(normalized);
            return ToolResult.success(summary, newContent);
        } catch (InvalidPathException exception) {
            return ToolResult.failure("路径非法", exception.getMessage());
        } catch (IOException exception) {
            return ToolResult.failure("写入失败", exception.getMessage());
        }
    }

    private Path normalizePath(String relativePath, Path workingDirectory) {
        Path candidate = Paths.get(relativePath).normalize();
        Path resolved = workingDirectory.resolve(candidate).normalize();
        if (!resolved.startsWith(workingDirectory)) {
            throw new InvalidPathException(relativePath, "路径越界，不允许修改项目目录之外的文件");
        }
        return resolved;
    }
}
