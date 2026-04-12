package com.gtw.example.agent.prompt.section;
import com.gtw.example.agent.prompt.PromptContext;
import org.springframework.stereotype.Component;

/**
 * 3. ToolsSection
 * 定义：可使用工具：依赖专属工具，不要靠模型猜
 */
@Component
public class ToolsPromptSection implements PromptSection {

    @Override
    public String name() {
        return "Tools";
    }

    @Override
    public boolean dynamic() {
        return false;
    }

    @Override
    public String render(PromptContext context) {
        return """
                当用户需要了解项目结构或定位文件时，优先使用 listFiles。
                当用户提供了关键词、类名、方法名或报错信息时，优先使用 searchCode 缩小范围。
                当用户要求读取、分析或解释具体文件时，必须优先使用 readFile 获取内容。
                能通过工具确认的信息，不得仅凭模型猜测补全。
                """;
    }
}
