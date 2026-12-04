<div align="center">

# CMMR

**课程资料管理与错题复习系统**

把课件（PPT / PDF / 扫描件）变成可检索的题库，按遗忘曲线推送"今日待复习"，选择题自动判分并给出薄弱章节。

[![Java](https://img.shields.io/badge/Java-17-orange?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.12-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring Cloud](https://img.shields.io/badge/Spring%20Cloud-2023.0.3-6DB33F?logo=spring&logoColor=white)](https://spring.io/projects/spring-cloud)
[![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?logo=mysql&logoColor=white)](https://www.mysql.com/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)](https://docs.docker.com/compose/)

</div>

> 软件工程课程设计 · 项目代号 `CMMR`（Course Material & Mistake Review），文档编号形如 `CMMR1.00概要设计说明书`。
> 当前阶段：**功能已闭环（账号、课程资料、知识点、AI 出题、练习、复习排期、统计、预测卷、用户管理），进入答辩与维护阶段。**

## 目录

- [功能特性](#功能特性)
- [技术栈](#技术栈)
- [仓库结构](#仓库结构)
- [快速开始](#快速开始)
- [接口一览](#接口一览)
- [持续集成](#持续集成)
- [分支与基线](#分支与基线)
- [命名规范](#命名规范)
- [开发约定](#开发约定)
- [前端规范](#前端规范)
- [贡献](#贡献)

## 功能特性

| 模块 | 状态 | 说明 |
| --- | :---: | --- |
| 账号 | ✅ | 注册、登录，密码 BCrypt 加密，签发 JWT |
| 网关 | ✅ | 统一入口，校验 token 后把 `X-User-Id` 传给下游 |
| 课程与资料 | ✅ | 课程/章/资料增删改查，PDF 上传后逐页抽文字，支持预览、下载、页内搜索 |
| 知识点 | ✅ | 章下面的「节」，是复习与统计的最小单位，可挂资料页码 |
| 题目与练习 | ✅ | 七种题型（单选/多选/判断/填空/主观/代码/综合），客观题服务端判分，主观题自评或 AI 按点评分；每次作答写 `attempt` 流水 |
| 掌握度 | ✅ | 正确率累计，按 **1 / 3 / 7 / 14 天** 四档排下次复习 |
| 覆盖与盲区 | ✅ | 覆盖率 = 已掌握知识点 / 知识点总数；正确率 < 60% 进盲区清单 |
| 管理员 | ✅ | 账号 `role=ADMIN`（首次启动由 `AdminInitializer` 创建），可查看用户、禁用/启用账号、配置全局 AI |
| AI | ✅ | 按知识点生成题目草稿、主观题按要点判分；长资料知识点抽取为异步任务，前端轮询进度 |
| 缓存 | ✅ | 今日待练写 Redis（60 秒），作答后失效；Redis 不可用自动退回数据库 |
| 解析任务 | ✅ | 资料解析/知识点抽取写 `task` 表；知识点抽取异步执行，重启后残留任务标记 FAILED；OCR 仍为占位，前端不提供假按钮 |
| 掌握度投影 | ✅ | 作答只写本地 `attempt`，掌握度由 insight 异步投影；`synced=0` 每 60 秒补投，Seata 默认关闭 |
| 站内信 | ✅ | 今日待练提醒写 `notification` 表，接口支持分页/全部已读；当前顶栏入口待补（见已知缺口） |
| 待练队列 | ✅ | 到期的知识点如果有题就出题；没题会单独返回知识点 id，提示去 AI 出题 |
| 押题链路 | ✅ | 资料解析（文字层 + 扫描件视觉）→ 知识点抽取（带原文证据）→ 结构化出题（多知识点 + 评分点）→ 预测卷（按证据权重选题） |
| 双轨掌握度 | ✅ | 单点题与综合题分开统计；单点高、综合低判为「会背不会用」，排期不升档 |
| 前端 | ✅ | 登录、今日复习、课程与资料（含知识点）、题库、自测、AI 出题、预测卷、统计、用户管理 |

## 技术栈

Spring Boot · Spring Cloud Alibaba（Nacos / Gateway / OpenFeign）· MyBatis-Plus · MySQL 8 · Redis 7 · MinIO（可选）· Vue 3 · 大模型 API

| 层 | 选型 | 版本 |
| --- | --- | --- |
| 语言 / 运行时 | Java | 17 |
| 应用框架 | Spring Boot | 3.2.12 |
| 微服务 | Spring Cloud | 2023.0.3 |
| 注册中心 | Spring Cloud Alibaba + Nacos | 2023.0.3.3 |
| 网关 | Spring Cloud Gateway | 随 Cloud |
| 数据访问 | MyBatis-Plus | 3.5.7 |
| 数据库 | MySQL | 8.0 |
| 文件存储 | 本地磁盘（默认）/ MinIO（`app.storage=minio`） | 8.5.12 |
| 工具 | Hutool（JWT / BCrypt）、Lombok | 5.8.32 |
| 接口文档 | Knife4j（OpenAPI 3） | 4.5.0 |

## 仓库结构

本仓库同时承担**配置库**与**代码库**两个角色：

```
.
├─ 1-过程类/                 管理库：过程与管理工作产品
│  ├─ 3配置管理/             01配置管理计划表、02配置相关表格（出库登记、版本控制、基线、基线变更、发布清单）
│  ├─ 4变更及跟踪/           06变更控制表
│  ├─ 6评审/                 1需求评审、2计划评审、3概要评审
│  ├─ 7会议纪要/
│  ├─ 8数据收集/             度量汇总表
│  └─ 9其他/                 风险管理、产品审计检查表、软件过程审计报告
├─ 2-文档类/                 开发库：阶段成果
│  ├─ 1立项/                 规划立项通知书
│  ├─ 2计划/                 软件质量保证计划
│  ├─ 3需求/                 需求规格说明书
│  ├─ 4设计/                 概要设计说明书、详细设计说明书
│  └─ 12发布/                产品发布申请表、发布通知单
├─ backend/                  微服务源码
│  ├─ pom.xml                父 POM，所有版本号只在父 POM 出现
│  ├─ study-loop-common/     返回体、异常、当前登录用户
│  ├─ study-loop-gateway/    10080 路由 + 登录校验
│  ├─ user-service/          10081 注册登录、签发 token
│  ├─ content-service/       10082 课程、章、知识点、资料解析
│  ├─ practice-service/      10083 题目、作答、判分、attempt 流水
│  ├─ insight-service/       10085 掌握度、覆盖率、1/3/7/14 排期
│  ├─ ai-service/            10086 生成题目、主观题判分、调用记录
│  └─ deploy/                docker-compose、建库脚本
└─ frontend/                 前端（Vue3 + Element Plus，基于 vue-manage-system 改造）
```

<details>
<summary><strong>单个服务的内部分层</strong></summary>

```
controller  → 只接参数、调 service、包 Result
service     → 业务规则、事务边界
mapper      → 只做数据访问
entity      → 和表一一对应
dto / vo    → 入参 / 出参，不直接暴露 entity
```

</details>

## 快速开始

本机运行三步：配置 → 构建 → 启动。

### 1. 配置

```bash
cp .env.example .env
```

编辑 `.env`，至少填 4 个值：

| 变量 | 要求 |
|---|---|
| `AI_API_KEY` | 大模型 Key |
| `JWT_SECRET` | ≥32 位随机串，缺失/过短网关拒绝启动 |
| `INTERNAL_TOKEN` | 服务间调用凭证，缺失服务拒绝启动 |
| `AI_CONFIG_SECRET` | 加密后台保存的 AI Key，部署前必须改 |

PowerShell 生成随机密钥：

```powershell
python -c "import secrets; print(secrets.token_hex(32))"
```

`APP_ENV=dev` 允许默认管理员密码 `123456`；非 dev 环境必须设置 `ADMIN_PASSWORD`。

`.env` 只有**一个位置**：仓库根目录。启动脚本只读这一份，不识别运行目录里的副本。

登录管理员后，可在「用户管理 → AI 配置」里直接改 Base URL、模型和 API Key：
- Key 加密存库（`study_ai.ai_config`），接口只返回是否已设置
- 保存后立即生效，不需要重启 ai-service
- 加密密钥来自 `AI_CONFIG_SECRET`，部署前务必修改

### 2. 启动中间件

```bash
docker compose -f backend/deploy/docker-compose.yml up -d
```

MySQL 首次启动会自动执行 `backend/deploy/mysql/init/` 下的脚本，建好五个库，端口映射到本机 **3307**。
Nacos 控制台：<http://localhost:8848/nacos>（默认 nacos / nacos）。
Seata 和 MinIO 默认不启动；需要时加 `--profile seata` / `--profile minio`。

Seata 可选：作答链路已改为「attempt 本地落库 + 掌握度异步投影」，不依赖 TC；需要时用 `--profile seata` 启动，并把 `.env` 的 `SEATA_ENABLED=true`。

### 3. 构建并收集产物

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-runtime.ps1
```

脚本执行 `mvn package`，把 6 个服务的 jar 复制到 `runtime/`，并打印文件名、大小和构建时间。

### 4. 启动

```powershell
wscript.exe runtime\start-all.vbs      # 后端
wscript.exe runtime\start-web.vbs      # 前端
wscript.exe runtime\stop-all.vbs       # 停止
```

隐藏窗口启动，不会弹命令框。启动脚本的受控副本在 `scripts/launchers/`，`build-runtime.ps1` 会连同 jar 一起复制到 `runtime/`。
启动摘要写到 `runtime\startup.log`：Java 路径、MySQL 端口、配置来源、关键项脱敏状态。

### 运行目录结构

| 路径 | 内容 |
|---|---|
| `runtime/*.jar` | 构建产物（`scripts/build-runtime.ps1` 生成） |
| `runtime/*.log` | 各服务日志、`startup.log`、`web.log` |
| `runtime/uploads/` | 上传的资料文件 |
| `runtime/_payload/` | 本地排查用的临时请求体 |

`runtime/` 已被 `.gitignore` 忽略。

### 端口

| 服务 | 端口 | 说明 |
| --- | --- | --- |
| gateway | 10080 | 前端只访问这个 |
| user-service | 10081 | 注册登录 |
| content-service | 10082 | 课程 / 章 / 知识点 / 资料 |
| practice-service | 10083 | 题目 / 作答 / 判分 |
| insight-service | 10085 | 掌握度 / 覆盖率 / 排期 |
| ai-service | 10086 | 大模型出题与判分 |
| MySQL | 3307 | Docker 映射到容器 3306 |

### 5. 验证

```bash
# 注册
curl -X POST http://localhost:10080/api/auth/register \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"test01\",\"password\":\"123456\",\"nickname\":\"小明\"}"

# 登录，拿到 token
curl -X POST http://localhost:10080/api/auth/login \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"test01\",\"password\":\"123456\"}"

# 建一门课（把 <token> 换成上一步的返回值）
curl -X POST http://localhost:10080/api/courses \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d "{\"name\":\"数据结构\",\"description\":\"第三章 树\"}"
```

> Windows PowerShell 里 `curl` 是 `Invoke-WebRequest` 的别名，请改用 `curl.exe`，或直接用 Knife4j 页面调试。

接口文档：<http://localhost:10080/doc.html>（网关转发），或各服务端口下的 `/doc.html`。

### 端口只绑本机

五个业务服务默认 `server.address=127.0.0.1`，同时用 `NACOS_IP=127.0.0.1` 注册，保证网关和 Feign 能连上。
这样局域网内其他机器无法直连服务端口；需要容器化部署时用环境变量覆盖：

```bash
SERVER_ADDRESS=0.0.0.0 NACOS_IP=<容器可达地址>
```

### 掌握度投影

作答只写 attempt（本地事务），掌握度由 insight 异步投影：

- insight 不可用时，作答照常成功，attempt 标记 `synced=0`
- practice 每 60 秒补投一次，insight 用 `attempt_event(attempt_id)` 做幂等
- 因此 Seata 不再是作答的必要依赖，`SEATA_ENABLED` 默认 false

### 内部调用凭证

服务之间以及网关到服务之间，都会带一个内部凭证头 `X-Internal-Token`（默认 `dev-internal-token`，可用环境变量 `INTERNAL_TOKEN` 覆盖）。
不带这个头的请求，即使直接访问服务端口也会被 401 拒绝——避免绕过网关冒充用户。

### 为什么端口是 1008x 而不是 808x

Windows 的 Hyper-V/WSL 会动态保留一段 TCP 端口（本机保留段覆盖了 7998–8197），
8080–8086 在保留范围内，Java 绑定会报「端口已被占用」但实际没有进程监听。

排查方法：

```powershell
netsh interface ipv4 show excludedportrange protocol=tcp
```

因此本项目把服务端口整体挪到 10080–10086，避开保留段。端口表见上文。

## 常见故障

| 现象 | 先查 | 处理 |
| --- | --- | --- |
| 启动时弹命令框 | 是否双击了旧的 `.cmd` | 改用 `runtime\start-all.vbs` / `start-web.vbs` |
| AI 功能没反应 / `usable=false` | 仓库根目录 `.env` 的 `AI_API_KEY` | 补齐后重启 ai-service；设置 `AI_STRICT=true` 可让配置缺失时启动失败 |
| 接口 401 | 请求是否带 `Authorization` | 重新登录；服务间调用需要 `X-Internal-Token` |
| 接口 503 | 目标服务是否在 Nacos 注册 | 看对应 `runtime/*.log`；确认服务已启动 |
| 端口绑定失败 | Windows 保留端口段 | `netsh interface ipv4 show excludedportrange protocol=tcp`，换到保留段之外的端口 |
| 页面 5173 打不开 | Vite 是否在跑 | `runtime\start-web.vbs`；看 `runtime\web.err.log` |
| MySQL 连不上 | 容器状态 | `docker start study-loop-mysql`（遗留容器可能叫 `cmmr-mysql`） |
| 作答成功但统计没变 | insight 是否可用 | 等 60 秒自动补投；查 `attempt.synced` |

一键自检：

```powershell
powershell -ExecutionPolicy Bypass -File scripts\doctor.ps1
```

## 视觉参考

前端版式不是凭感觉定的，参考了两个真实个人博客，并用 Playwright 读取其 computed style：

| 项目 | overreacted.io | maggieappleton.com |
|---|---|---|
| 背景 | `#ffffff` | `#f6f5f1` |
| 正文 | `#222222` / Merriweather 15–16px | `#353534` / Times New Roman |
| 标题 | Montserrat 900 | Canela Deck 400 |
| 正文栏宽 | 632px | 全宽 |
| 链接色 | 同正文 | `#5f023e` |

当前采用：纸色 `#f6f5f1`、墨色 `#222222`、强调色 `#5f023e`，正文衬线 16px / 1.75，做题阅读栏 760px，小标签用等宽字体。

## 接口一览

完整路由以 Knife4j（<http://localhost:10080/doc.html>）为准。核心接口：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/auth/register` `/api/auth/login` | 注册（密码≥8 位且含字母数字）、登录 |
| GET/POST/PUT/DELETE | `/api/courses` `/api/courses/{id}` | 当前用户的课程 CRUD（按 `user_id` 隔离） |
| GET/POST/PUT/DELETE | `/api/courses/{courseId}/chapters` `/api/chapters/{id}` | 章节 |
| GET/POST/PUT/DELETE | `/api/knowledge` `/api/knowledge/{courseId}` `/api/knowledge/{id}` | 知识点 |
| POST/GET/DELETE | `/api/materials` `/api/materials/{id}` | 资料上传/列表/下载/预览/页/搜索/删除 |
| POST | `/api/materials/{id}/parse` | 同步页面解析（PPT/PDF） |
| POST | `/api/knowledge/extract` `/api/knowledge/extract-async` | 知识点抽取（同步/异步） |
| GET | `/api/knowledge/tasks/{id}` | 异步抽取进度与结果 |
| GET/POST/PUT/DELETE | `/api/questions` `/api/questions/{id}` | 题库（七种题型） |
| POST | `/api/questions/generate` `/api/questions/from-drafts` | AI 批量出题 / 草稿入库 |
| POST | `/api/questions/import/excel` | Excel 导入（含模板/导出） |
| PUT | `/api/questions/{id}/review?status=` | 题目审核（PENDING/ACCEPTED/REJECTED） |
| GET | `/api/questions/wrong-book` | 错题本 |
| GET | `/api/review/due-questions` | 今日待练 |
| POST | `/api/review/questions/{id}/answer` `/rate` `/ai-grade` | 客观题判分 / 主观自评 / AI 判分 |
| POST | `/api/quizzes` `/api/quizzes/{id}/submit` | 随机/蓝图组卷、交卷 |
| GET | `/api/review/predict?courseId=&size=` | 预测卷（带依据） |
| GET | `/api/review/stats/overview` `/trend` `/weak-chapters` | 统计 |
| GET/POST | `/api/insight/due` `/coverage` `/summary` `/attempts` | 排期、覆盖率、掌握度投影 |
| GET | `/api/insight/notifications` `/read-all` | 站内信 |
| GET/POST | `/api/exams` `/api/exams/{id}/import` `/distribution` | 真题上传、导入与分布 |
| GET/POST/PUT | `/api/ai/status` `/api/ai/generate-drafts` `/api/ai/grade` | AI 状态、出题、判分 |
| GET/PUT | `/api/ai/admin/config` | 管理员 AI 全局配置 |
| GET/PUT | `/api/admin/users` `/api/admin/users/{id}/status` | 管理员用户管理 |

> 普通内容写接口按 `user_id` 归属校验，学生可管理自己的课程/资料/知识点/题目；仅用户管理和 AI 全局配置要求 `ADMIN`。
> 组卷和复习只读取 `review_status=ACCEPTED` 的题目。

## 持续集成

CI 配置在 `.github/workflows/ci.yml`，PR 以及推送到 `main` / `dev` 时自动运行：

| Job | 检查内容 |
| --- | --- |
| `build · backend` | JDK 17 编译 7 个 Maven 模块并运行 43 个单元测试，成功后保留 jar artifact |
| `guard · 约定检查` | 模块清单、禁止 `System.out` / 字段注入 / 跨服务 import，每个服务有启动类 |
| `build · frontend` | `npm ci` + `vue-tsc --noEmit` |
| `check · docker-compose` | `docker compose config` 校验编排文件 |

Playwright 冒烟（17 项）需要 MySQL/Nacos/Redis 和 6 个服务，未放进 GitHub Actions，本地执行：

```powershell
$env:E2E_BASE="http://127.0.0.1:5173"
cd frontend; node e2e/smoke.mjs
```

同一分支连续提交时，旧任务会自动取消（`concurrency` + `cancel-in-progress`），不会白跑。

> **注意**：GitHub Actions 只在 GitHub 上执行。当前主仓库在 Gitee，需要在 GitHub 上保留镜像仓库，把分支同时推到两边：
>
> ```bash
> git push origin <branch>    # Gitee
> git push github <branch>    # GitHub，触发 CI
> ```

## 分支与基线

| 类型 | 约定 |
|---|---|
| 分支 | `main`（受控，仅配置管理员合并）、`dev`（集成）、`feature/*`、`hotfix/*` |
| 基线标签 | `BL-01-计划-v1.0`、`BL-02-需求-v1.0`、`BL-03-设计-v1.0`、`BL-04-编码-v1.0`、`BL-05-测试-v1.0`、`REL-v1.0` |
| 提交信息 | `[类型] 描述 (#变更单)`，类型：feat / fix / docs / chore |

## 命名规范

| 对象 | 规则 | 示例 |
|---|---|---|
| 文档编号 | 代号 + 版本 + 文档名 | `CMMR1.00概要设计说明书` |
| 配置项 | `CMMR-<类型>-<序号>` | `CMMR-REQ-001` |
| 测试用例 | `TC-<功能>-<方法>-<序号>` | `TC-UP-EQ-003` |
| 缺陷 | `BUG-<序号>` | `BUG-007` |

## 开发约定

**新增一个业务（以「资料」为例）**，照着 `course` 复制这几个文件，改名字即可：

```
material/entity/Material.java
material/mapper/MaterialMapper.java
material/dto/MaterialCreateRequest.java
material/vo/MaterialVO.java
material/service/MaterialService.java
material/service/impl/MaterialServiceImpl.java
material/controller/MaterialController.java
```

几条硬性约定：

1. 所有接口返回 `Result<T>`，列表用 `PageResult<T>`，不要各写各的。
2. 业务错误抛 `BizException`，由 `GlobalExceptionHandler` 统一转成返回体。
3. 任何查询都要带 `user_id`，取当前用户用 `UserContext.requireUserId()`。
4. 服务之间不 `import` 对方的类，不跨库 JOIN。
5. `common` 只放技术性的东西，不放 `CourseDTO` 这类业务对象。
6. 删除一律软删（`deleted = 1`）。

## 前端规范

页面文案、反 AI 味门禁、来源标签、状态连续性和动效时长统一写在 [DESIGN.md](DESIGN.md)。新增页面、改文案、改动效、提 PR 都按这份规范验收。

## 贡献

Issue、分支、提交信息、PR 模板和合并条件见 [CONTRIBUTING.md](CONTRIBUTING.md)。前端页面、文案、来源标签和动效按 [DESIGN.md](DESIGN.md) 验收。

## 说明

- 开发阶段的数据库账号密码写在 `application.yml` 里（root / root123456），上线要改成环境变量。
- JWT 密钥只来自根目录 `.env` 的 `JWT_SECRET`，所有服务共享同一份；缺失或不足 32 位直接拒绝启动。
- `INTERNAL_TOKEN` 为空时服务拒绝启动；默认值已移除。
- 需求确认清单等个人工作笔记保留了本地，不纳入本仓库版本控制。
