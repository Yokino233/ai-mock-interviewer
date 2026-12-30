# 从作答到报告

## 运行架构

```mermaid
flowchart LR
  A[浏览器 / Electron] -->|REST| N[Nginx]
  A -->|PCM 音频| N
  N -->|HTTP / WebSocket| B[Spring Boot]
  B --> I[面试编排]
  B --> F[报告服务]
  B --> V[语音识别与播报]
  I --> K[本地知识库]
  I --> G[会话租约与响应回执]
  F --> G
  G --> D[(MySQL)]
  F --> D
  F -.缓存可选.-> R[(Redis)]
  I -.限流.-> R
  K --> L[DashScope]
  V --> L
  F --> L
  I --> L
```

本地离线演示版将 Vue 和 API 打在同一个 JAR 中，使用内存数据库。容器版经 Nginx 转发，使用 MySQL。Redis 不可用时转为单进程计数，报告从数据库读取。

## 面试状态

```mermaid
stateDiagram-v2
  [*] --> RESUME: 提供简历
  [*] --> MAIN: 直接开始
  RESUME --> FOLLOW_UP: 需要追问
  RESUME --> MAIN: 转入岗位题
  MAIN --> FOLLOW_UP: 本题尚未追问
  FOLLOW_UP --> MAIN: 有下一道题
  MAIN --> MAIN: 跳过追问并切题
  MAIN --> COMPLETED: 题目用尽
  FOLLOW_UP --> COMPLETED: 完成最后一次追问
  COMPLETED --> [*]
```

主动结束也能触发评分。turnIndex 标识真实轮次，主问题和它的追问可以显示相同的题号，不能用界面的题号判定重复。

## 同一轮回答并发重试

```mermaid
sequenceDiagram
  participant U as 客户端
  participant A as 面试服务
  participant D as MySQL
  participant R as 限流器
  participant M as 模型
  U->>A: 会话、轮次、回答
  A->>D: 检查归属并查回执
  alt 已成功
    A-->>U: 相同指纹重放原结果，内容不同返回 409
  else 未完成
    A->>D: 短事务争取会话租约
    Note over A,D: 未获取执行权的请求等待后重查
    A->>D: 再查回执，核对当前轮次
    A->>R: 检查用户时间窗口
    alt 超出窗口
      A->>D: 释放本次租约
      A-->>U: 429 和 Retry-After
    else 放行
      A->>M: 检索并生成追问
      M-->>A: 返回结果
      A->>D: 短事务核对令牌、写入回答和回执并释放租约
      A-->>U: 首次结果
    end
  end
```

等待模型期间不会占住数据库写事务。如果外部服务成功后本机在结果提交前退出，下一次重试仍可能再次调用模型。租约处理的是业务并发和过期接管，无法提供第三方严格一次计费保证。

## 如何选择考点

```mermaid
flowchart TD
  A[岗位题库和 Markdown 文档] --> B[保留短章节，按二级标题切片]
  B --> C[按岗位划分的 83 个片段]
  Q[当前问题和回答] --> T[英文术语与中文二元组]
  Q --> V[查询向量]
  C --> T
  C --> E[按模型名与文本摘要缓存片段向量]
  E --> S[计算余弦相似度]
  V --> S
  S --> H[0.65 向量 + 0.35 词法]
  T --> H
  T -->|向量不可用| P[仅用词法排序]
  H --> Z[在命中片段中选取相关摘要]
  P --> Z
  Z --> O[追问与评分]
```

[逐题看检索效果](../rag-eval/README.md) · [复核并发重试](../idempotency/README.md) · [复核缓存与限流](README.md)
