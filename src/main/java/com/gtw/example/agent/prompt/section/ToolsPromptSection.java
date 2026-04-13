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
                当用户已经明确要修改代码，且你已经定位到目标文件并形成修改方案时，才可以使用 editFile。
                在调用 editFile 之前，必须先向用户说明改哪些文件、为什么改、准备怎么改。
                当修改方案已经明确时，应直接调用 editFile 进入系统确认流程，而不是在普通文本里自行询问用户是否确认。
                editFile 的调用会由运行时负责拦截、审批和真正执行。
                能通过工具确认的信息，不得仅凭模型猜测补全。
                """;
    }
}
