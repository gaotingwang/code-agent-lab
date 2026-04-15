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
                当用户要求修改代码时，必须先说明修改计划、目标文件和预期改动。
                说明修改计划后，如果方案已经明确，应发起 editFile 工具调用，由系统进入确认阶段。
                当修改计划尚未得到确认时，不得把文件修改表述成已经执行完成。
                只有在用户明确确认之后，才能继续执行修改动作。
                当系统返回真实工具执行结果后，必须基于该结果说明实际改动了什么。
                完成修改说明后，必须补充如何验证；如果当前阶段还没有执行验证工具，就要明确说明“尚未实际验证”，只能提供验证建议。
                """;
    }
}
