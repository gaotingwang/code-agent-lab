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

    @Tool("Replace the full UTF-8 text content of a file under the current project directory. The content argument must be the complete final file content after modification, not a partial snippet, appended fragment, or patch. Runtime will request confirmation before the write is actually executed.")
    public String editFile(
            @P("Path relative to the project root") String path,
            @P("The complete final file content after modification. You must provide the entire file, not just the changed fragment.") String content
    ) {
        return path;
    }

    public ToolResult execute(String relativePath, String newContent, AgentToolContext context) {
        try {
            Path normalized = normalizePath(relativePath, context.workingDirectory());
            ToolResult protectionFailure = validateOverwrite(normalized, newContent);
            if (protectionFailure != null) {
                return protectionFailure;
            }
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

    private ToolResult validateOverwrite(Path normalized, String newContent) throws IOException {
        if (!Files.exists(normalized)) {
            return null;
        }

        String existingContent = Files.readString(normalized, StandardCharsets.UTF_8);
        if (!looksLikeSuspiciousOverwrite(normalized, existingContent, newContent)) {
            return null;
        }

        String relativeName = normalized.getFileName() == null ? normalized.toString() : normalized.getFileName().toString();
        return ToolResult.failure(
                "检测到疑似整文件误覆盖，已拒绝写入",
                "目标文件 " + relativeName + " 原本像是完整源码文件，但新内容过短或缺少类结构。当前 editFile 需要传完整文件内容，不能只传增量片段。"
        );
    }

    private boolean looksLikeSuspiciousOverwrite(Path normalized, String existingContent, String newContent) {
        if (!normalized.toString().endsWith(".java")) {
            return false;
        }
        if (existingContent == null || existingContent.isBlank() || newContent == null) {
            return false;
        }

        String existing = existingContent.trim();
        String replacement = newContent.trim();
        if (replacement.isBlank()) {
            return true;
        }

        boolean existingLooksLikeJavaSource = existing.contains("class ")
                || existing.contains("interface ")
                || existing.contains("enum ")
                || existing.contains("record ");
        if (!existingLooksLikeJavaSource) {
            return false;
        }

        boolean replacementLooksLikeJavaSource = replacement.contains("class ")
                || replacement.contains("interface ")
                || replacement.contains("enum ")
                || replacement.contains("record ");
        if (replacementLooksLikeJavaSource) {
            return false;
        }

        boolean suspiciouslyShort = replacement.length() < 200
                || replacement.length() * 5 < existing.length();
        boolean commentOnly = replacement.startsWith("//")
                || replacement.startsWith("/*")
                || replacement.startsWith("*");

        return suspiciouslyShort || commentOnly;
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
