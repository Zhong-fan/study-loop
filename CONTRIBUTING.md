# 贡献规范

本文件约束本仓库的 issue、分支、提交、验证和 PR。开始写代码前先读这里；与 README 旧约定冲突时，新提交按本文件执行，历史提交不重写。

结构参考了本账号已合并、星标较高的三个外部仓库，只吸收流程，不复制正文：

- [super-productivity](https://github.com/super-productivity/super-productivity)（约 24k stars）：PR 的 Problem / Solution / Type / Checklist，Angular commit 格式
- [ludusavi](https://github.com/mtkennerly/ludusavi)（约 6.6k stars）：本地开发、测试命令、提交前检查
- [claude-mem](https://github.com/thedotmack/claude-mem)（约 121k stars）：issue 查重、复现步骤、环境、日志

---

## 1. 先 issue，后 PR

任何问题先开 issue，再开分支。PR 必须用 `Fixes #<issue>` 或 `Refs #<issue>` 关联。

- 一个 PR 只解决一个 issue
- 不把重构、视觉翻新、业务修复塞进同一个 PR
- 没有 issue 的 PR 会被要求补 issue，而不是直接合并
- 发现新问题，开新 issue，不在当前 PR 里顺手修

Issue 必须写清楚：

- 现状和证据（文件、行号、接口、截图、日志）
- 复现步骤
- 期望行为
- 范围与非目标
- 验收标准
- 环境（提交号、系统、浏览器、账号/课程）
- 失败时的错误信息和相关日志

只有一句话、没有验收标准的 issue，不算可执行的 issue。

---

## 2. Issue 模板

仓库提供：

- `.github/ISSUE_TEMPLATE/bug.yml`
- `.github/ISSUE_TEMPLATE/feature.yml`
- `.github/PULL_REQUEST_TEMPLATE.md`

### Bug

必须包含：

1. 是否搜索过已有 issue
2. 实际发生了什么
3. 期望发生什么
4. 复现步骤（可重复，不依赖“偶尔”）
5. 影响范围（前端 / 后端 / 数据 / 权限）
6. 环境与提交号
7. 日志、截图、接口响应
8. 修复验收标准

### Feature

必须包含：

1. 要解决的用户问题，不是“加一个按钮”
2. 现有替代路径
3. 提议方案
4. 非目标
5. 受影响页面/接口/数据
6. 验收场景
7. 风险（路由、依赖、迁移、性能）

### 不要这样写

```text
前端有问题，补一下。
优化体验。
把后端接口都接上。
```

要这样写：

```text
课程详情知识点表只有删除，没有编辑入口。
后端 PUT /api/knowledge/{id} 已存在，前端没有 updateKnowledge。
影响：AI 抽错名称只能删掉重建，题目关联丢失。
验收：改名后刷新仍生效；题目关联不变；空名称被拒绝。
```

---

## 3. 分支与提交

### 分支

从 `main` 拉分支：

| 前缀 | 用途 | 示例 |
|---|---|---|
| `feat/` | 新功能 | `feat/knowledge-batch-generate` |
| `fix/` | 缺陷修复 | `fix/nonchoice-answer-array` |
| `test/` | 只改测试 | `test/wrongbook-dynamic-stem` |
| `docs/` | 文档/规范 | `docs/contributing` |
| `refactor/` | 不改变行为的重构 | `refactor/quiz-service` |
| `chore/` | 构建、依赖、脚本 | `chore/update-deps` |

历史 `feature/*`、`hotfix/*` 仍可识别，但新分支按上表。

### Commit

使用 Angular 格式：

```text
type(scope): description
```

类型：

`feat` `fix` `docs` `style` `refactor` `perf` `test` `build` `ci` `chore`

示例：

```text
feat(questions): 按知识点批量生成题目
fix(quiz): 蓝图卷按每题分值加权
test(e2e): 错题重练不再依赖固定题干
docs(contributing): 增加 issue 与 PR 模板
```

规则：

- 描述用中文或英文均可，但要具体
- 修复 issue 时在正文写 `Fixes #123`
- 测试改动优先用 `test:`，不要用 `fix(test):`
- 一个 commit 只做一类事；不要把格式化混进业务提交
- 不提交生成物（`dist/`、`components.d.ts` 的本地变动、日志、截图缓存）

---

## 4. 本地开发

### 依赖

- JDK 17（当前开发机：`C:\Program Files\Microsoft\jdk-17.0.19.10-hotspot`）
- Node.js 20+
- Docker Desktop
- MySQL 8（本机映射 `3307`）
- Redis 7（`6379`）
- Nacos（`8848`）

当前开发机的容器：

```powershell
docker start study-loop-mysql study-loop-nacos study-loop-redis
```

> `backend/deploy/docker-compose.yml` 当前把 MySQL 映射到 `3306`，而本机服务使用 `3307`。重新 `docker compose up` 前先确认端口，不要覆盖已有的 `cmmr-*` 容器和数据卷。

### 启动

```powershell
# 构建并同步 jar
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-runtime.ps1

# 启动后端（Windows，无窗口）
wscript runtime/start-all.vbs

# 前端
cd frontend
npm ci
npm run dev
```

默认端口：

```text
网关 10080 / 用户 10081 / 内容 10082 / 练习 10083
洞察 10085 / AI 10086 / 前端 5173
```

测试账号与口令只保存在本地，不写入仓库。E2E 通过 `E2E_ADMIN_PASSWORD` 显式提供管理员密码；数据库等凭据从根目录 `.env` 读取。

### 构建与测试

```powershell
# 后端
mvn -B -f backend/pom.xml install

# 前端
cd frontend
npm run build

# E2E（先启动 5173 或 4173）
npm run test:e2e
```

E2E 可用 `E2E_BASE` 指定地址：

```powershell
$env:E2E_BASE = "http://127.0.0.1:5173"
npm run test:e2e
```

---

## 5. 代码约定

### 后端

- 所有接口返回 `Result<T>`，列表用 `PageResult<T>`
- 业务错误抛 `BizException`，由 `GlobalExceptionHandler` 统一转返回体
- 查询必须带 `user_id`，当前用户用 `UserContext.requireUserId()`
- 构造器注入，不在字段上标 `@Autowired`
- 服务之间不 `import` 对方业务类，不跨库 JOIN
- 删除一律软删（`deleted = 1`）
- 不用 `System.out` / `printStackTrace`，用 slf4j
- 新模块必须有 `XxxApplication.java`

### 前端

- 先读 [DESIGN.md](DESIGN.md)
- 颜色、圆角、间距用 token/Tailwind，不在页面里写死十六进制
- 来源用 `SourceTag`，学生界面不在第一层显示“第 X 页”
- 真实接口、真实空状态、真实错误；禁止假数据、假成功、假按钮
- 不新增 UI 库；Element Plus 只做复杂表单/表格底座
- 动效遵守 `prefers-reduced-motion`
- 改路由结构、加依赖、换设计系统：先开 issue，得到确认再动

### 占位能力

后端存在但明确是占位的接口，不要为了“看起来闭环”加前端按钮。例如 OCR 当前固定返回 `FAILED`，前端应保持图片浏览降级，不应显示一个必然失败的“开始 OCR”。

---

## 6. 验证清单

每个 PR 至少给出：

```text
mvn -B -f backend/pom.xml install
cd frontend && npm run build
npm run test:e2e
```

涉及 UI 时追加：

- 390px 和 1440px 截图
- 横向溢出为 0
- 浏览器脚本异常为 0
- 空列表、首项、末项、长文本
- 加载、成功、失败三种反馈
- `prefers-reduced-motion` 下不位移、不缩放

涉及数据时追加：

- 真实数据或明确标注的测试数据
- 失败请求的响应体
- 迁移脚本可重复执行
- 不破坏已有 `user_id` 边界

涉及 AI 时追加：

- evidence 原文和页码
- 生成失败/截断时的错误反馈
- 重复题、答案格式、题型校验
- 默认方案和 `sourceType` 标记

---

## 7. PR 写法

标题：

```text
[feat] 按知识点批量生成题目
[fix] 非选择题 answer 字符串归一化
```

正文：

```markdown
## Problem
修复什么问题，链接 Fixes #123。

## Solution
改了什么，为什么这样改。

## Type of Change
- [ ] Bug fix
- [ ] New feature
- [ ] Refactoring
- [ ] Documentation
- [ ] Other

## Verification
- `mvn ...`：通过
- `npm run build`：通过
- Playwright：17/17
- 390 / 1440：无横向溢出
- 失败路径：...

## Screenshots
改动前后各一张（UI PR 必填）。

## Checklist
- [ ] 关联 issue
- [ ] 一个 PR 只解决一个 issue
- [ ] 没有新增依赖/路由改动，或已在 issue 中确认
- [ ] 没有提交密钥、`.env`、构建产物
- [ ] 真实数据；没有假成功
- [ ] 文档/DESIGN 已同步
```

PR 描述不要只写“优化”“修复问题”“按需求完成”。没有验证命令和失败路径，视为未完成。

---

## 8. 评审与合并

合并前 CI 四项必须全绿：

```text
build · backend
guard · 约定检查
build · frontend
check · docker-compose
```

- 评审意见用“必须改 / 建议改 / 提问”区分
- 作者回复每条意见，不能只点 resolved
- 合并用 merge commit，合并后删除分支
- 评审后不 force push；需要 rebase 先在 PR 说明
- 不直接 push `main`
- 合并后确认 issue 自动关闭；没有自动关闭就手动关联

---

## 9. 安全与隐私

- 不提交 `.env`、API key、JWT secret、数据库密码、个人路径
- 日志和截图先脱敏：token、cookie、手机号、邮箱、本机用户名
- 测试数据用合成数据；真实课件/试卷要先确认可公开
- 管理动作要有角色校验；“前端隐藏按钮”不算权限控制
- 发现安全问题走私密渠道或先开 issue，不在公开 PR 贴利用细节

---

## 10. AI 辅助贡献

允许使用 AI，但提交者负责结果：

- 必须自己跑构建、测试和失败路径
- 不把未验证的生成代码直接提交
- 不复制外部项目的主题、页面或大段代码；只移植规则时在 `THIRD_PARTY_NOTICES.md` 记录
- 生成内容必须能追溯到 evidence；没有证据的 AI 题不入库
- 提交信息不要写“AI 生成”，写实际改动

---

## 11. 参考

- 结构参考：[super-productivity CONTRIBUTING](https://github.com/super-productivity/super-productivity/blob/master/.github/CONTRIBUTING.md)、[PR 模板](https://github.com/super-productivity/super-productivity/blob/master/.github/PULL_REQUEST_TEMPLATE.md)
- 本地开发/测试参考：[ludusavi CONTRIBUTING](https://github.com/mtkennerly/ludusavi/blob/master/CONTRIBUTING.md)
- issue 结构参考：[claude-mem bug report](https://github.com/thedotmack/claude-mem/blob/main/.github/ISSUE_TEMPLATE/bug_report.md)

外部仓库只作为流程参考；本仓库的技术栈、命令和验收以本文件与 [DESIGN.md](DESIGN.md) 为准。
