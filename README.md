<h1 align="center">
  <a href="https://github.com/Zhong-fan/study-loop">
    <img src="frontend/public/favicon.svg" width="72" alt="CMMR">
  </a>
  <br>
  CMMR
</h1>

<p align="center">
  <strong>CMMR = Course Material Management and Review（课程资料管理与错题复习系统）</strong>
</p>

<h4 align="center">把老师发的资料，变成有出处的练习与复习计划。</h4>

<p align="center">
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/badge/License-MIT-blue.svg"></a>
  &nbsp;
  <img alt="Version" src="https://img.shields.io/badge/version-1.0.0-green.svg">
  &nbsp;
  <img alt="Java 17" src="https://img.shields.io/badge/Java-17-orange?logo=openjdk&logoColor=white">
  &nbsp;
  <img alt="Spring Boot 3.2.12" src="https://img.shields.io/badge/Spring%20Boot-3.2.12-6DB33F?logo=springboot&logoColor=white">
  &nbsp;
  <img alt="Node 20" src="https://img.shields.io/badge/Node.js-20-339933?logo=node.js&logoColor=white">
  &nbsp;
  <img alt="Vue 3" src="https://img.shields.io/badge/Vue-3-42B883?logo=vue.js&logoColor=white">
  &nbsp;
  <img alt="MySQL 8" src="https://img.shields.io/badge/MySQL-8.0-4479A1?logo=mysql&logoColor=white">
</p>

<p align="center">
  <a href="#快速开始">快速开始</a> •
  <a href="#你将得到什么">你将得到什么</a> •
  <a href="#文档">文档</a> •
  <a href="#工作方式">工作方式</a> •
  <a href="#系统要求">系统要求</a> •
  <a href="#配置">配置</a> •
  <a href="#开发">开发</a> •
  <a href="#常见问题">常见问题</a> •
  <a href="#贡献">贡献</a> •
  <a href="#许可证">许可证</a> •
  <a href="#致谢">致谢</a>
</p>

<p align="center">
  期末复习的资料通常散落在 PPT、教材、复习提纲、作业、实验文档和截图里。CMMR 把它们整理成可以练习的课程知识库，并保留每条知识点和题目背后的资料页码与原文依据。
</p>

<p align="center">
  只让老师提供或老师确认的资料进入自动学习链路；待确认、自己找的资料只作为资料保存。复习提纲要作为后台优先级输入，不单独成为一个前端学习入口。
</p>

<table align="center">
  <tr>
    <td align="center">
      <img src="docs/images/workspace/after-1440.jpg" width="620" alt="CMMR 桌面端首页">
    </td>
    <td align="center">
      <img src="docs/images/workspace/after-390.jpg" width="190" alt="CMMR 移动端首页">
    </td>
  </tr>
  <tr>
    <td align="center"><sub>桌面端首页</sub></td>
    <td align="center"><sub>移动端首页</sub></td>
  </tr>
</table>

---

## 快速开始

### 你需要

- JDK 17
- Maven 3.9+
- Node.js 20+
- Docker Desktop

本地一键启动脚本面向 Windows PowerShell；Linux / macOS 可按同样步骤手动执行 Maven、Node 和 Docker 命令。

### 1. 准备配置

