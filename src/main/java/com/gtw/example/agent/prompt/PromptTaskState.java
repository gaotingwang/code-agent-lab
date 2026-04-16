package com.gtw.example.agent.prompt;

import java.util.List;

/**
 * 只向 Prompt 暴露任务状态的只读视图，避免 Prompt 直接依赖完整 Session。
 */
public record PromptTaskState(
        String currentGoal,
        List<String> readFiles,
        List<String> modifiedFiles,
        String pendingActionSummary
) {

    public static PromptTaskState empty() {
        return new PromptTaskState(null, List.of(), List.of(), null);
    }
}
