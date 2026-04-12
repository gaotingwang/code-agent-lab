package com.gtw.example.agent.prompt.section;

import com.gtw.example.agent.prompt.PromptContext;

/**
 * Prompt 的最小组合单元。
 */
public interface PromptSection {

    String name();

    boolean dynamic();

    /**
     * 提示词应该是 SOP 标准操作流程
     * 不是告诉模型“你是什么”，而是告诉模型“你遇到一种情况时，应该按什么步骤做”
     * “操作协议”就是把这些步骤写成明确、可执行、可约束的规则
     *
     * 简单判断标准来看一段 Prompt 是不是“操作协议”：
     * 1. 有没有触发条件 例如： 当用户要求读取具体文件时
     * 2. 有没有动作要求 例如： 必须先调用 readFile
     * 3. 有没有禁止项 例如： 不得凭空假设文件内容
     * 4. 有没有结果约束 例如： 如果证据不足，要明确说明缺什么信息
     *
     * “怎么把内容写成操作协议”，最实用的方法是把每句话改写成下面这几种句式：
     * • 当……时，优先……
     * • 当……时，必须……
     * • 如果……不足，就……
     * • 不得……
     * • 只有在……之后，才能……
     */
    String render(PromptContext context);
}