在仓库根目录打开 PowerShell：

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
notepad .env
```

本地启动必须填写以下 5 项：

| 变量 | 说明 |
|---|---|
| `JWT_SECRET` | 登录 token 签名密钥，至少 32 位 |
| `INTERNAL_TOKEN` | 服务间调用凭证 |
| `AI_CONFIG_SECRET` | 加密保存 AI Key 的密钥；未配置时 ai-service 拒绝启动 |
| `MYSQL_ROOT_PASSWORD` | 本地 Docker MySQL 的 root 密码；后端服务也用它连接本地数据库 |
| `ADMIN_PASSWORD` | 首次启动创建管理员账号时使用；至少 8 位，同时包含字母和数字 |

`ADMIN_USERNAME` 默认是 `admin`。`ADMIN_PASSWORD` 未配置时不使用任何默认口令，`user-service` 会拒绝启动。AI 功能默认关闭；登录、建课、上传和资料管理不受影响。需要自动抽取知识点、出题或 AI 判分时，再配置 AI。

`MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD` 不是启动必需项，默认本地文件存储不需要填写；只有启用 MinIO profile 且把 `app.storage` 设为 `minio` 时才需要，并且仍通过根目录 `.env` 与 Compose 配合使用。

### 2. 启动中间件

```powershell
docker compose --env-file .env -f backend/deploy/docker-compose.yml up -d --wait
docker compose --env-file .env -f backend/deploy/docker-compose.yml ps
```

MySQL、Nacos、Redis 都进入 `healthy` 后再启动后端。MySQL 首次启动会自动建库建表，映射到本机 `3307`；Nacos 为 `8848`，Redis 为 `6379`。

> 已有数据时不要重新初始化数据库。补迁移、备份和恢复步骤见[部署与运行手册](docs/deployment.md)。

### 3. 构建并启动

```powershell
# 构建后端，同步 jar 和启动脚本到 runtime/
powershell -ExecutionPolicy Bypass -File scripts\build-runtime.ps1

# 前端首次部署需要安装依赖
Push-Location frontend
npm.cmd ci
Pop-Location

# 启动后端（隐藏窗口）与前端
wscript runtime\start-all.vbs
wscript runtime\start-web.vbs
```

等待服务就绪后打开 <http://127.0.0.1:5173>。首次访问或登录过期时会进入登录页；已有有效会话时进入首页。Vite 首次启动会预构建依赖，隐藏窗口启动时可查看 `runtime/web.log` 和 `runtime/web.err.log`。

`build-runtime.ps1` 会检查 JDK 主版本，必须是 17。电脑默认使用其他 Java 版本时：

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-runtime.ps1 -JdkHome 'C:\path\to\jdk-17'
```

### 4. 验证

```powershell
# 健康检查需要显式提供管理员密码，不提供任何默认口令
$env:HEALTH_ADMIN_PASSWORD = "你的管理员密码"
powershell -ExecutionPolicy Bypass -File scripts\health-check.ps1
```

脚本会检查 `3307/8848/6379/10080/10081/10082/10083/10085/10086/5173`，并验证经网关的管理员登录。

---

## 你将得到什么

### 来源先行的资料库

- 📄 **混合上传**：PPT / PPTX、PDF、doc / docx、markdown / 文本、图片与扫描件；zip 会自动展开其中支持的文件。
- 🔎 **来源确认**：每份资料都有来源范围；只有老师提供或老师确认的课件、教材、作业、实验进入自动建章、知识点抽取和出题链路。
- 🗂️ **一份课件一个章节**：一份 PPT / 课件对应一个文件级章节，不再把页内小标题自动拆成很多章。
- 🧾 **复习提纲是后台输入**：复习提纲 / 教学大纲始终按老师来源处理，作为知识点优先级来源，不单独增加前端入口；已有页面章节时沿用其章归属。
- 🗄️ **只存放不是失败**：待确认和自己找的资料仍会保存，但不自动建章、不生成知识点、不进入自动出题。

### 有依据的课程知识

- 🧠 **知识点带证据**：自动抽取知识点时保留资料、页码和原文引用；没有证据的 AI 题不入库。
- 🧩 **课程准备计划**：知识点抽取完成后，系统按章节在后台准备题目；先完成的章可以先练，中断后只继续未完成的部分。
- 🛡️ **来源优先的出题范围**：预测卷、快速自测和按考核方案组卷只使用老师范围的知识点，或来自真实考题的题目；数量不足时明确提示缺少什么，不用来源待确认的旧题凑数。
- 📊 **覆盖率与缺口**：知识点覆盖率、章节准备状态和未覆盖知识点都能被追问；覆盖不足是真实信息，不会被伪造的题目填满。

### 练习与复习闭环

