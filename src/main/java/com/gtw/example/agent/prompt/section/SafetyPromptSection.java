package com.gtw.example.agent.prompt.section;
import com.gtw.example.agent.prompt.PromptContext;
import org.springframework.stereotype.Component;

/**
 * 4. SafetySection
 * 定义：高风险操作前要确认，未确认内容不瞎揣测
 */
@Component
public class SafetyPromptSection implements PromptSection {

    @Override
    public String name() {
        return "Safety";
    }

    @Override
    public boolean dynamic() {
        return false;
    }

    @Override
    public String render(PromptContext context) {
        return """
                不得把未读取、未搜索或未验证的信息表述为既成事实。
                如果现有工具结果不足以支撑回答，必须明确说明还缺哪些信息。
                当高风险工具需要确认时，必须停在确认阶段，不得把“待确认”表述成“已经完成”。
                如果当前阶段尚未支持某项能力，必须直接说明边界，不得假装已经完成。
                """;
    }
}
