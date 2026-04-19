# Code Agent Lab

一个基于 `Spring Boot + LangChain4j` 的 Agent 入门教学项目。

这个项目的目标不是一开始做复杂平台，而是用一个可控的本地代码 Agent 场景，把 Agent 开发的主链路真正走通：

- 模型接入
- Prompt 模块化
- Tool 调用
- Runtime 主循环控制器
- 权限与确认
- 确认后继续推理
- 最小会话记忆

如果把这份项目当成课程结果来看，它已经完成了单 Agent 入门主线，适合后续继续做进阶学习。

## 适合复习的文档

- 项目总览：当前文件
- 教学总结：[docs/COURSE_SUMMARY.md](docs/COURSE_SUMMARY.md)
- 阶段 8 验证脚本：[src/main/resources/test/最小会话记忆.http](src/main/resources/test/最小会话记忆.http)

## 这个项目学到了什么

### 1. Agent 不是一次模型调用

这里的 Agent 不是：

- 拼 prompt
- 调一次模型
- 返回答案

而是一个可循环的 Runtime：

1. 接收用户输入
2. 组织上下文
3. 调模型
4. 判断是否触发工具
5. 执行工具
6. 把工具结果回流模型
7. 继续推理直到收敛

核心代码在：

- [AgentRuntimeService.java](src/main/java/com/gtw/example/agent/chat/runtime/AgentRuntimeService.java)

### 2. Prompt 要模块化

Prompt 不是一整块字符串，而是由多个 section 组成：

- Identity
- Workflow
- Tools
- Safety
- Dynamic Context

核心代码在：

- [PromptBuilder.java](src/main/java/com/gtw/example/agent/prompt/PromptBuilder.java)
- [section](src/main/java/com/gtw/example/agent/prompt/section)

### 3. Tool 是一级抽象

这个项目当前支持：

- `listFiles`
- `searchCode`
- `readFile`
- `editFile`

对应代码：

- [ToolRegistry.java](src/main/java/com/gtw/example/agent/chat/tool/ToolRegistry.java)
- [ToolExecutor.java](src/main/java/com/gtw/example/agent/chat/tool/ToolExecutor.java)
- [tool](src/main/java/com/gtw/example/agent/tool)

### 4. 权限与确认是 Runtime 主链的一部分

高风险工具不会直接执行，而是进入待确认状态：

- Runtime 返回 `awaitingConfirmation`
- 生成 `confirmationId`
- 用户明确 `approved=true/false`
- 确认后恢复主循环继续推理

对应代码：

- [PermissionEvaluator.java](src/main/java/com/gtw/example/agent/permission/PermissionEvaluator.java)
- [PendingConfirmationStore.java](src/main/java/com/gtw/example/agent/chat/runtime/PendingConfirmationStore.java)
- [PendingConfirmation.java](src/main/java/com/gtw/example/agent/chat/model/PendingConfirmation.java)

### 5. editFile 当前是“整文件覆盖”模型

这不是 patch 工具，而是：

- 输入文件路径
- 输入修改后的完整文件内容
- 运行时在真正写入前做确认

为了避免灾难性误覆盖，项目已经加了最小防呆：

- 对已有 Java 文件，如果新内容异常短、明显不像完整源码，会拒绝写入

对应代码：

- [EditFileTool.java](src/main/java/com/gtw/example/agent/tool/EditFileTool.java)

### 6. 会话记忆已经有最小闭环

当前阶段 8 已完成最小会话记忆：

- 同一个 `sessionId` 下恢复同一个 `AgentSession`
- 会话里显式保存 `AgentTaskState`
- `taskState` 会重新注入动态 Prompt
- `taskState` 也能通过接口直接查询

关键状态包括：

- 当前任务目标
- 已读取文件
- 已修改文件
- 待确认动作摘要

对应代码：

- [AgentSessionStore.java](src/main/java/com/gtw/example/agent/chat/runtime/AgentSessionStore.java)
- [AgentSession.java](src/main/java/com/gtw/example/agent/chat/model/AgentSession.java)
- [AgentTaskState.java](src/main/java/com/gtw/example/agent/chat/model/AgentTaskState.java)
- [DynamicContextPromptSection.java](src/main/java/com/gtw/example/agent/prompt/section/DynamicContextPromptSection.java)

