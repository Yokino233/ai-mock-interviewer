# 智面 · AI 模拟面试

面向计算机相关专业学生的多模态 AI 模拟面试与能力提升软件（2026 软服实验室新生实训项目）。

系统以全浅色 **「日系人文编辑杂志风」** 打造沉浸式面试体验，完整打通 **Java 后端 / Web 前端 / Python 算法** 三大岗位本地 RAG 混合检索、阿里云 **Paraformer 实时语音转写（ASR）**、**CosyVoice v2 真流式拟真语音播报（TTS）**、**DashScope 多轮动态追问与五维量化评估**、**语音副语言特征分析**、**MySQL 8 多用户隔离** 与 **Electron 便携桌面客户端**，并已正式部署至阿里云 ECS 生产环境。

---

## 一、提交材料路径索引（对应赛题第六章第 1–4 项）

| 序号 | 赛题要求材料 | 仓库内具体路径 | 说明 |
| :--- | :--- | :--- | :--- |
| **1** | 项目源代码 | [`backend/`](./backend/)、[`frontend/`](./frontend/)、[`desktop/`](./desktop/) | Spring Boot 3 后端 + Vue 3 前端 + Electron 桌面端外壳 |
| **2** | 本地知识库资料 | [`knowledge-base/`](./knowledge-base/) | 3 大岗位 45 道结构化题库 JSON、9 篇核心考点 Markdown、岗位评分权重与本地向量缓存（54 个 RAG 切片） |
| **3** | 工程开发过程文档及相关材料 | [`docs/`](./docs/) | 需求分析、系统设计、测试报告（含 10/10 自动化单测与 TC-01~12 实测）、开发日志、问题清单与答辩材料 |
| **4** | 项目 Git 远程仓库链接 | [github.com/Yokino233/ai-mock-interviewer](https://github.com/Yokino233/ai-mock-interviewer.git) | 按赛题要求使用 GitHub 托管，保留按天分批的提交记录、4 人专属分支与合并历史 |

### 团队成员与个人核心贡献

| 成员 | 角色定位 | 核心技术与团队组织贡献 |
| :--- | :--- | :--- |
| **郝迪** | **项目总负责人 · 总体架构师 · 核心全栈主程** | 主导立项架构、Day 1 冻结接口契约与 Git 分支隔离规范、每日任务拆解/Code Review 与全员分支合并回归；独立开发 Spring Boot 3 + MySQL 8 核心后端引擎（36 个核心类）、本地 RAG 混合检索、多轮动态追问状态机、JWT 防越权、Paraformer 实时 ASR + CosyVoice 真流式 TTS、面试间/登录/首页与全站「日系杂志风」视觉重构、Electron 便携 `.exe` 封装及答辩 PPT 统筹（Git 主分支个人核心提交 40+ 次） |
| **林煌** | 知识库与题库负责人 | 建设三大岗位 45 道结构化题库 JSON 与 9 篇核心考点 Markdown（54 个 RAG 切片）；开发 `QuestionBankView.vue` 题库浏览页；执笔 `01-需求分析文档.md` |
| **王冰斌** | 评估可视化与云端部署负责人 | 开发 `ReportView.vue` 五维雷达图/PDF 自动全展开导出与 `GrowthView.vue` 成长曲线；负责阿里云 ECS（Ubuntu 22.04 + MySQL 8 + Nginx 80 反代 + systemd）部署运维、6 场真机压测与 5 项越权探测；执笔 `02-系统设计文档.md` |
| **阮天怀** | 语音算法与质量保障负责人 | 实现纯 Java 确定性 `VoiceFeatureAnalyzer` 语音指标算法与 7 项边界单元测试；执笔 `03-测试报告与用例记录.md`（12 条用例 + 7 项 Bug 闭环）与 `04-团队开发日志与任务看板.md` |

---

## 二、核心功能与界面一览

- **多账号登录与数据隔离**：自签 HS256 JWT + PBKDF2 加盐密码，后端全接口强制校验 `session.userId` 归属防横向越权，MySQL 8 持久化个人面试与成长数据。
- **三大岗位差异化题库与本地 RAG**：支持 Java 后端 / Web 前端 / Python 算法 45 道题 + 54 个 RAG 考点切片，采用中文二元组词法 + DashScope `text-embedding-v3` 向量混合检索，所有提问与复盘均支持**命中考点溯源**；支持粘贴简历生成**定向简历深挖开场题**。
- **全双工实时语音交互**：前端 Web Audio 采集 16kHz PCM → 后端 WebSocket 代理 `paraformer-realtime-v2` 实时转写并回传词级时间戳；AI 面试官采用 `cosyvoice-v2` **真流式边合成边播报**（`GET /api/tts/stream`，首字延迟 < 1s，4 种真人音色自由切换）。
- **语音副语言特征分析 + 五维量化报告**：纯 Java 确定性算法统计语速（字/分）、最长停顿（ms）、长停顿次数与防重叠口头禅词频；结合 `qwen-max` 按岗位权重输出五维雷达图、核心优势/待改进点、逐题复盘与**一键导出 PDF（自动展开全部折叠项）**。
- **独立便携桌面客户端（Electron）**：内置 `127.0.0.1` 安全上下文静态服务并自动放行麦克风权限，打包为免安装单文件 `智面AI模拟面试-1.0.0-win-x64.exe`，默认直连阿里云 ECS 后端，并支持顶栏一键切换本机调试地址。

### 系统真实运行截图

| 登录与多用户认证 | 首页选岗与简历定向配置 |
| :---: | :---: |
| ![登录页](docs/screenshots/login-view.png) | ![首页选岗](docs/screenshots/home-view.png) |

| 模拟面试间（实时语音 + 动态追问 + RAG 溯源） | 多维度评估报告（五维雷达图 + 语音特征） |
| :---: | :---: |
| ![模拟面试间](docs/screenshots/interview-room.png) | ![评估报告](docs/screenshots/report-view.png) |

| 报告一键导出 PDF（自动展开全量复盘） | 历史成长趋势曲线（多岗位筛选） |
| :---: | :---: |
| ![报告导出 PDF](docs/screenshots/report-print.png) | ![成长曲线](docs/screenshots/growth-view.png) |

| 岗位题库与核心考点浏览页 |
| :---: |
| ![岗位题库浏览页](docs/screenshots/qbank-view.png) |

---

## 三、核心技术栈与生产架构

| 层级 | 技术选型 | 核心职责 |
| :--- | :--- | :--- |
| **前端 & 桌面端** | Vue 3 + TypeScript + Vite + Element Plus + ECharts + Electron 33 | 日系人文编辑杂志风 UI、Web Audio 16kHz PCM 采样、流式音频播放、本地安全上下文托管与 Windows 便携 `.exe` 打包 |
| **后端引擎** | Java 17 + Spring Boot 3.3.6 + Spring Data JPA + Spring WebSocket | 面试状态机、动态追问引擎、本地 RAG 混合检索、语音特征分析器、JWT 鉴权拦截与防越权校验 |
| **AI 与语音模型** | 阿里云百炼 `qwen-plus` / `qwen-max` / `text-embedding-v3` / `paraformer-realtime-v2` / `cosyvoice-v2` | 实时追问、五维结构化评估、语义向量检索、实时语音识别与流式真人语音合成（支持语音独立 Key 隔离） |
| **数据与部署** | MySQL 8 + Nginx + systemd（阿里云 ECS Ubuntu 22.04） | 业务数据持久化；Nginx 80 端口反代 `/api/**` 与 `/ws/asr`（流式 TTS 关闭 `proxy_buffering`）；systemd 守护常驻与开机自启 |

---

## 四、项目目录结构

```text
ai-mock-interviewer/
├── README.md                     # 项目说明、截图展示与材料路径索引
├── backend/                      # [材料1] Spring Boot 3 后端源码（含 10 项 JUnit 自动化测试）
├── frontend/                     # [材料1] Vue 3 + Vite + TypeScript 前端源码
├── desktop/                      # [材料1] Electron 桌面客户端外壳与便携打包配置
├── knowledge-base/               # [材料2] 本地知识库资料（45 题 JSON + 9 篇考点 MD + 向量缓存）
│   ├── java-backend/
│   ├── web-frontend/
│   ├── python-algorithm/
│   ├── rubrics.json
│   └── vector-index/
└── docs/                         # [材料3] 工程开发过程文档、真机截图与答辩材料
    ├── 00-队友分工与接口契约.md
    ├── 01-需求分析文档.md
    ├── 02-系统设计文档.md
    ├── 03-测试报告与用例记录.md
    ├── 04-团队开发日志与任务看板.md
    ├── 05-问题清单与修复建议.md
    ├── screenshots/              # 7 张全流程真机界面截图
    └── presentation/             # 答辩分工大纲与成员个人陈述稿
```

---

## 五、运行与部署方法

### 方式一：直接使用便携桌面端（推荐 · 零环境依赖）
双击运行打包好的 `智面AI模拟面试-1.0.0-win-x64.exe`（默认直连已部署的阿里云 ECS 生产服务器），注册新账号或使用演示账号 `demo` / `demo123` 登录即可体验完整功能；如需连接本地后端，点击顶栏 **「服务器」** 一键切换为 `http://localhost:8080`。

### 方式二：本地开发启动

#### 1. 环境准备
- JDK 17+（推荐 IntelliJ IDEA，可直接使用内置 Maven）
- MySQL 8.0+（首次启动将自动创建 `ai_mock_interviewer` 库与数据表，并初始化演示账号 `demo`/`demo123`）
- Node.js 20+ 与 npm
- 阿里云百炼 DashScope API Key（开通 `qwen-plus`、`qwen-max`、`text-embedding-v3`、`paraformer-realtime-v2`、`cosyvoice-v2`）

#### 2. 配置密钥（严禁提交到 Git）
设置环境变量，或在 `backend/application-local.yml`（已被 `.gitignore` 忽略）中配置：

```powershell
$env:DASHSCOPE_API_KEY="sk-你的百炼Key"
# 可选：为语音服务（Paraformer ASR + CosyVoice TTS）单独指定 Key
$env:DASHSCOPE_SPEECH_API_KEY="sk-你的语音独立Key"
# 可选：覆盖默认 MySQL 配置（默认 localhost:3306 / root / root）
$env:DB_PASSWORD="你的MySQL密码"
```

#### 3. 启动后端与运行自动化测试
```powershell
# 运行全部 10 项单元测试与集成测试（测试阶段自动使用内存 H2，无需外部数据库）
mvn -f backend/pom.xml test

# 启动后端服务（端口 8080）
mvn -f backend/pom.xml spring-boot:run
```

#### 4. 启动前端或打包桌面客户端
```powershell
# 启动 Web 开发模式（浏览器访问 http://localhost:5173）
cd frontend
npm install
npm run dev

# 构建前端并打包 Windows 便携版 Electron 客户端（产物输出至 desktop/release/）
npm --prefix frontend run build
npm --prefix desktop run build:win
```
