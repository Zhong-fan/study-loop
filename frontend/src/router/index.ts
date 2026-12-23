import { createRouter, createWebHashHistory, RouteRecordRaw } from 'vue-router';
import { hasSession } from '@/utils/session';
// 关掉浏览器的滚动恢复，避免登录后沿用上一页的滚动位置
if ('scrollRestoration' in history) {
    history.scrollRestoration = 'manual';
}
import NProgress from 'nprogress';
import 'nprogress/nprogress.css';

/**
 * 路由表。
 *
 * 原模板用 permiss 字段做按钮级权限，我们这个项目只有一个角色，
 * 所以只保留"有没有登录"这一层判断。
 */
const routes: RouteRecordRaw[] = [
    {
        path: '/',
        redirect: () => hasSession() ? '/dashboard' : '/login'
    },
    {
        path: '/',
        name: 'Home',
        component: () => import('../views/home.vue'),
        children: [
            {
                path: '/dashboard',
                name: 'dashboard',
                meta: { title: '首页' },
                component: () => import('../views/dashboard.vue')
            },
            {
                path: '/practice',
                name: 'practice',
                meta: { title: '做题' },
                component: () => import('../views/practice.vue')
            },
            {
                path: '/profile',
                name: 'profile',
                meta: { title: '个人资料' },
                component: () => import('../views/profile.vue')
            },
            {
                path: '/tools',
                redirect: '/dashboard'
            },
            {
                path: '/courses',
                name: 'courses',
                meta: { title: '课程' },
                component: () => import('../views/courses.vue')
            },
            {
                path: '/chapters',
                name: 'chapters',
                meta: { title: '章节与资料' },
                component: () => import('../views/chapters.vue')
            },
            {
                path: '/wrong-book',
                name: 'wrong-book',
                meta: { title: '错题本' },
                component: () => import('../views/wrong-book.vue')
            },
            {
                path: '/questions',
                name: 'questions',
                meta: { title: '题库' },
                component: () => import('../views/questions.vue')
            },
            {
                path: '/exam-self-review/:examId',
                name: 'exam-self-review',
                meta: { title: '真题整卷自评' },
                component: () => import('../views/exam-self-review.vue')
            },
            {
                path: '/quiz',
                name: 'quiz',
                meta: { title: '自测' },
                component: () => import('../views/quiz.vue')
            },
            {
                path: '/ai',
                name: 'ai',
                meta: { title: 'AI 出题' },
                component: () => import('../views/ai.vue')
            },
            {
                path: '/calendar',
                name: 'calendar',
                meta: { title: '复习日历' },
                component: () => import('../views/calendar.vue')
            },
            {
                path: '/stats',
                name: 'stats',
                meta: { title: '统计' },
                component: () => import('../views/stats.vue')
            },
            {
                path: '/predict',
                name: 'predict',
                meta: { title: '预测卷' },
                component: () => import('../views/predict.vue')
            },
            {
                path: '/exams',
                name: 'exams',
                meta: { title: '真题' },
                component: () => import('../views/exams.vue')
            },
            {
                path: '/manual',
                name: 'manual',
                meta: { title: '使用手册' },
                component: () => import('../views/manual.vue')
            },
            {
                path: '/ai-settings',
                name: 'ai-settings',
                meta: { title: '设置' },
                component: () => import('../views/ai-settings.vue')
            },
            {
                path: '/admin',
                name: 'admin',
                meta: { title: '用户管理' },
                component: () => import('../views/admin.vue')
            }
        ]
    },
    {
        path: '/login',
        meta: { title: '登录', noAuth: true },
        component: () => import('../views/pages/login.vue')
    },
    {
        path: '/register',
        meta: { title: '注册', noAuth: true },
        component: () => import('../views/pages/login.vue')
    },
    { path: '/:path(.*)', redirect: '/dashboard' }
];

const router = createRouter({
    history: createWebHashHistory(),
    routes,
    // 切换页面回到顶部，避免长页面残留滚动位置
    scrollBehavior: () => ({ left: 0, top: 0 })
});

router.beforeEach((to, _from, next) => {
    NProgress.start();
    const loggedIn = hasSession();

    if (!loggedIn && to.meta.noAuth !== true) {
        next('/login');
    } else if (loggedIn && (to.path === '/login' || to.path === '/register')) {
        next('/dashboard');
    } else {
        next();
    }
});

router.onError(() => NProgress.done());

router.afterEach((to, _from, failure) => {
    NProgress.done();
    if (failure) return;
    const pageTitle = typeof to.meta.title === 'string' ? to.meta.title : '';
    document.title = pageTitle ? `${pageTitle} · CMMR` : 'CMMR · 课程资料管理与错题复习';
    // hash 路由下 scrollBehavior 偶发不生效，这里再兜底一次
    requestAnimationFrame(() => window.scrollTo(0, 0));
});

export default router;
