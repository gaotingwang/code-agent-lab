package com.gtw.example.agent.tool;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

@Component
public class SearchCodeTool {

    // Search needs to reach typical Java source files from project root, such as src/main/java/com/example/...
    private static final int DEFAULT_MAX_DEPTH = 12;
    private static final int DEFAULT_MAX_RESULTS = 20;
    private static final int MAX_ALLOWED_RESULTS = 50;
    private static final int MAX_FILE_SIZE_BYTES = 256 * 1024;

    @Tool("Search text in project files so you can locate relevant code before reading full files")
    public String searchCode(
            @P("Text to search for, such as a class name, method name, package, error, or keyword") String keyword,
            @P("Directory path relative to the project root, use '.' for the whole project") String path,
            @P("Maximum number of matching lines to return, recommended 5 to 20") Integer maxResults
    ) {
        return keyword + ":" + path + ":" + maxResults;
    }

    public ToolResult execute(String keyword, String relativePath, Integer maxResults, AgentToolContext context) {
        if (keyword == null || keyword.isBlank()) {
            return ToolResult.failure("缺少搜索词", "keyword 不能为空");
        }

        try {
            Path normalized = normalizePath(relativePath, context.workingDirectory());
            if (!Files.exists(normalized)) {
                return ToolResult.failure("目录不存在", "找不到路径: " + relativePath);
            }

            int safeMaxResults = normalizeMaxResults(maxResults);
            List<String> matches = new ArrayList<String>();
            try (Stream<Path> stream = Files.isDirectory(normalized)
                    ? Files.walk(normalized, DEFAULT_MAX_DEPTH)
                    : Stream.of(normalized)) {
                List<Path> candidates = stream
                        .filter(Files::isRegularFile)
                        .filter(this::shouldInclude)
                        .sorted(Comparator.comparing(Path::toString))
                        .toList();

                for (Path file : candidates) {
                    collectMatches(file, keyword, context, matches, safeMaxResults);
                    if (matches.size() >= safeMaxResults) {
                        break;
                    }
                }
            }

            if (matches.isEmpty()) {
                return ToolResult.success("未找到匹配内容", "在路径 " + relativePath + " 下没有找到关键词: " + keyword);
            }

            String summary = "已找到 " + matches.size() + " 条匹配，关键词: " + keyword;
            return ToolResult.success(summary, String.join(System.lineSeparator(), matches));
        } catch (InvalidPathException exception) {
            return ToolResult.failure("路径非法", exception.getMessage());
        } catch (IOException exception) {
            return ToolResult.failure("搜索失败", exception.getMessage());
        }
    }

    private void collectMatches(
            Path file,
            String keyword,
            AgentToolContext context,
            List<String> matches,
            int maxResults
    ) throws IOException {
        if (Files.size(file) > MAX_FILE_SIZE_BYTES) {
            return;
        }

        String normalizedKeyword = keyword.toLowerCase(Locale.ROOT);
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.toLowerCase(Locale.ROOT).contains(normalizedKeyword)) {
                String relative = context.workingDirectory().relativize(file).toString();
                matches.add(relative + ":" + (index + 1) + ": " + line.trim());
                if (matches.size() >= maxResults) {
                    return;
                }
            }
        }
    }

    private int normalizeMaxResults(Integer maxResults) {
        if (maxResults == null) {
            return DEFAULT_MAX_RESULTS;
        }
        return Math.max(1, Math.min(maxResults, MAX_ALLOWED_RESULTS));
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
            throw new InvalidPathException(relativePath, "路径越界，不允许搜索项目目录之外的内容");
        }
        return resolved;
    }
}
