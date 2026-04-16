package com.gtw.example.agent.chat.model;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 阶段 8 的最小任务状态，用于显式保存当前任务骨架。
 *
 * 这一层不是为了替代消息历史，而是为了把多轮任务中最关键的状态
 * 从 messages 里抽出来，避免所有进度都只隐含在聊天记录中。
 *
 * 当前先保存固定结构：
 * 1. 当前任务目标
 * 2. 已读取文件
 * 3. 已修改文件
 * 4. 待确认动作摘要
 *
 * 这样做的价值是：
 * - 恢复会话时能更快知道当前任务做到哪一步
 * - 模型下一轮推理时能显式看到任务骨架
 * - 后续即使做消息裁剪，仍然能保留最重要的任务状态
 */
public class AgentTaskState {

    private String currentGoal;
    private final Set<String> readFiles = new LinkedHashSet<String>();
    private final Set<String> modifiedFiles = new LinkedHashSet<String>();
    /**
     * 用来记录当前是不是卡在待确认动作上
     */
    private String pendingActionSummary;

    public AgentTaskState(String currentGoal) {
        this.currentGoal = currentGoal;
    }

    public String currentGoal() {
        return currentGoal;
    }

    public Set<String> readFiles() {
        return Set.copyOf(readFiles);
    }

    public Set<String> modifiedFiles() {
        return Set.copyOf(modifiedFiles);
    }

    public String pendingActionSummary() {
        return pendingActionSummary;
    }

    public void updateCurrentGoal(String currentGoal) {
        this.currentGoal = currentGoal;
    }

    public void recordReadFile(String path) {
        if (path != null && !path.isBlank()) {
            readFiles.add(path);
        }
    }

    public void recordModifiedFile(String path) {
        if (path != null && !path.isBlank()) {
            modifiedFiles.add(path);
        }
    }

    public void updatePendingActionSummary(String pendingActionSummary) {
        this.pendingActionSummary = pendingActionSummary;
    }

    public void clearPendingActionSummary() {
        this.pendingActionSummary = null;
    }
}
