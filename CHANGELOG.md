# Changelog

本文件记录 mini-netty 项目的所有改动，按分支组织。

## 格式说明

每个步骤记录包含：
- **分支名**: 对应的 Git 分支
- **改动内容**: 本步骤的具体改动
- **学习要点**: 本步骤的核心知识点

---

## [STEP-00] 项目初始化 (2026-11-19)

**分支**: `main`

**改动内容**:
- 初始化 Maven 工程脚手架（`mini-netty`，Java 17）。
- 引入 JUnit 5（`junit-jupiter`）依赖。
- 创建项目说明文档 `README.md` 与 `CHANGELOG.md`。

**学习要点**:
- Maven 工程结构与依赖管理
- JUnit 5 测试依赖的引入（`test` 作用域）

---

## [STEP-01] 简单 BIO 服务端 (2026-11-20)

**分支**: `simple-bio-server`

**改动内容**:
- 实现 `SimpleBioServer`：基于 `ServerSocket` 的单连接阻塞式服务端，提供 `start` / `startInBackground` / `stop` / `isRunning` / `getPort` 等生命周期 API。
- 配套单元测试 `SimpleBioServerTest`：覆盖启动停止、收发响应、客户端断开、单连接阻塞等场景。

**学习要点**:
- `ServerSocket.accept()` 的阻塞特性：没有新连接时线程挂起
- `Socket` 输入/输出流：用 `BufferedReader` + `PrintWriter` 按行读写
- BIO 单连接模型的缺陷：处理一个连接期间无法 `accept()` 下一个连接，引出后续多线程模型
- 关闭 `ServerSocket` 会让阻塞在 `accept()` 的线程抛出 `SocketException`
- 用 `CountDownLatch` 等待后台线程完成端口绑定，替代忙等轮询