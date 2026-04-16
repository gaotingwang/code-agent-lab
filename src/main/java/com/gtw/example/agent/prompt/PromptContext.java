package com.gtw.example.agent.prompt;

import java.nio.file.Path;

/**
 * 只向 Prompt 暴露最小动态上下文，避免直接依赖完整会话对象。
 */
public record PromptContext(
        Path workingDirectory,
        String sessionId,
        String userMessage,
        PromptTaskState taskState
) {
}
