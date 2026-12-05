# 已有库升级

全新库继续用 `../init/`（MySQL 容器首次启动会按文件名顺序执行）。

已有库升级按版本执行本目录的 `V日期__描述.sql`，不要直接重跑 `init/01~13`。

## 当前版本

| 版本 | 内容 | 对应 init |
|---|---|---|
| `V20261205__admin_content_audit_and_token_version.sql` | 内容/练习审计表、`sys_user.token_version` | 25、26、27 |

## 执行

```bash
docker cp V20261205__admin_content_audit_and_token_version.sql cmmr-mysql:/tmp/
docker exec cmmr-mysql bash -c "mysql -uroot -p*** --default-character-set=utf8mb4 < /tmp/V20261205__admin_content_audit_and_token_version.sql"
```

从更早版本升级（没有 21~24 的列）时，先按 `../init/README.md` 依次执行 `21`~`27`，再执行本目录的版本脚本；这些脚本都使用 `information_schema` 判断，可重复执行。

## 约定

- 文件名：`VyyyyMMdd__snake_case.sql`，按日期递增。
- 只做幂等 DDL/DML：`CREATE TABLE IF NOT EXISTS`，加列/索引前查 `information_schema`。
- 不删除旧列、不改已有列类型；破坏性变更另开版本并写回滚说明。
- 每个版本必须在空库 init 和旧库 upgrade 各跑一次，并在 PR 里贴结果。
- 长期目标是 Flyway/Liquibase；在引入前，本目录是事实来源。
