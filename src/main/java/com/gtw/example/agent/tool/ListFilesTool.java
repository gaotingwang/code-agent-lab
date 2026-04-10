package com.gtw.example.agent.tool;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

@Component
public class ListFilesTool {

    private static final int DEFAULT_MAX_DEPTH = 4;
    private static final int MAX_ALLOWED_DEPTH = 8;
    private static final int MAX_RESULTS = 200;

    @Tool("List files under a directory in the current project so you can locate relevant code before reading files")
    public String listFiles(
            @P("Directory path relative to the project root, use '.' for the whole project") String path,
            @P("Maximum directory depth to scan, recommended 2 to 5") Integer maxDepth
    ) {
        return path + ":" + maxDepth;
    }

    public ToolResult execute(String relativePath, Integer maxDepth, AgentToolContext context) {
        try {
            Path normalized = normalizePath(relativePath, context.workingDirectory());
            if (!Files.exists(normalized)) {
                return ToolResult.failure("目录不存在", "找不到目录: " + relativePath);
            }
            if (!Files.isDirectory(normalized)) {
                return ToolResult.failure("路径不是目录", "目标路径不是目录: " + relativePath);
            }

            int safeDepth = normalizeDepth(maxDepth);
            List<String> paths;
            try (Stream<Path> stream = Files.walk(normalized, safeDepth)) {
                paths = stream
                        .filter(path -> !path.equals(normalized))
                        .filter(this::shouldInclude)
                        .sorted(Comparator.comparing(Path::toString))
                        .limit(MAX_RESULTS)
                        .map(path -> context.workingDirectory().relativize(path).toString())
                        .toList();
            }

            String summary = "已列出 " + paths.size() + " 个路径，扫描目录: "
                    + context.workingDirectory().relativize(normalized)
                    + "，最大深度: " + safeDepth;
            return ToolResult.success(summary, String.join(System.lineSeparator(), paths));
        } catch (InvalidPathException exception) {
            return ToolResult.failure("路径非法", exception.getMessage());
        } catch (IOException exception) {
            return ToolResult.failure("列出目录失败", exception.getMessage());
        }
    }

    private int normalizeDepth(Integer maxDepth) {
        if (maxDepth == null) {
            return DEFAULT_MAX_DEPTH;
        }
        return Math.max(1, Math.min(maxDepth, MAX_ALLOWED_DEPTH));
    }

    private boolean shouldInclude(Path path) {
        for (Path segment : path) {
            String name = segment.toString();
            if (".git".equals(name) || "target".equals(name) || "node_modules".equals(name) || ".idea".equals(name)) {
                return false;
            }
        }
        return true;
    }

    private Path normalizePath(String relativePath, Path workingDirectory) {
        Path candidate = Paths.get(relativePath).normalize();
        Path resolved = workingDirectory.resolve(candidate).normalize();
        if (!resolved.startsWith(workingDirectory)) {
            throw new InvalidPathException(relativePath, "路径越界，不允许读取项目目录之外的内容");
        }
        return resolved;
    }
}
