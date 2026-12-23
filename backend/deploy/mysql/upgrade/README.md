# 已有库升级

全新库不要执行本目录：直接 `docker compose up -d mysql`，MySQL 首次启动会按文件名顺序执行 `../init/*.sql`。

已有数据升级才按版本执行本目录的 `V日期__描述.sql`，不要重跑 `init/01~28`。

## 当前迁移清单

按文件名顺序执行；同一日期内按名称排序。

| 版本 | 内容 | 对应 init |
|---|---|---|
| `V20261205__admin_content_audit_and_token_version.sql` | 内容/练习审计表、`sys_user.token_version` | 25、26、27 |
| `V20261207__ai_config_profiles.sql` | AI 多方案配置 | 19 |
| `V20261207__generation_task.sql` | 章节题目生成任务 | 27 |
| `V20261207__material_source_type.sql` | 资料类型/优先级 | 03 |
| `V20261208__ai_config_user.sql` | AI 配置按用户隔离 | 19 |
| `V20261208__attempt_user_answer.sql` | 作答保存用户答案，供错题导出 | 11 |
| `V20261208__generation_plan.sql` | 课程级生成计划/断点续跑 | 28 |
| `V20261208__material_page_chapter.sql` | 教材页归属章节 | 05 |
| `V20261208__task_chapter.sql` | 知识点任务按章节去重 | 10 |
| `V20261208__user_profile.sql` | 邮箱、头像列 | 01 |
| `V20261223__question_material_backfill.sql` | 修复自动出题把题目来源资料写成 1 的历史数据（可重复执行） | 38 |
| `V20261224__learning_source_scope.sql` | 资料来源三态、老师范围、真实考题来源/选项/解析 | 03、16 |
| `V20261225__text_page_parse_status.sql` | 回填旧 TXT/MD 页面解析状态 | 05 |
| `V20261226__prediction_coverage.sql` | 预测卷保存老师范围/大纲知识点覆盖快照 | 37 |

> 迁移脚本不是全部可重复执行。执行前先 `SHOW COLUMNS`/`SHOW TABLES` 核对，失败时按报错定位，不要盲目重跑。

## 执行

容器名是 **`study-loop-mysql`**（不是 `cmmr-mysql`）。

先备份五个库：

```bash
docker exec study-loop-mysql mysqldump -uroot -p*** \
  --databases study_auth study_course study_review study_insight study_ai \
  > backup-before-upgrade.sql
```

再逐个复制并执行缺失的迁移：

```bash
docker cp V20261208__user_profile.sql study-loop-mysql:/tmp/
docker exec study-loop-mysql sh -c \
  'mysql -uroot -p*** --default-character-set=utf8mb4 < /tmp/V20261208__user_profile.sql'
```

执行前可先查是否已经加过：

```bash
docker exec study-loop-mysql mysql -uroot -p*** \
  -e "SHOW COLUMNS FROM study_auth.sys_user LIKE 'email';"
```

## 约定

- 文件名：`VyyyyMMdd__snake_case.sql`，按日期递增。
- 新迁移尽量幂等：建表用 `CREATE TABLE IF NOT EXISTS`，加列/索引前查 `information_schema`。
- 不删除旧列、不改已有列类型；破坏性变更另开版本并写回滚说明。
- 每个版本必须在空库 init 和旧库 upgrade 各跑一次，并在 PR 里贴结果。
- 长期目标是 Flyway/Liquibase；在引入前，本目录是事实来源。
