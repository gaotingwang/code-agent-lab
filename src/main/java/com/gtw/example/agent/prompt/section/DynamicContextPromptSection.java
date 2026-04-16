package com.gtw.example.agent.prompt.section;
import com.gtw.example.agent.prompt.PromptContext;
import org.springframework.stereotype.Component;

/**
 * 5. DynamicContextSection
 * 动态内容单独拆出，是为了以后控制动态内容膨胀
 */
@Component
public class DynamicContextPromptSection implements PromptSection {

    @Override
    public String name() {
        return "Dynamic Context";
    }

    @Override
    public boolean dynamic() {
        return true;
    }

    /**
     * 把会话中的任务状态显式注入到动态上下文里，
     * 让模型在下一轮推理时，不只依赖历史消息自己归纳状态。
     *
     * 这一层重点暴露的是任务骨架：
     * - 当前任务目标
     * - 已读取文件
     * - 已修改文件
     * - 待确认动作
     *
     * 这些信息虽然可能都能从历史messages里“推出来”，但不一定是集中、稳定、低成本地拿到。
     * `taskState` 的存在，是为了让 Agent 在多轮执行里,更稳定地知道当前目标、更便宜地拿到关键状态、更容易恢复到正确上下文
     */
    @Override
    public String render(PromptContext context) {
        PromptTaskStateView taskStateView = new PromptTaskStateView(context);
        return """
                当前项目路径为: %s
                当前会话 ID 为: %s
                当前用户任务为: %s
                当前任务目标为: %s
                已读取文件: %s
                已修改文件: %s
                待确认动作: %s
                """.formatted(
                context.workingDirectory(),
                context.sessionId(),
                context.userMessage(),
                taskStateView.currentGoal(),
                taskStateView.readFiles(),
                taskStateView.modifiedFiles(),
                taskStateView.pendingActionSummary()
        );
    }

    private record PromptTaskStateView(
            String currentGoal,
            String readFiles,
            String modifiedFiles,
            String pendingActionSummary
    ) {

        private PromptTaskStateView(PromptContext context) {
            this(
                    normalizeText(context.taskState().currentGoal()),
                    normalizeList(context.taskState().readFiles()),
                    normalizeList(context.taskState().modifiedFiles()),
                    normalizeText(context.taskState().pendingActionSummary())
            );
        }

        private static String normalizeText(String value) {
            return value == null || value.isBlank() ? "暂无" : value;
        }

        private static String normalizeList(java.util.List<String> values) {
            if (values == null || values.isEmpty()) {
                return "暂无";
            }
            return String.join(", ", values);
        }
    }
}
