# CMMR 前端

课程资料管理与错题复习系统的前端，Vue 3 + Element Plus + Vite + TypeScript。

## 跑起来

```bash
npm ci
npm run dev      # http://127.0.0.1:5173
```

开发服务器和预览服务器都把 `/api` 转发到网关 `http://127.0.0.1:10080`。首次部署按[部署手册](../docs/deployment.md)启动 MySQL、Nacos、Redis 和后端服务。访问根地址时，访客进入登录页，有效会话进入首页。

## 学习工作台

桌面端使用左侧导航，手机端从左上角打开菜单。页头显示当前页面名称，返回上一页使用浏览器后退。「做题」保留练习、预测题和真题三种模式。「使用手册」可从侧栏或头像菜单打开。

首页可新建课程、上传资料、查看学习日历。已有课程时，首页提供「开始练习」入口。下图使用空库，昵称已匿名化。

| 视口 | 改版前 | 改版后 |
| --- | --- | --- |
| 桌面 | [1440px](../docs/images/workspace/before-1440.jpg) | [1440px](../docs/images/workspace/after-1440.jpg) |
| 手机 | [390px](../docs/images/workspace/before-390.jpg) | [390px](../docs/images/workspace/after-390.jpg) |

## 页面

| 路由 | 页面 | 说明 |
| --- | --- | --- |
| `/login` | 登录 | 登录 / 注册 |
| `/dashboard` | 今日复习 | 逐题作答，客观题自动判分，主观题自评 |
| `/courses` | 课程与资料 | 课程、章节、上传下载、PDF 逐页文字与文档内搜索、划词出题 |
| `/questions` | 题库 | 筛选、新建、删除 |
| `/quiz` | 自测 | 随机组卷、交卷判分 |
| `/stats` | 统计 | 总览、薄弱章节、趋势 |

## 目录

```
src/
├─ api/index.ts        所有后端接口，一个文件看完
├─ utils/request.ts    axios 封装：带 token、拆 Result、统一报错
├─ router/index.ts     静态路由 + 登录守卫
├─ components/         布局：header / sidebar / tabs / menu
├─ store/              sidebar / tabs / theme
└─ views/              6 个页面
```

## 约定

- 接口统一返回 `{ code, message, data }`，`code = 0` 为成功；`request.ts` 已经把 `data` 拆出来，页面里 `await getCourses()` 拿到的就是数据。
- 新增页面：在 `views/` 建 `.vue` → 在 `router/index.ts` 加路由 → 在 `components/menu.ts` 加菜单项。

## 来源

界面骨架来自 [vue-manage-system](https://github.com/lin-xin/vue-manage-system)（MIT License，Copyright © 2019-present lin-xin），保留了它的布局、菜单、标签页与请求封装；路由、接口层和全部业务页面为本项目改写。
