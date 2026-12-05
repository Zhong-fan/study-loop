# ADR-002：权限、数据所有权与异步任务边界

- 状态：Accepted（2026-12-04 确认管理员内容模式；实施中）
- 日期：2026-12-04
- 关联：Epic #156；实现切片 #150、#151、#152、#153、#154、#155
- 取代：此前“所有内容写接口都加 ADMIN”的临时做法

## 1. 背景

这次代码 review 暴露的问题，表面上是零散 bug，重复出现的根因集中在四个未定决策：

1. 课程、资料、知识点、题目到底是**个人数据**还是**管理员维护的公共数据**；
2. 管理员除了用户管理之外，是否默认能读写他人的教学内容；
3. 哪些 AI/解析操作允许留在 HTTP 请求线程，哪些必须异步；
4. 权限、异步、迁移和回归测试没有统一的验收门禁。

于是出现了“先个人数据 → 全加 ADMIN → 学生不可用 → 再恢复个人数据”的反复，也出现了资料解析同步、知识点抽取异步的割裂。

## 2. 决策

### 2.1 角色与数据所有权

系统只保留两个角色：

| 角色 | 能力 |
|---|---|
| `STUDENT` | 管理**自己的**课程、章、资料、知识点、题目、试卷、作答与统计 |
| `ADMIN` | 学生的全部能力；用户管理；全局 AI 配置；通过「内容模式」读写任意用户的内容 |

**核心规则：个人工作区仍按 `user_id` 隔离；管理员访问他人内容必须显式进入“内容模式”，并留下审计记录。管理员不能通过普通页面悄悄混入他人数据。**

管理员内容模式：

- 管理员在「用户管理」选中某个学员 → 进入该学员的内容空间；
- 前端设置请求头 `X-Content-Owner-Id: <学员id>`，并显示明显横幅“正在以学员 X 的内容空间操作”；
- 网关只允许 `ADMIN` 携带该头；非管理员携带一律剥离；该头不能用于登录/注册/用户管理接口；
- 服务端计算 `effectiveOwnerId = admin ? headerOwner : currentUser`，内容读写都按 effectiveOwnerId 归属；
- 目标用户不存在/已删除时拒绝；
- 每次管理员跨用户写操作写 `admin_content_audit`（actor_id、owner_id、method、path、status、created_at）；内容服务和练习服务各自持有同结构的审计表，不跨库写；
- 管理员不读取密码、token、AI Key；这些不属于内容。

权限矩阵（业务接口）：

| 资源 / 操作 | 学生（本人） | 管理员（本人） | 管理员（内容模式，他人） |
|---|---:|---:|---:|
| 课程 / 章 CRUD | ✅ | ✅ | ✅ |
| 资料上传、删除、解析 | ✅ | ✅ | ✅ |
| 知识点 CRUD、抽取 | ✅ | ✅ | ✅ |
| 题目 CRUD、AI 生成、审核 | ✅ | ✅ | ✅ |
| 组卷、交卷、作答、复习 | ✅ | ✅ | 只读查看（暂未实现），不代答 |
| 用户列表、禁用/启用 | ❌ | ✅ | — |
| AI 全局配置 | ❌ | ✅ | — |

实现约束：

- 普通请求仍必须带 `user_id`；`effectiveOwnerId` 只由服务端从可信头计算；
- 写接口的授权来源是 service 层 `findOwned*`，不是 Controller 上的 `requireAdmin()`；
- `ADMIN` 的全局能力只用于 `/api/admin/**`、`/api/ai/admin/**` 和内容模式，且必须回查数据库角色，不能只信 JWT 里的 role；
- 管理员内容模式是**显式上下文**，不允许在普通个人页面默认开启；
- 审计日志只追加，不提供普通用户删除接口。

内容模式的上下文传播规则：

- `UserContext` 保存 `userId`、`role`、`contentOwnerId`；
- `contentOwnerId` 只能由边缘网关根据可信 `X-Content-Owner-Id` 设置，服务端不再从请求体读取；
- content-service 的课程/资料/知识点/真题/考核方案，以及 practice-service 的题库 CRUD 使用 `requireContentOwnerId()`；quiz/review/交卷仍使用 `requireUserId()`，**内容模式下不允许代答/代考**；
- 跨服务 Feign 调用必须显式传 ownerId（或由可信请求头拦截器复制），不能依赖 ThreadLocal 自动跨线程传播；
- content-service 与 practice-service 各自持有 `admin_content_audit`（同结构：actor_id/owner_id/method/path/status/created_at）；用户管理审计归 user-service；
- 管理员内容模式的读接口可以跨用户，写接口必须写审计；普通用户请求即使伪造该头也会被网关剥离。

