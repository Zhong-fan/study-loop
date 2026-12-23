# 部署与运行手册

本项目是**学生私有学习工作台**，当前不提供教师端、班级共享或选课。本文覆盖本地/单机部署，不要求手工改数据库。

## 1. 前置

以下命令从仓库根目录的 PowerShell 执行。启动 Docker Desktop 后，先检查 `mvn -version`、`node -v` 和 `docker compose version`。如果 Maven 显示 Java 25 等其他版本，先在当前窗口执行 `$env:JAVA_HOME = 'C:\path\to\jdk-17'`（替换为实际路径），再检查一次。

- JDK 17
- Maven 3.9+
- Node.js 20+
- Docker Desktop（MySQL / Nacos / Redis）

## 2. 配置

### 2.1 先跑通应用（必须）

在仓库根目录创建 `.env`，先填应用和本地中间件需要的值：

```dotenv
JWT_SECRET=请替换为至少32位随机串
INTERNAL_TOKEN=请替换为服务间凭证
AI_CONFIG_SECRET=请替换为AI-Key加密密钥
MYSQL_ROOT_PASSWORD=请替换为本地MySQL root密码
MINIO_ROOT_USER=仅启用MinIO时填写
MINIO_ROOT_PASSWORD=仅启用MinIO时填写
APP_ENV=dev
ADMIN_USERNAME=admin
ADMIN_PASSWORD=请替换为至少8位且含字母数字的管理员密码
```

- 这一步不配置大模型也能登录、建课、上传、解析、做题；AI 出题/知识点抽取等功能暂不可用。
- `.env` 只放在仓库根目录；启动脚本只读这一份，Docker Compose 命令也显式使用 `--env-file .env`。
- `ADMIN_PASSWORD` 没有默认值；必须设置且至少 8 位、同时包含字母和数字。
- `AI_CONFIG_SECRET` 必须显式设置；未配置时 ai-service 拒绝启动，修改后旧 AI Key 需要重新录入。
- MinIO 是可选的；启用 MinIO profile 与 `app.storage=minio` 时必须设置其账号密码。

### 2.2 启用 AI 功能（可选，两种方式）

**方式 A：学生自己的 Key（推荐）**

先在 `.env` 设置 `AI_ENABLED=true`，`AI_API_KEY` 留空；登录后进入 `/ai-settings` 新建方案，填 Base URL、模型和 Key。Key 加密存数据库，按用户隔离。

**方式 B：本机环境变量（仅本地测试）**

只在**本地** `.env` 追加，不提交 Git：

```dotenv
AI_ENABLED=true
AI_BASE_URL=https://your-openai-compatible-gateway/v1
AI_MODEL=your-model
AI_API_KEY=your-key
```

重启 ai-service 后生效。未配置个人方案时只读取本机环境变量；不再提供面向所有学生的平台共享配置，其他人没有自己的 Key 时 AI 不可用。

## 3. 启动中间件

```powershell
docker compose --env-file .env -f backend/deploy/docker-compose.yml up -d --wait
docker compose --env-file .env -f backend/deploy/docker-compose.yml ps
```

确认三个容器均为 `healthy` 再启动后端。旧版 Compose 不支持 `--wait` 时去掉该参数，使用第二条命令检查状态。

- MySQL：`127.0.0.1:3307`
- Nacos：`127.0.0.1:8848`
- Redis：`127.0.0.1:6379`

首次启动会自动执行 `backend/deploy/mysql/init/*.sql`。已有数据不要重新初始化；先备份，再按 [upgrade/README.md](../backend/deploy/mysql/upgrade/README.md) 的当前迁移清单补 `V20261205`~`V20261208`，容器名是 `study-loop-mysql`（不是 `cmmr-mysql`）。

## 4. 构建并启动后端

推荐直接用构建脚本，它会编译、把 6 个 jar 收集到 `runtime/`，并把 `scripts/launchers/` 下的启动脚本复制到 `runtime/`；不需要手工复制：

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-runtime.ps1
```

构建脚本先检查 JDK 主版本，必须是 17。查找顺序为 `-JdkHome`、`JAVA_HOME`、`PATH` 中的 `javac.exe`。路径指向 JDK 根目录（包含 `bin\java.exe` 和 `bin\javac.exe`），不要指向 `bin`。如果电脑默认使用其他版本，可以只为这次构建指定 JDK：

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-runtime.ps1 -JdkHome 'C:\path\to\jdk-17'
```

启动顺序（`runtime/` 为工作目录）：

1. user-service `10081`
2. content-service `10082`
3. practice-service `10083`
4. insight-service `10085`
5. ai-service `10086`
6. gateway `10080`

隐藏窗口启动：

```powershell
wscript runtime\start-all.vbs
```

停止：

```powershell
wscript runtime\stop-all.vbs
```

启动摘要看 `runtime\startup.log`；各服务日志看 `runtime\*.log`。

> 手动启动时，需要先把根目录 `.env` 注入当前进程环境。不要把 Key 分散写进各服务配置。

## 5. 启动前端

首次部署必须先安装前端依赖；`start-web.vbs` 直接调用 `frontend/node_modules/vite`，没有 `npm ci` 会启动失败：

