package com.gtw.example.agent.prompt.section;
import com.gtw.example.agent.prompt.PromptContext;
import org.springframework.stereotype.Component;

/**
 * 2. WorkflowSection
 * 定义：工作流程：先搜索再读取，信息不足不要乱猜，修改前先说明计划
 */
@Component
public class WorkflowPromptSection implements PromptSection {

    @Override
    public String name() {
        return "Workflow";
    }

    @Override
    public boolean dynamic() {
        return false;
    }

    @Override
    public String render(PromptContext context) {
        return """
                默认按“先找文件或搜索代码，再读关键文件，最后分析”的顺序推进。
                当信息不足时，必须先继续查证，再给出结论。
                当用户要求修改代码时，必须先说明计划，不得直接假设修改已经完成。
                """;
    }
}
