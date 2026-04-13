package com.gtw.example.agent.chat.tool;

import com.gtw.example.agent.tool.EditFileTool;
import com.gtw.example.agent.tool.ListFilesTool;
import com.gtw.example.agent.tool.ReadFileTool;
import com.gtw.example.agent.tool.SearchCodeTool;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.agent.tool.ToolSpecifications;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 只管工具注册信息和工具实例集合
 */
@Component
public class ToolRegistry {

    private final ReadFileTool readFileTool;
    private final ListFilesTool listFilesTool;
    private final SearchCodeTool searchCodeTool;
    private final EditFileTool editFileTool;
    private final List<ToolSpecification> toolSpecifications;

    public ToolRegistry(
            ReadFileTool readFileTool,
            ListFilesTool listFilesTool,
            SearchCodeTool searchCodeTool,
            EditFileTool editFileTool
    ) {
        this.readFileTool = readFileTool;
        this.listFilesTool = listFilesTool;
        this.searchCodeTool = searchCodeTool;
        this.editFileTool = editFileTool;
        this.toolSpecifications = new ArrayList<ToolSpecification>();
        this.toolSpecifications.addAll(ToolSpecifications.toolSpecificationsFrom(readFileTool));
        this.toolSpecifications.addAll(ToolSpecifications.toolSpecificationsFrom(listFilesTool));
        this.toolSpecifications.addAll(ToolSpecifications.toolSpecificationsFrom(searchCodeTool));
        this.toolSpecifications.addAll(ToolSpecifications.toolSpecificationsFrom(editFileTool));
    }

    /**
     * 提供给 runtime 暴露给模型的工具规格
     */
    public List<ToolSpecification> toolSpecifications() {
        return toolSpecifications;
    }

    /**
     * 提供给 executor 持有真实工具实例
     */
    public ReadFileTool readFileTool() {
        return readFileTool;
    }

    public ListFilesTool listFilesTool() {
        return listFilesTool;
    }

    public SearchCodeTool searchCodeTool() {
        return searchCodeTool;
    }

    public EditFileTool editFileTool() {
        return editFileTool;
    }
}
