# 智面 · AI 模拟面试

用一次面试回答，观察系统如何选择追问、检索考点、生成反馈，并在网络重试时避免重复评分。支持 Java 后端、Web 前端和 Python 算法三个方向。

**[64 秒界面导览](docs/operations/demo.mp4)　[下载 MP4](https://github.com/Yokino233/ai-mock-interviewer/raw/refs/heads/main/docs/operations/demo.mp4)　[快速启动](#快速启动)　[系统架构和时序图](docs/operations/design.md)　[并发验证](docs/idempotency/README.md)　[检索评测](docs/rag-eval/README.md)**

![智面面试间，左侧为问答和考点，右侧为语音或文字输入](docs/screenshots/interview-room.png)

## 三个可以复现的问题

| 问题 | 实现与结果 | 复核入口 |
|---|---|---|
| 同一轮回答连点提交，能否只生成一道追问？ | 按会话和轮次识别重试，数据库租约协调写入，回执随回答提交。两批各 32 个并发请求分别只触发一次追问、一次评分。 | [逐轮计数](docs/idempotency/measurements.txt) |
| 明明检索到了正确文档，为什么摘要里找不到考点？ | 按二级标题切分文档，在命中章节内按查询词选取摘要。36 道自建题的混合检索 Top-3 摘要关键词命中数从 21 提高到 33。 | [评测方法与失败例](docs/rag-eval/README.md) |
| 不同请求同时进入，如何控制模型用量？ | 每个用户使用 Redis 滑动窗口。测试窗口设为 4 秒 5 次，32 个并发新请求中放行 5 个，另外 27 个返回 429。 | [限流、缓存与压测](docs/operations/README.md) |

这些数据来自本地实验。命中指标只检查摘要中的关键词，模型计数按应用服务入口统计。报告缓存默认关闭，可按部署环境启用。

## 快速启动

### 本机容器环境

Windows 安装 Docker Compose v2 后在项目根目录运行以下命令。首次启动生成本机配置，构建 Web 和后端镜像，启动 MySQL 与 Redis，等待健康检查，最后请求示例报告。仅在本机 8180 端口提供访问。

```powershell
./deploy/start.ps1
```

浏览器打开 [本地智面](http://127.0.0.1:8180)。不配置模型密钥也可以使用文字答题、词法检索与本地评分。容器环境只读取显式设置的 ZHIMIAN_DEMO_KEY。停止用 `docker compose --env-file deploy/.env down`。不要提交生成的环境文件。

### 单机离线演示

准备 JDK 17、Maven、Node 22 和 Python 3.10+。首次构建需下载依赖，默认输出到 backend/target/offline-demo。使用内存 H2 和本地题库，不带个人配置，进程结束后不保存作答。操作系统上没有 Docker 时也可用。

```powershell
cd frontend
npm ci
cd ..
python deploy/build-demo.py
cd backend/target/offline-demo
java -jar zhimian.jar
```

打开 [离线演示](http://127.0.0.1:8181)，选择演示登录。桌面客户端默认访问本机服务，已有手动设置优先。更新前后端时需同步新客户端的 turnIndex 字段。

## 从源码运行

使用 JDK 17、Maven、MySQL 8 和 Node.js 22。在环境变量中设置 `DB_USER`、`DB_PASSWORD`，为应用分配独立的数据库账号。可用 DB_HOST、DB_PORT 和 DB_NAME 覆盖连接参数。服务未设置 JWT_SECRET 时使用临时随机签名密钥，重启后原令牌失效。部署多个实例时，应通过密钥管理服务为各实例注入同一个高强度随机值。

按需设置 DASHSCOPE_API_KEY 和 DASHSCOPE_SPEECH_API_KEY。后者未设置时语音服务复用前者。本机配置可以写入 backend/application-local.yml。请勿提交密钥、个人简历或作答数据。演示登录使用共享账号，请只使用虚构内容。

在项目根目录分别打开两个终端。

```sh
mvn -f backend/pom.xml spring-boot:run
```

```sh
npm --prefix frontend ci
npm --prefix frontend run dev
```

后端默认监听 8080 端口。前端地址以 Vite 输出为准。桌面客户端构建前，先在 desktop 目录安装依赖。

## 参赛版本与后续改进

智面由四人团队在实训期间开发并参赛。团队分工涵盖核心面试流程与架构、题库与知识库、报告与成长可视化、语音特征与质量验证。参赛后的改进包括检索切片与摘要选择、并发幂等、用户限流和报告缓存实验。

| 模块 | 主要实现 |
| --- | --- |
| 面试与追问 | Java 17、Spring Boot 3、JPA 和 MySQL 8 管理面试轮次、资源归属与重试。 |
| 考点检索 | 将 45 道题和 38 个 Markdown 章节建立索引，结合词法与向量检索，回答时展示考点来源。 |
| 语音与评分 | WebSocket 传输语音，接入 Paraformer 与 CosyVoice。评估报告提供五维评分、逐题复盘和 PDF 导出。 |
| 界面与客户端 | Vue 3、TypeScript、ECharts 和 Electron 支持选岗、面试、报告与成长记录。 |

[参赛版功能测试记录](docs/03-测试报告与用例记录.md) 反映当时版本。当前版本的实验环境、命令、数据和限制分别见 [检索对照](docs/rag-eval/README.md)、[并发幂等](docs/idempotency/README.md) 与 [限流和报告缓存](docs/operations/README.md)。

| 选岗 | 评估报告 |
| --- | --- |
| ![选岗与配置](docs/screenshots/home-view.png) | ![评估报告](docs/screenshots/report-view.png) |
