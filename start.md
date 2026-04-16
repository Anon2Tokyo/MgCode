读取E:\soyo-github\cc-mini E:\soyo-github\cc-mini 仓库，用java重写其核心模块，
技术栈：

语言: Java 17+
构建工具: Maven
AI 框架: LangChain4j
MCP 支持: Model Context Protocol 客户端
UI 框架: JLine + 自定义 ANSI 终端 UI
配置管理: YAML + Jackson
命令行: Picocli
工具调用: LangChain Tools 集成
JSON 处理: gson
协议通信: STDIO + 进程间通信
以及 Lombok，什么的
。
且遵循java代码编写规范，代码模块化，清晰
每完成一个小模块就提交代码到，Git commit也要规范

如何重构：

是把长任务拆成 Initializer Agent 和 Coding Agent 两个角色协作，这种模式最适合代码生成、应用搭建、重构迁移这类单个 session 做不完、但又能拆成一批可验证子任务的工作。
Initializer Agent 只在第一轮运行一次，负责生成 `feature-list.json`、`init.sh`、初始 git commit 和 `claude-progress.txt`，先把任务变成可持久化的外部状态，
后面的多个 session 由 Coding Agent 循环执行，每次从 `claude-progress.txt` 和 `git log` 恢复现场，定位当前任务，实现一个功能，跑测试，更新 `passes` 字段，提交代码后退出，这样即使中途崩溃，也能直接从文件系统里的状态继续，而不是从头再来。