## 当前项目结构

### chat

- `chat.runtime`：Runtime 主循环、会话恢复、确认恢复
- `chat.service`：对外服务入口
- `chat.model`：运行时模型、会话状态、接口返回模型
- `chat.tool`：工具执行编排

### prompt

- Prompt 结构与 section 渲染

### tool

- 具体工具实现

### permission

- 权限判断与确认原因

### controller

- HTTP 接口层

### config

- 模型配置、日志监听、OpenAI-compatible 兼容层

## 推荐阅读顺序

如果过一段时间再回来看这个项目，建议不要一上来就从工具实现或 Prompt 文案开始看，而是按下面顺序理解。

### 第 1 步：先看主链路入口

建议先看：

- [ChatController.java](src/main/java/com/gtw/example/agent/controller/ChatController.java)
- [SimpleChatService.java](src/main/java/com/gtw/example/agent/chat/service/SimpleChatService.java)

这一层帮助重新建立最外层认识：

- 请求从哪里进来
- 聊天请求怎么进入 Runtime
- 会话状态查询接口怎么暴露

### 第 2 步：看 Runtime 主循环

建议重点看：

- [AgentRuntimeService.java](src/main/java/com/gtw/example/agent/chat/runtime/AgentRuntimeService.java)

这是整个项目最核心的类，建议重点理解：

- 新会话和旧会话怎么区分
- 主循环怎么调模型
- 工具调用怎么回流
- 确认点怎么暂停
- 确认后怎么恢复推理
- 会话状态什么时候保存

### 第 3 步：看会话状态模型

建议看：

- [AgentSession.java](src/main/java/com/gtw/example/agent/chat/model/AgentSession.java)
- [AgentTaskState.java](src/main/java/com/gtw/example/agent/chat/model/AgentTaskState.java)
- [AgentTaskStateSnapshot.java](src/main/java/com/gtw/example/agent/chat/model/AgentTaskStateSnapshot.java)
- [AgentSessionStore.java](src/main/java/com/gtw/example/agent/chat/runtime/AgentSessionStore.java)
- [PendingConfirmation.java](src/main/java/com/gtw/example/agent/chat/model/PendingConfirmation.java)
- [PendingConfirmationStore.java](src/main/java/com/gtw/example/agent/chat/runtime/PendingConfirmationStore.java)

这一层主要理解：

- messages 和 taskState 为什么要分层
- 当前任务状态都记录了什么
- 待确认动作为什么既要有 store，又要进 taskState

### 第 4 步：看 Prompt 系统

建议看：

- [PromptBuilder.java](src/main/java/com/gtw/example/agent/prompt/PromptBuilder.java)
- [PromptContext.java](src/main/java/com/gtw/example/agent/prompt/PromptContext.java)
- [PromptTaskState.java](src/main/java/com/gtw/example/agent/prompt/PromptTaskState.java)
- [DynamicContextPromptSection.java](src/main/java/com/gtw/example/agent/prompt/section/DynamicContextPromptSection.java)
- 其余 section：[`Identity`、`Workflow`、`Tools`、`Safety`](src/main/java/com/gtw/example/agent/prompt/section)

这一层主要理解：

- Prompt 为什么要模块化
- 动态上下文是怎么把会话状态重新喂回模型的
- 为什么 taskState 不是替代 messages，而是补充任务骨架

### 第 5 步：看 Tool 执行体系

建议看：

- [ToolRegistry.java](src/main/java/com/gtw/example/agent/chat/tool/ToolRegistry.java)
- [ToolExecutor.java](src/main/java/com/gtw/example/agent/chat/tool/ToolExecutor.java)
- [ReadFileTool.java](src/main/java/com/gtw/example/agent/tool/ReadFileTool.java)
- [SearchCodeTool.java](src/main/java/com/gtw/example/agent/tool/SearchCodeTool.java)
- [ListFilesTool.java](src/main/java/com/gtw/example/agent/tool/ListFilesTool.java)
- [EditFileTool.java](src/main/java/com/gtw/example/agent/tool/EditFileTool.java)

