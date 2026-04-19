package com.gtw.example.agent.chat.model;

import java.util.List;

/**
 * 返回给接口层的任务状态只读快照。
 */
public record AgentTaskStateSnapshot(
        String currentGoal,
        List<String> readFiles,
        List<String> modifiedFiles,
        String pendingActionSummary
) {

    public static AgentTaskStateSnapshot from(AgentTaskState taskState) {
        if (taskState == null) {
            return null;
        }
        return new AgentTaskStateSnapshot(
                taskState.currentGoal(),
                List.copyOf(taskState.readFiles()),
                List.copyOf(taskState.modifiedFiles()),
                taskState.pendingActionSummary()
        );
    }
}