- ✍️ **做题与判分**：客观题自动判分，主观题支持自评或按评分点进行 AI 辅助判分。
- 📕 **错题本与重练**：错题按题、按知识点聚合，可回到原题和复习队列。
- 📈 **学习洞察**：掌握度、课程 / 章节覆盖率、作答记录和薄弱点统计。
- 🗓️ **复习排期**：根据作答结果和到期队列安排 1 / 3 / 7 / 14 天复习。
- 📅 **学习日历**：按天查看作答量、正确数和当天错题。
- 🧵 **知识串**：综合题以知识串为单位生成与展示，支持在题目、模拟卷和课程分析中追溯。

### 当前边界

- 这是**学生私有工作台**：没有教师端、班级共享、选课或同学数据。
- 章节按资料文件维护；复习提纲优先沿用页面已有章，页面没有章归属时由后台兜底为单章，不做自动语义拆章。
- 题目由模型生成，仍应抽看；模型返回格式、选项、答案或证据不满足要求时，该知识点不会硬造题。
- 后台准备计划的终态可能是 `PARTIAL`：部分章已覆盖，部分章仍有证据不足的知识点。系统会显示缺口和失败原因，不把未完成写成 `SUCCESS`。
- 本地部署不包含公网托管方案；默认只面向单机使用。
- 历史旧题可能以 `ARCHIVED` 软归档保存，可以恢复，不物理删除。

---

## 文档

📚 **项目文档都保存在 [`docs/`](docs/) 目录。**

### 开始使用

- **[部署与运行手册](docs/deployment.md)** — 前置、配置、启动、健康检查与恢复
- **[内容治理说明](docs/content-ingestion.md)** — 资料分类、来源规则与内容入库边界
- **[贡献规范](CONTRIBUTING.md)** — issue、分支、提交、PR 和验证要求

### 架构与流水线

- **[架构决策记录](docs/architecture/README.md)** — 当前基线与变更流程
- **[注解与分层说明](docs/architecture/annotations.md)** — 全部 Java 注解的用途、为什么使用，以及 Gateway/Controller/Service/Mapper/Feign/测试之间的关系
- **[权限与异步边界 ADR](docs/architecture/ADR-002-permissions-and-async.md)** — 权限、数据所有权与异步任务边界
- **[AI 资料处理流水线审计](docs/ai-pipeline-audit.md)** — 解析、抽取、出题提示词与质量缺口
- **AI 配置** — 登录后进入应用内的「AI 设置」，配置自己的模型方案

### 脚本与测试

- **[health-check.ps1](scripts/health-check.ps1)** — 端口与网关登录检查
- **[permission-matrix.mjs](scripts/permission-matrix.mjs)** — 权限边界集成检查
- **[frontend/e2e/smoke.mjs](frontend/e2e/smoke.mjs)** — 浏览器冒烟测试
- **[CI 工作流](.github/workflows/ci.yml)** — 后端、前端、约定和集成检查
- **[Windows 工作流](.github/workflows/windows.yml)** — Windows 构建与 runtime 组装检查

---

## 工作方式

```text
Vue 前端（5173）
   │
   ▼
Gateway（10080）
   │
   ├─ user-service      登录、JWT、学生账号
   ├─ content-service   课程、章节、资料、解析、知识点
   ├─ practice-service  题目、作答、判分、错题、课程准备计划
   ├─ insight-service   掌握度、覆盖率、复习排期
   └─ ai-service        模型配置、解析、出题、评分
          │
          ├─ MySQL（每个服务独立 schema，本机 3307）
          ├─ Redis（待练缓存，6379）
          └─ Nacos（注册发现，8848）
```

一次从资料到练习的流程：

1. **上传与确认来源**：识别 PPT / 教材 / 复习提纲 / 作业 / 实验等类型；保留老师提供、自己找的、待确认三种来源口径。
2. **解析**：PDF / PPT / Word 抽取文字页面；图片与扫描件走视觉解析；zip 展开支持的文件。
3. **整理章节**：一份 PPT / 课件对应一个文件级章节；复习提纲复用页面已有章或使用后台兜底章，不新增非教师章。
4. **抽取知识点**：按资料分批调用模型，写入页码、原文证据与来源；未确认 / 自己找的资料不自动抽取。
5. **准备题目**：课程级计划按章准备题目，逐章记录状态；证据不足的知识点不强行生成。
6. **学习闭环**：预测卷 / 模拟卷 / 练习 → 判分 → 错题 → 覆盖率与薄弱点 → 复习排期。

