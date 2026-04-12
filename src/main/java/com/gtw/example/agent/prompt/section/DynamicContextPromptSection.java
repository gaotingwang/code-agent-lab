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

    @Override
    public String render(PromptContext context) {
        return """
                当前项目路径为: %s
                当前会话 ID 为: %s
                当前用户任务为: %s
                """.formatted(
                context.workingDirectory(),
                context.sessionId(),
                context.userMessage()
        );
    }
}
