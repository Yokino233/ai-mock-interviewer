# AI 模拟面试与能力提升软件（2026 软服实验室新生实训）

面向计算机相关专业学生的多模态 AI 模拟面试与能力提升平台。支持 **Java 后端 / Web 前端 / Python 算法** 三大岗位的差异化题库与本地 RAG 知识库检索、基于阿里云 **Paraformer 实时语音识别** 与 **DashScope 大模型** 的沉浸式多轮动态追问、语音副语言特征分析（语速/停顿/口头禅），以及五维量化评估报告与历史成长曲线。

---

## 一、提交材料路径索引（对应赛题第六章第 1–3 项）

| 序号 | 赛题要求材料 | 仓库内具体路径 | 说明 |
| :--- | :--- | :--- | :--- |
| **1** | 项目源代码 | [`backend/`](./backend/) 与 [`frontend/`](./frontend/) | Spring Boot 3 后端 + Vue 3 前端 |
| **2** | 本地知识库资料 | [`knowledge-base/`](./knowledge-base/) | 3 大岗位题库 JSON、核心考点 Markdown、评分标准与本地向量索引 |
| **3** | 工程开发过程文档及相关材料 | [`docs/`](./docs/) | 需求分析、系统设计、测试报告、团队开发日志、分工契约与答辩 PPT |

---

## 二、核心技术栈

- **后端**：Java 17 + Spring Boot 3.3 + Spring WebSocket + H2/MySQL + 阿里云百炼 DashScope Java SDK
- **大模型与 RAG**：DashScope `qwen-plus`（实时追问）/ `qwen-max`（多维结构化评估）/ `text-embedding-v3`（本地向量检索 + 关键词混合检索）
- **实时语音（ASR）**：阿里云百炼 `paraformer-realtime-v2`（前端 Web Audio 16kHz PCM → 后端 WebSocket 代理 → 实时字幕与词级时间戳）
- **前端**：Vue 3 + Vite + TypeScript + Element Plus + ECharts

---

## 三、项目目录结构

```text
ai-mock-interviewer/
├── README.md                     # 项目说明与材料路径索引
├── backend/                      # [材料1] Spring Boot 3 后端源码
├── frontend/                     # [材料1] Vue 3 + Vite 前端源码
├── knowledge-base/               # [材料2] 本地知识库资料与向量索引
│   ├── java-backend/
│   ├── web-frontend/
│   ├── python-algorithm/
│   └── vector-index/
├── docs/                         # [材料3] 工程开发过程文档与答辩材料
│   ├── 00-队友分工与接口契约.md
│   ├── 01-需求分析文档.md
│   ├── 02-系统设计文档.md
│   ├── 03-测试报告与用例记录.md
│   ├── 04-团队开发日志与任务看板.md
│   └── presentation/
└── scripts/                      # 启动与辅助脚本
```

---

## 四、基本运行方法

### 1. 环境准备
- JDK 17+（推荐直接用 IntelliJ IDEA 打开 `backend/`，使用内置 Maven）
- Node.js 20+ 与 npm
- 阿里云百炼 DashScope API Key（需开通 `qwen-plus`、`qwen-max`、`text-embedding-v3` 与 `paraformer-realtime-v2`）

### 2. 配置环境变量
请勿将真实 API Key 提交到 Git 仓库。在运行后端前设置环境变量：

```powershell
$env:DASHSCOPE_API_KEY="sk-你的真实Key"
```

### 3. 启动后端
在 IntelliJ IDEA 中打开 `backend/`，运行 `AiMockInterviewerApplication`（默认端口 `8080`，内置零配置 H2 文件数据库，亦可切换 MySQL 8）。

### 4. 启动前端
```powershell
cd frontend
npm install
npm run dev
```
浏览器访问 `http://localhost:5173`（**注意**：浏览器麦克风权限仅在 `localhost` 或 `HTTPS` 环境下可用）。