### 各模块在哪里

- **`backend/study-loop-common`**：统一返回体、异常、用户上下文与内部调用约定。
- **`backend/study-loop-contract`**：服务间共享契约与校验结构。
- **`backend/study-loop-gateway`**：入口网关（10080）、JWT 校验与路由。
- **`backend/user-service`**：账号、管理员初始化、登录和用户设置（10081）。
- **`backend/content-service`**：课程、章节、资料、页面解析、知识点与知识串（10082）。
- **`backend/practice-service`**：题库、课程准备计划、预测卷、模拟卷、作答与错题（10083）。
- **`backend/insight-service`**：覆盖率、掌握度、日历和复习排期（10085）。
- **`backend/ai-service`**：AI 配置、资料分类、解析、知识点抽取、出题与评分（10086）。
- **`backend/deploy/`**：MySQL 初始化 / 升级脚本、Docker Compose 中间件。
- **`frontend/`**：Vue 3 前端、E2E 冒烟测试与截图脚本。
- **`scripts/`**：Windows 运行时构建、启动器、健康检查与权限矩阵检查。
- **`docs/`**：部署、内容治理、架构与流水线审计。

---

## 系统要求

- **JDK**：17（`build-runtime.ps1` 会检查主版本）
- **Maven**：3.9+
- **Node.js**：20+
- **Docker Desktop**：用于 MySQL 8、Nacos、Redis
- **AI 模型（可选）**：配置 OpenAI 兼容的 Base URL、模型与 Key；支持学生在「AI 设置」里使用自己的方案

---

### Windows 配置说明

- JDK 路径必须指向 JDK 根目录（包含 `bin\java.exe` 与 `bin\javac.exe`），不是 `bin\` 目录。
- 系统默认 Java 不是 17 时，在当前窗口设置 `$env:JAVA_HOME`，或构建时传 `-JdkHome`。
- PowerShell 中 `npm` 被执行策略或别名拦截时，使用 `npm.cmd`。
- 如果 `npm` 提示“无法将 npm 项识别为 cmdlet”，先确认 Node.js 已安装并在 PATH 中，然后重新打开终端。
- 运行脚本只读取仓库根目录的 `.env`；不要把 Key 分散写进各服务配置。

---

## 配置

### `.env`

项目只有一份本地配置：仓库根目录的 `.env`。它已被 `.gitignore` 忽略，不能提交。示例见 [`.env.example`](.env.example)。启动脚本会读取它；Docker Compose 命令使用 `--env-file .env`。

| 变量 | 必填 | 说明 |
|---|---|---|
| `JWT_SECRET` | 是 | 登录 token 签名，至少 32 位；未配置时网关 / user-service 拒绝启动 |
| `INTERNAL_TOKEN` | 是 | 服务间调用凭证 |
| `AI_CONFIG_SECRET` | 是 | 加密保存 AI Key 的密钥；未配置时 ai-service 拒绝启动，修改后旧 Key 需要重新录入 |
| `MYSQL_ROOT_PASSWORD` | 是 | 本地 Docker MySQL 的 root 密码；后端服务用同名环境变量连接数据库 |
| `MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD` | 否 | 启用 MinIO profile 时必填；默认文件存储不需要 |
| `ADMIN_USERNAME` | 否 | 首次启动管理员用户名，默认 `admin` |
| `ADMIN_PASSWORD` | 是 | 首次启动管理员密码；至少 8 位，同时包含字母和数字 |
| `APP_ENV` | 否 | `dev` / `prod`，默认 `dev` |
| `AI_ENABLED` | 否 | 是否启用 AI，默认 `false` |
| `AI_BASE_URL` | 否 | 本机 AI 网关地址 |
| `AI_MODEL` | 否 | 本机 AI 模型名 |
| `AI_API_KEY` | 否 | 本机 AI Key；不提交 Git |
| `SEATA_ENABLED` | 否 | 是否启用 Seata，默认 `false` |

AI 有两种配置方式：

1. **学生自己的方案（推荐）**：把 `AI_ENABLED=true`，`AI_API_KEY` 留空；登录后进入 `/ai-settings` 新建方案，填写 Base URL、模型和 Key，系统会把 Key 加密存入数据库并按用户隔离。
2. **本机环境兜底（仅本地测试）**：在 `.env` 中填写 `AI_BASE_URL`、`AI_MODEL`、`AI_API_KEY`。未配置个人方案的场景才使用它，不再提供平台共享配置。

不要把真实 Key、JWT secret 或数据库密码提交到代码、README、数据库方案或截图。

### 来源范围

| `source_scope` | 含义 | 自动进入学习链路 |
|---|---|---|
| `TEACHER` | 老师提供或老师确认 | 是：建章、知识点抽取、课程准备计划、来源合格出题 |
| `SELF` | 自己找的资料 | 否：只保存、可查看资料 |
| `UNCONFIRMED` | 待确认 | 否：确认并改为 `TEACHER` 后才进入自动链路 |

复习提纲 / 教学大纲始终按 `TEACHER` 处理，作为知识点优先级输入。新试卷、快速自测和预测卷只从老师范围或真实考题取题；来源不足时显示缺口。

---

## 开发

### 技术栈

Spring Boot 3.2.12 · Spring Cloud Alibaba（Nacos / Gateway / OpenFeign）· MyBatis-Plus · MySQL 8 · Redis 7 · Vue 3 · Element Plus · Vite。

### 目录

```text
backend/
  study-loop-common/     公共返回体、异常、登录上下文
  study-loop-contract/   服务间共享契约
  study-loop-gateway/    10080 网关
  user-service/          10081 账号与设置
  content-service/       10082 课程 / 资料 / 知识点
  practice-service/      10083 题目 / 计划 / 作答
  insight-service/       10085 掌握度 / 排期
  ai-service/            10086 模型配置 / 出题 / 评分
  deploy/                docker-compose、建库、升级脚本
