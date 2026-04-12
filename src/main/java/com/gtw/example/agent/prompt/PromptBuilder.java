package com.gtw.example.agent.prompt;

import com.gtw.example.agent.prompt.section.DynamicContextPromptSection;
import com.gtw.example.agent.prompt.section.IdentityPromptSection;
import com.gtw.example.agent.prompt.section.PromptSection;
import com.gtw.example.agent.prompt.section.SafetyPromptSection;
import com.gtw.example.agent.prompt.section.ToolsPromptSection;
import com.gtw.example.agent.prompt.section.WorkflowPromptSection;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 统一拼装 system prompt，并显式保留静态段与动态段边界。
 */
@Component
public class PromptBuilder {

    private final List<PromptSection> staticSections;
    private final List<PromptSection> dynamicSections;

    public PromptBuilder(
            IdentityPromptSection identityPromptSection,
            WorkflowPromptSection workflowPromptSection,
            ToolsPromptSection toolsPromptSection,
            SafetyPromptSection safetyPromptSection,
            DynamicContextPromptSection dynamicContextPromptSection
    ) {
        this.staticSections = List.of(
                identityPromptSection,
                workflowPromptSection,
                toolsPromptSection,
                safetyPromptSection
        );
        this.dynamicSections = List.of(dynamicContextPromptSection);
    }

    /**
     * Prompt 不是一整块硬编码文本,而是可组合的 Section 系统
     * @param context
     * @return
     */
    public String buildSystemPrompt(PromptContext context) {
        return """
                %s

                === Dynamic Context Boundary ===

                %s
                """.formatted(render(staticSections, context), render(dynamicSections, context)).trim();
    }

    private String render(List<PromptSection> sections, PromptContext context) {
        return sections.stream()
                .map(section -> "## " + section.name() + "\n" + section.render(context).trim())
                .collect(Collectors.joining("\n\n"));
    }
}