### 2.2 Token 与撤销

当前 JWT 有效期 7 天，网关只验签，不查用户状态；禁用账号或降级角色后旧 token 仍然有效。决策：

1. JWT 保留 `userId`、`role`、`ver` 三个 claim；
2. `sys_user` 增加 `token_version`；登录时写入 `ver`；
3. 禁用/启用、角色变更时 `token_version++`，并写 Redis `auth:ver:{userId}`；
4. 网关验签后比较 token `ver` 与 Redis 版本；不一致返回 401；
5. Redis 不可用时：
   - 普通业务请求允许降级放行，但记录 WARN 与指标；
   - `/api/admin/**`、`/api/ai/admin/**` 必须回查 user-service，查不到则拒绝；
6. `role` claim 只作为路由提示，管理员接口仍以数据库角色为准；
7. 内部调用继续使用 `INTERNAL_TOKEN`，空值拒绝启动（已实现）。

已落地：`sys_user.token_version`（`27-token-version.sql`）、登录写入 `auth:ver:{userId}`、网关比对 `ver`；禁用/启用/改角色都会 bump。Redis 不可用时网关降级放行并在日志告警，这是当前单实例课程项目的取舍。

过渡方案（在版本表落地前）：把 access token TTL 从 7 天降到 30 分钟，并在前端 401 时回登录页；不作为最终方案。

### 2.3 异步任务边界

判定规则：**预计超过 10 秒、会调用大模型、或需要逐页处理文件的操作，必须走 task，不允许占用 HTTP 请求线程。**

| 操作 | 模式 | 说明 |
|---|---|---|
| 资料上传 | 同步落盘 + 立即返回 | 只做校验、存文件、写 material + task |
| 任务归属 | content-service 的 `task` 表 | 解析/抽取/真题导入；practice 的短 AI 调用不混入 |
| 资料解析（PDF/PPT） | 异步 task | `MATERIAL_PARSE` |
| 知识点抽取 | 异步 task | `KNOWLEDGE_EXTRACT`，已有 |
| 真题批量导入 | 异步 task | `EXAM_IMPORT` |
| 单批 AI 出题（≤3 知识点） | 同步，硬上限 120s | 超过批次上限必须拆任务 |
| 单题 AI 判分 | 同步 | 单题、短请求 |
| 组卷 / 交卷 / 统计 | 同步 | 纯数据库或短 Feign |

Task 统一模型：

```text
PENDING -> RUNNING -> SUCCESS
                    -> FAILED
```

字段要求：`user_id`、`type`、`material_id`/业务关联 id、`status`、`progress`、`result_json`、`error_msg`、`idempotency_key`、`created_at`、`updated_at`。

规则：

- 同一用户 + 同一资源 + 同一 type 的活跃任务复用，不重复创建；
- `@Transactional` 不得包住模型调用；只包最终入库；
- worker 使用有界队列；单实例线程数固定，队列满返回明确错误；
- 进程启动时把超时的 RUNNING 任务置 FAILED（带“服务重启/超时”原因），不要误杀其它实例刚创建的任务；
- 前端轮询有上限、页面卸载时取消；失败展示 task.error，不停在空态；
- 单实例是当前部署假设；多实例需要 DB 抢占或消息队列，写入后续 ADR。

### 2.4 数据与迁移

- 一服务一 schema，不跨库 JOIN、不建物理外键（已有）；
- 新结构必须同时进入 `backend/deploy/mysql/init/` 和 `backend/deploy/mysql/upgrade/`；
- 所有 `ALTER` 必须可重复执行（查 `information_schema` 或迁移工具）；
- 目标方案是 Flyway/Liquibase；在引入前，`upgrade/` 必须有按版本命名的脚本和 README 执行顺序；
- 不允许只改 `init` 让老库靠手工补列。

### 2.5 前端状态与错误

- 每个数据页必须有 `loading / empty / error` 三态；
- 错误态显示“加载失败 + 重试”，不能把失败渲染成空数据；
- 403 显示后端 message，不再显示“网络异常”；
- 角色入口：学生看不到用户管理/AI 全局配置；管理员可看到；
- 业务写按钮不做角色隐藏（数据所有权由后端保证），但失败要可解释。