frontend/                Vue 3 前端与 E2E
docs/                    部署、内容治理与架构文档
scripts/                 构建、启动、健康检查与权限检查
runtime/                 本地运行产物（git 忽略）
```

### 构建与测试

```powershell
# 后端：编译、单元测试并安装到本地仓库
mvn -B -ntp -f backend/pom.xml install

# 前端：类型检查 + 生产构建
Push-Location frontend
npm ci --no-audit --no-fund
npm run build
Pop-Location

# 一键构建 runtime（可加 -WithTests）
powershell -ExecutionPolicy Bypass -File scripts\build-runtime.ps1 -WithTests
```

E2E 需要后端和前端都已启动：

```powershell
Push-Location frontend
$env:E2E_BASE = "http://127.0.0.1:5173"
$env:E2E_ADMIN_PASSWORD = "你的管理员密码"
npm run test:e2e
Pop-Location
```

### 持续集成

- **[CI](.github/workflows/ci.yml)**：执行后端构建测试、仓库约定检查、前端类型检查与构建、Docker Compose 配置校验、权限矩阵与 E2E；所有 Action 固定到 commit SHA，checkout 不持久化凭据，并使用最小 `contents: read` 权限。
- **[Windows](.github/workflows/windows.yml)**：在 `windows-2022` 上运行后端测试、前端构建、`build-runtime.ps1` runtime 组装和启动器产物校验，覆盖仅在 Windows 上有意义的脚本路径。

CI 在同一个分支有新的推送时自动取消旧运行；PR 和 `main` 使用同一套门禁。

---

## 常见问题

| 现象 | 先看 |
|---|---|
| 服务启动后接口 500 | MySQL `3307`、Nacos `8848`、Redis `6379` 是否可用；`runtime/*.log` 中的启动日志 |
| 管理员登录失败 | `.env` 的 `ADMIN_PASSWORD` 是否满足规则；首次启动是否创建了管理员账号 |
| AI 不可用 | `/ai-settings` 是否已新建并启用方案；本机 `.env` 的 `AI_*` 是否可用；`AI_ENABLED` 是否为 `true` |
| 上传后没有知识点 | 资料是否已确认是老师提供；再看资料列表的「知识点」列和失败原因 |
| 上传后没有题目 | 课程页看「X/Y 章已准备好」；阅读失败章的原因；证据不足时不要期望强行生成 |
| 一份课件出现多章 | 先检查是否用了旧版资料；当前版本一份 PPT / 课件对应一个文件级章节 |
| PDF 没拆章 | 当前版本不按 PDF 目录自动拆章；一份主学习资料对应一个章，复习提纲复用页面已有章 |
| 图片 / 扫描件没内容 | 是否完成解析；是否配置了可用的视觉模型 |
| zip 没内容 | 是否只包含 `pdf/ppt/pptx/doc/docx` 和图片；单文件 / zip 大小限制见部署手册 |
| 端口被占用 | 本项目使用 10080–10086；检查 Docker、旧 Java 进程和前端 5173 |
| 前端 404 | 用 `npm run build` 后 `npm run serve`，不要直接打开 `dist/index.html` |
| Windows 脚本报 JDK 版本错 | 用 `$env:JAVA_HOME` 或 `-JdkHome` 指向 JDK 17 根目录 |

更多见 [部署手册](docs/deployment.md) 和 [贡献规范](CONTRIBUTING.md)。

---

## 贡献

欢迎提交 issue 和 pull request。开始写代码前先读 [CONTRIBUTING.md](CONTRIBUTING.md)：

1. 先开 issue，写清楚现状、复现、期望和验收标准；
2. 从 `main` 拉分支，按 `feat/`、`fix/`、`docs/`、`chore/` 等前缀命名；
3. 写测试并更新文档；
4. 关联 issue，提交 PR，附上真实验证命令与结果。

仓库使用 [问题模板](.github/ISSUE_TEMPLATE/) 和 [PR 模板](.github/PULL_REQUEST_TEMPLATE.md)。不提交密钥、`.env`、构建产物、日志或未脱敏截图。

---

## 许可证

MIT。详见 [LICENSE](LICENSE)。

---

## 致谢

CMMR 建立在许多优秀开源项目和公开分享之上。以下列出主要依赖和参考对象；第三方改编与许可证说明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

- **Spring Boot / Spring Cloud Alibaba（Nacos、Gateway、OpenFeign）**（Apache-2.0）—— 后端骨架、服务发现、网关与内部调用
- **MyBatis-Plus**（Apache-2.0）—— 数据访问与映射
- **MySQL 8 / Redis 7** —— 业务持久化与缓存
- **Hutool / Apache POI / Knife4j / Lombok** —— 常用工具、Excel 导入、接口文档与样板代码
- **Vue 3 / Vue Router / Pinia**（MIT）—— 前端框架、路由与状态管理
- **Element Plus / Apache ECharts**（MIT / Apache-2.0）—— UI 组件与统计图表
- **Tailwind CSS / Reka UI / Lucide / Vite**（按各自许可证）—— 样式、交互组件、图标与构建
- **Playwright**（Apache-2.0）—— 端到端测试与截图验证
- **[quizzy](https://github.com/hhh666hhh666/quizzy)**（MIT）—— Excel 题目导入与部分前端结构和视觉规则的参考

也感谢所有持续维护这些开源项目、撰写文档、提交 issue 和分享工程实践的开发者。

---

## 支持

- **文档**：[docs/](docs/)
- **问题与建议**：[GitHub Issues](https://github.com/Zhong-fan/study-loop/issues)
- **仓库**：[github.com/Zhong-fan/study-loop](https://github.com/Zhong-fan/study-loop)
- **贡献指南**：[CONTRIBUTING.md](CONTRIBUTING.md)

---

<p align="center">
  <strong>Built with Spring Boot 3.2 · Vue 3 · MySQL 8 · Redis 7</strong>
  <br>
  <sub>Course Material Management and Review</sub>
</p>
