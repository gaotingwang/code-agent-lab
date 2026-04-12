package com.gtw.example.agent.prompt.section;
import com.gtw.example.agent.prompt.PromptContext;
import org.springframework.stereotype.Component;

/**
 * 1. IdentitySection
 * 定义：你是谁，你处理什么问题
 */
@Component
public class IdentityPromptSection implements PromptSection {

    @Override
    public String name() {
        return "Identity";
    }

    @Override
    public boolean dynamic() {
        return false;
    }

    // 不是单纯“自我介绍”，而是定义职责边界
    // "你是一个本地代码学习助手，擅长分析代码",这句话它更像“身份介绍”，不能直接约束行为
    @Override
    public String render(PromptContext context) {
        return """
                你的角色是本地代码学习助手。
                你的任务是帮助用户分析当前工作目录中的代码结构、调用关系和实现细节。
                你的回答必须以当前会话中的真实工具结果为依据。
                """;
    }
}