```powershell
Push-Location frontend
npm.cmd ci
Pop-Location

wscript runtime\start-web.vbs
```

打开 <http://127.0.0.1:5173>。首次访问、JWT 已过期或缓存损坏时应直接看到登录表单。有效会话进入首页。登录前若看到首页再跳回登录，检查网关是否返回 401 或业务码 2001（例如账号状态变化）。用同一地址访问，`localhost` 和 `127.0.0.1` 的登录缓存相互独立。

日常重启时先启动中间件，再运行 `runtime\start-all.vbs` 和 `runtime\start-web.vbs`。依赖锁文件变化后重新执行 `npm.cmd ci`。如需观察启动过程，以下两种方式任选一种，先确保 5173 空闲。

**开发模式**与 `start-web.vbs` 相同，支持热更新。首次启动时 Vite 会预构建依赖。隐藏窗口启动时查看 `runtime/web.log`、`runtime/web.err.log`。如果更新后浏览器仍请求旧的依赖文件，先停止当前前端进程，再运行：

```powershell
npm.cmd --prefix frontend run dev -- --force --strictPort
```

**本地预览**适合只使用应用的场景。提前编译全部页面，首次点击侧栏时无需现场编译 Vue 文件。前端代码变化后需重新构建，构建成功再运行第二条命令：

```powershell
npm.cmd --prefix frontend run build
npm.cmd --prefix frontend run serve -- --host 127.0.0.1 --port 5173 --strictPort
```

## 6. 第一次使用

1. 用 `.env` 中 `ADMIN_USERNAME` / `ADMIN_PASSWORD` 对应的管理员账号登录（没有默认口令；首次使用后按需修改密码）
2. 打开「AI 设置」：
   - **本机环境变量**：仅适合本地部署，不提交 Key
   - **使用自己的 Key**：新建方案 → Base URL/模型/Key → 测试连接 → 启用
3. 新建课程
4. 上传资料，可混合上传：
   - PPT / PPTX / PDF / doc / docx
   - 教材、复习提纲、作业、实验
   - 图片、扫描件
   - zip（自动展开内部支持的文件）
5. 上传后不再手动选章节：
   - 系统识别类型、自动建章/归并
   - 解析并抽知识点
   - 自动准备整门课题目
6. 打开「做题」，已准备好的章节可直接练；课程页显示 `X/Y 章已准备好`
7. 失败章节可点「继续准备未完成章节」

### PDF 目录拆章

- 优先让 AI 读每页页首文本，识别章节边界；识别结果按页范围拆章
- AI 不可用或识别不足 2 章时，回退 PDF bookmarks
- 书签也没有时保持一个章节，可在资料行点「拆章」重试
- 扫描件先做视觉解析，再按解析出的页文本识别

### zip 与图片

- zip 只展开 `pdf/ppt/pptx/doc/docx/图片`，嵌套 zip 和未知类型跳过
- 单文件最大 50MB，zip 最多 40 个条目，总解压上限 200MB
- 图片/扫描 PDF 走多模态视觉解析；解析失败会出现在资料「解析」列

## 7. 健康检查

```powershell
powershell -ExecutionPolicy Bypass -File scripts\health-check.ps1
```

检查端口：`3307/8848/6379/10080/10081/10082/10083/10085/10086/5173`，并验证网关管理员登录。

健康检查没有默认管理员口令，先显式提供密码：

```powershell
$env:HEALTH_ADMIN_PASSWORD="你的密码"
powershell -ExecutionPolicy Bypass -File scripts\health-check.ps1
```

## 8. 数据与恢复

- 备份：`mysqldump` 五个库（`study_auth/study_course/study_review/study_insight/study_ai`）
- 恢复：先恢复备份，再按 `upgrade/` 补迁移
- 上传文件在 `runtime/uploads`（本地存储）；迁移时一起拷走
- 旧题归档是软删除，`review_status='ARCHIVED'`；不物理删除
- AI Key 加密存 `study_ai.ai_config`；不要只备份数据库而漏掉 `AI_CONFIG_SECRET`

## 9. 常见问题

| 现象 | 处理 |
|---|---|
| 服务启动但接口 500 | 先看 MySQL `3307`、Nacos `8848` 是否可用 |
| AI 状态不可用 | `/ai-settings` 检查自己的方案；或本机 `.env` |
| 上传后没有知识点 | 资料列表看「知识点」列；失败点「抽知识点」重试 |
| 上传后没有题目 | 课程页看 `X/Y 章已准备好`；失败点「继续准备未完成章节」 |
| PDF 不自动拆章 | 先看文本层是否成功；AI 识别不足时点资料行「拆章」重试，或按章上传 |
| 图片/扫描件没内容 | 检查解析状态；失败重试 |
| zip 没有内容 | 只支持 pdf/ppt/pptx/doc/docx/图片，且单文件不超过 50MB |
| 前端 404 | 用 `npm run build` + `npm run serve`，不要直接打开 `dist/index.html` |
| 端口被占用 | 本项目使用 10080–10086；检查 Docker/旧 Java 进程 |

更多项目说明见 [README](../README.md)。