### 2.6 测试与合并门禁

必须有的测试层：

1. **单元测试**：判分、排期、Schema、normalizer（已有 43 个）；
2. **权限矩阵测试**：学生本人 / 学生他人 / 管理员本人 / 管理员他人，至少覆盖课程、题目、资料；
3. **task 生命周期测试**：创建、复用、成功、失败、重启恢复；
4. **迁移测试**：空库执行 init + 老库执行 upgrade；
5. **E2E**：登录、学生建课/建题/交卷、未审核题拦截、管理员禁用。

合并门禁：

- 后端 `mvn test`；
- 前端 `vue-tsc` + build；
- 权限矩阵测试和迁移测试通过；
- E2E 至少 nightly 或 PR 标签触发；未进 CI 前，PR 模板要求贴本地 17/17 证据。

## 2.7 当前实现进度（2026-12-04）

| 项 | 状态 |
|---|---|
| `UserContext` 区分 actor / contentOwner，网关透传并剥离非管理员头 | ✅ |
| 课程/章节/资料/知识点/真题/考核方案按 contentOwner 归属 | ✅ |
| 题库 CRUD/生成/导入/审核按 contentOwner 归属 | ✅ |
| 内容/练习服务内容模式审计表 | ✅ |
| 管理员内容模式前端入口、横幅、退出 | ✅ |
| `token_version` + Redis 校验，禁用/改角色即时失效 | ✅ |
| 资料上传只落文件并创建 `MATERIAL_PARSE` 任务，前端轮询状态 | ✅ |
| 交卷/Review/CourseAssessment 的远程调用已移出长事务 | ✅ |
| AI 解析/出题/判分迁到 `/api/internal/ai/**`，仅内部 token 可调 | ✅ |
| practice→content 的 knowledge/exam Feign 已改 record 合同；content 的 weighted 也返回 `ExamFrequency` | ✅ |
| 前端 `http` 泛型化，账号/课程/资料/题目/复习/自测/AI 配置有返回类型 | ✅ |
| 通知返回 `NotificationVO`；contract 字段快照测试 | ✅ |
| CI integration：起中间件/服务，跑权限矩阵 + E2E | ✅ |
| 手动 AI 页面解析改为 `PAGE_AI_PARSE` 任务，前端轮询 | ✅ |
| 内容模式组卷/交卷/复习只读 | ⏳ 未实现；当前仍用管理员自己的数据 |
| 目标 owner 存在性/禁用校验 | ✅ 网关调 user-service `/api/internal/users/{id}/active` |
| 权限矩阵集成测试 | ✅ `scripts/permission-matrix.mjs`（9 项，需服务运行） |

## 3. 后果

### 正面

- 学生核心链路不再被管理员校验误锁；
- 管理员可以显式进入他人内容空间，但不会把个人工作区混成“全库视图”；
- 跨用户操作有审计，能回答“谁改了谁的数据”；
- 长 AI 调用不再占请求线程/数据库连接；
- 新增接口有矩阵和测试可对照，减少“修一个冒一个”。

### 代价

- 需要给 `sys_user` 加 `token_version`，网关接入 Redis；
- 需要新增内容模式请求头、effectiveOwner 解析、审计表和前端切换入口；
- 资料上传/解析需要前端轮询状态；
- 真题导入要增加 task 类型；
- 旧库需要升级脚本和一次数据回填；
- 内容模式的越权/审计测试必须覆盖，否则风险高于原来的“管理员什么都看不到”。

## 4. 实施顺序

1. **冻结本 ADR**：管理员采用“显式内容模式”，token 撤销采用版本号方案；
2. 写权限矩阵测试（先红后绿），覆盖学生本人/他人、管理员本人/内容模式；
3. 实现内容模式：请求头、effectiveOwner、审计表、前端横幅（#158）；
4. 实现 token_version + 网关校验（#150）；
5. 统一 task：资料解析异步、真题导入异步（#151）；
6. 前端三态与错误重试（#152）；
7. 并发交卷幂等（#153）；
8. 迁移目录 + 集成/E2E 门禁（#154）；
9. 性能优化（#155）。

## 5. 非目标

- 不做课程共享/班级/教师角色；
- 不做多租户；
- 不做 OCR 真引擎；
- 不做管理员“代答/代考”，内容模式只管理内容；
- 不引入消息队列（当前单实例；多实例另立 ADR）。
