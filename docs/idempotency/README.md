# 智面接口幂等与并发验证

2026-12-30 本机验证。使用 Java 17、Spring Boot 3、随机端口的真实 HTTP 服务、JWT 和独立的 MySQL 8.0.28 实例。未接入线上业务数据库。测试端通过屏障同时放行 32 个 HTTP 客户端任务，调用的是控制器、业务服务、JPA 和数据库。并发数指同时启动的任务数，不是每秒请求量。

## 对照结果

每轮新建一个会话。第一批请求向同一轮提交相同内容，第二批请求访问同一个会话的报告，16 个 POST finish 和 16 个 GET reports 混合发起。每一批都等全部请求结束后再统计。可在[逐轮记录](measurements.txt)查看计数。

| 每轮指标 | 旧版，3 轮 | 新版，3 轮 | 新版真实模型，1 轮 |
|---|---:|---:|---:|
| 作答 HTTP 200 | 32 | 32 | 32 |
| 生成下一轮记录 | 32 | 1 | 1 |
| 提交时查询向量调用 | 32 | 1 | 1 |
| 追问调用 | 32 | 1 | 1 |
| 报告 HTTP 200 | 32 | 32 | 32 |
| 最终报告记录 | 1 | 1 | 1 |
| 评分调用 | 32 | 1 | 1 |

旧版和新版对照使用相同的计数替身，聊天和评分模拟 200 ms 耗时，向量接口返回空值以走词法回退。旧版三个回合均出现了不同的重复响应；报告表虽有主键，评分已经重复发生，部分写入冲突被旧代码捕获。

独立的真实模型测试先离线开场，预热过的知识库包含 83 条向量。使用合成技术回答和内置题库，经过 DashScope 的 text-embedding-v3、qwen-plus、qwen-max。计数记录在应用模型服务入口，分别要求计数为 1、结果非空、没有回退、所有重复响应内容一致。保护条件在第二次同类调用前使测试失败。供应商计费、SDK 内部网络重试、冷启动文档向量计算不在指标范围内。没有用真实模型重放旧版 32 次请求。

## 请求约定

- 开场 POST /api/interviews/start 支持 Idempotency-Key 请求头。相同账号、相同键、相同请求返回首次开场结果。新开场使用新键。为兼容未带键的调用，每次无键启动都视为新会话。
- 作答 POST /api/interviews/{sessionId}/answer 必须回传上个响应中的 turnIndex。追问也会增加轮次号，勿使用界面显示的第几道主问题。请求体示例为 `{"turnIndex":1,"answerText":"示例回答","answerMode":"TEXT","audioDurationMs":0,"wordTokens":[]}`。相同轮次和规范化负载重试会重放首次响应。相同轮次不同内容、未来轮次、无法重放的过期请求返回 409。缺失轮次返回 400。语音模式、时长及分词时间戳属于请求的一部分。不同轮次允许回答相同文本。
- 获取参考答案 GET /api/interviews/{sessionId}/demo-answer 可携带 turnIndex。前端已传入，按轮次复用结果。旧调用省略时按服务器当前轮次处理。
- POST /api/interviews/{sessionId}/finish 和 GET /api/reports/{sessionId} 先校验归属，再共用已持久化的报告。保留旧版未生成时自动结算的行为。若作答与结束重叠，操作按拿到会话租约的先后执行。已结束的会话拒绝新的回答，先前成功的响应仍可重放。

## 并发控制与限制

1. 按会话协调写入，开场按用户和开场键隔离。进程内等待者只共享完成通知，每个请求分别校验权限和指纹。不同会话可同时调用模型。
2. 在短事务里取得 interview_lease，调用模型时不持有数据库事务。成功后在同一事务里校验并释放持有者令牌、写入回答与下一轮或评分报告、保存需重放的 interview_receipt。报告直接使用 interview_report，无需重复存储。失败回滚并释放租约。
3. 等待者最多等待约 35 秒，超时返回 409，可用原始参数重试。租约 300 秒，过期允许接管，旧令牌无法覆盖新结果。无自动续期。若外部调用已产生费用但进程在提交结果前退出，或一次调用超过租约后被接管，仍可能重新请求模型。模型评分 JSON 无效时，既有一次解析重试策略也仍然生效。不能宣称跨故障的外部调用严格一次。
4. 现有开发配置 ddl-auto=update 会创建两个新表。生产若使用手工迁移，应先准备相应表，滚动更新时不要混用旧写入逻辑。回答接口需要配套升级 Vue 客户端及已打包的桌面端，旧客户端的回答负载缺少 turnIndex。历史会话没有回执时无法复原旧响应。回执保留原响应供重放，后续应按会话数据保留周期清理。
5. MySQL 下共 9 项测试通过。还覆盖不同内容竞争、完成后重试、不同账号隔离、模型失败后重试、跨会话并行、答题与结束竞争、开场和示例答案重放、两个独立协调器共享数据库及过期持有者被拒。两个协调器在同一个测试进程内，不等同于真实多节点部署演练。

## 复现

- 测试代码见 [InterviewConcurrencyTest.java](../../backend/src/test/java/com/softlab/interviewer/InterviewConcurrencyTest.java)，协调逻辑见 [InterviewOperations.java](../../backend/src/main/java/com/softlab/interviewer/service/idempotency/InterviewOperations.java)。
- 在 backend 下运行 `mvn test`，默认并发用例使用本地 H2 和计数替身。可加 `-Dprobe.workers=32 -Dprobe.rounds=3`。本机 Windows 使用启动参数 -javaagent 加载已安装的 Byte Buddy 1.14.19 测试代理，避免测试 JVM 动态附加失败。
- 独立 MySQL 测试在 Windows 下运行 `python tools/run_mysql.py`。配置 MVN_LAB 为 mvn.cmd 路径，MYSQL_HOME_LAB 为 MySQL 安装根目录，确保 Maven 依赖在本机缓存中。脚本仅在临时目录初始化新实例，绑定本机随机端口并在完成后关闭。
- 仅当已有向量缓存、配置 DASHSCOPE_API_KEY 且允许真实用量时，使用 `python tools/run_mysql.py --live`。角色题目会随机选择，不保证生成的文字完全一致。核对每轮的调用次数、HTTP 返回值和数据库行数。
