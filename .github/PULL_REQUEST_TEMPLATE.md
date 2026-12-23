## Problem

<!-- 修复什么问题，链接 issue：Fixes #123 -->

## Solution

<!-- 改了什么，为什么这样改；不要只写“优化” -->

## Type of Change

- [ ] Bug fix
- [ ] New feature
- [ ] Refactoring
- [ ] Documentation
- [ ] Other

## Verification

<!-- 贴真实命令和结果，不要只写“测试通过” -->

```text
mvn -B -f backend/pom.xml install
cd frontend && npm run build
npm run test:e2e
```

- [ ] 后端构建通过
- [ ] 前端构建通过
- [ ] Playwright 通过（当前 17 项）
- [ ] 390 / 1440 无横向溢出
- [ ] 失败路径已验证
- [ ] `prefers-reduced-motion` 下无位移（涉及动效时）

## Screenshots

<!-- UI 改动前后各一张；没有就写“无” -->

## Checklist

- [ ] 已关联 issue，一个 PR 只解决一个 issue
- [ ] 没有新增依赖或改路由（如有，已在 issue 中确认）
- [ ] 没有提交 `.env`、密钥、构建产物、日志
- [ ] 使用真实数据；没有假成功、假按钮
- [ ] 来源标签 / evidence / 空状态符合 [DESIGN.md](../DESIGN.md)
- [ ] 文档或迁移脚本已同步