这一层主要理解：

- 工具怎么注册给模型
- 工具参数怎么解析
- 为什么 `editFile` 当前仍然是整文件覆盖模型
- 为什么要有最小防呆保护

### 第 6 步：看权限与确认

建议看：

- [PermissionEvaluator.java](src/main/java/com/gtw/example/agent/permission/PermissionEvaluator.java)
- [PermissionEvaluation.java](src/main/java/com/gtw/example/agent/permission/PermissionEvaluation.java)
- [PermissionReason.java](src/main/java/com/gtw/example/agent/permission/PermissionReason.java)

这一层主要理解：

- 高风险工具为什么不能直接执行
- 权限判断为什么必须放在 Runtime 主链里

### 第 7 步：最后看模型接入层

建议看：

- [AiModelConfig.java](src/main/java/com/gtw/example/agent/config/AiModelConfig.java)
- [AiProperties.java](src/main/java/com/gtw/example/agent/config/AiProperties.java)
- [ConsoleChatModelListener.java](src/main/java/com/gtw/example/agent/config/ConsoleChatModelListener.java)
- [MultiChoiceCompatibleChatModel.java](src/main/java/com/gtw/example/agent/config/MultiChoiceCompatibleChatModel.java)

这一层放最后看，是因为它更偏“模型接入与兼容性”，不是理解 Agent 主链的第一入口。

如果只是想复习 Agent 设计思想，看到这里就够了。
如果后面要继续做兼容层或 provider 适配，再重点回看这一层。

## 关键接口

### 聊天

`POST /api/chat`

支持：

- 普通聊天/Agent 推理
- 带 `sessionId` 的多轮续接
- 带 `confirmationId` 的确认/取消

### 查询会话状态

`GET /api/chat/session/{sessionId}`

可以直接查看当前 `taskState`。

## 如何运行

### 基础配置

参考 [application.yml](src/main/resources/application.yml)：

- `AI_BASE_URL`
- `AI_API_KEY`
- `AI_MODEL_NAME`
- `AI_WORKING_DIRECTORY`

### 启动后验证

推荐直接用：

- [src/main/resources/test/最小会话记忆.http](src/main/resources/test/最小会话记忆.http)

它覆盖了：

- 多轮续接
- 待确认动作
- 确认后恢复
- 单独查询会话状态

## 特殊说明

### OpenAI-compatible provider 兼容层

项目里保留了一个兼容层：

- [MultiChoiceCompatibleChatModel.java](src/main/java/com/gtw/example/agent/config/MultiChoiceCompatibleChatModel.java)

它的背景是：

- 某些 OpenAI-compatible provider 会返回异常的多 `choices`
- 文本在 `choices[0]`
- `tool_calls` 在 `choices[1]`
- LangChain4j 当前版本仍然只取 `choices[0]`

所以这里做了一个薄兼容层，确保工具调用不会被丢失。

## 当前边界

这个项目现在仍然是入门教学版，不是生产级 Agent 框架。

当前明确还没做：

- 服务重启后的会话恢复
- 文件或数据库持久化
- 历史消息压缩
- 长期记忆
- patch 级别文件修改
- 命令执行工具
- 多 Agent 协作

## 后续进阶方向

如果继续在这个项目上深入，最自然的方向是：

1. 把 `AgentSessionStore` 从内存实现升级为文件或数据库实现
2. 给 `taskState` 增加更稳定的“关键文件角色摘要”
3. 增加 `RunCommand` 和验证链路
4. 把 `editFile` 从整文件覆盖升级为 patch 模式
5. 做消息压缩与上下文重建
6. 继续评估是否引入更长期的记忆机制

## 一句话总结

这个项目已经完成了 Agent 入门主线：

> 从“模型会聊天”，走到了“模型能调工具、能确认高风险动作、能恢复主循环、能进行最小会话续接”。
