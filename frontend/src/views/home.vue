<template>
    <div class="app-ui flex h-screen overflow-hidden bg-canvas font-sans text-ink">
        <a href="#main-content" class="sr-only focus:not-sr-only focus:absolute focus:left-3 focus:top-3 focus:z-50 focus:rounded-md focus:bg-surface focus:px-3 focus:py-2 focus:text-sm focus:text-ink focus:shadow">
            跳到主要内容
        </a>

        <!-- 桌面侧栏 -->
        <aside class="study-sidebar hidden shrink-0 flex-col border-r border-line bg-surface-2 transition-[width] duration-200 md:flex" :class="layout.sidebarCollapsed ? 'md:w-[72px]' : 'md:w-[240px]'">
            <div class="wordmark" :class="{ compact: layout.sidebarCollapsed }">
                <BookOpenIcon aria-hidden="true" /><span v-if="!layout.sidebarCollapsed">CMMR</span>
            </div>
            <nav aria-label="主导航" class="relative flex flex-col gap-1 px-3 py-3">
                <template v-for="item in NAV_ITEMS" :key="item.to">
                    <RouterLink
                        :to="item.to"
                        class="nav-link relative z-10 flex items-center gap-3 rounded-lg px-3.5 py-2.5 text-[15px] no-underline outline-none transition-colors focus-visible:ring-2 focus-visible:ring-focus"
                        :title="layout.sidebarCollapsed ? item.label : undefined"
                        :aria-label="layout.sidebarCollapsed ? item.label : undefined"
                        :aria-current="isItemActive(item) ? 'page' : undefined"
                        :class="[
                            isItemActive(item) ? 'active font-medium text-ink-blue' : 'text-ink hover:bg-surface',
                            layout.sidebarCollapsed ? 'justify-center !px-2' : ''
                        ]"
                        @click="item.children?.length && (openGroups[item.to] = true)"
                    >
                        <component
                            :is="item.icon"
                            class="size-[18px] shrink-0"
                            :class="isItemActive(item) ? 'active text-ink-blue' : 'text-ink-muted'"
                        />
                        <span v-if="!layout.sidebarCollapsed">{{ item.label }}</span>
                    </RouterLink>
                    <div v-if="!layout.sidebarCollapsed && item.children?.length && isGroupOpen(item)" class="nav-children">
                        <RouterLink
                            v-for="child in item.children"
                            :key="child.to"
                            :to="child.to"
                            class="nav-child"
                            :class="{ active: isActive(child.to) }"
                            :aria-current="isActive(child.to) ? 'page' : undefined"
                        >{{ child.label }}</RouterLink>
                    </div>
                </template>
            </nav>

            <div class="mt-auto px-3 py-3">
                <RouterLink class="sidebar-guide" to="/manual" aria-label="使用手册">
                    <FileTextIcon class="size-4" />
                    <span v-if="!layout.sidebarCollapsed">使用手册</span>
                </RouterLink>
                <button type="button" class="collapse-button" :title="layout.sidebarCollapsed ? '展开侧栏' : '收起侧栏'" :aria-label="layout.sidebarCollapsed ? '展开侧栏' : '收起侧栏'" @click="layout.toggleSidebar">
                    <PanelLeftOpenIcon v-if="layout.sidebarCollapsed" class="size-4" />
                    <PanelLeftCloseIcon v-else class="size-4" />
                    <span v-if="!layout.sidebarCollapsed">收起侧栏</span>
                </button>
            </div>
        </aside>

        <!-- 主列 -->
        <div class="flex min-w-0 flex-1 flex-col">
            <header class="study-header flex h-16 shrink-0 items-center justify-between border-b border-line bg-surface px-5 md:px-7">
                <div class="flex min-w-0 items-center gap-2.5">
                    <button type="button" class="mobile-menu-button md:hidden" aria-label="打开菜单" @click="layout.openMobileDrawer">
                        <MenuIcon class="size-5" />
                    </button>
                    <span class="page-title truncate">{{ pageTitle }}</span>
                </div>
                <div class="flex items-center gap-2">
                    <div class="relative">
                        <button
                            type="button"
                            class="relative rounded-md p-1.5 text-ink-muted outline-none hover:bg-surface-2 hover:text-ink focus-visible:ring-2 focus-visible:ring-focus"
                            aria-label="站内信"
                            :aria-expanded="noticeOpen"
                            @click="toggleNotices"
                        >
                            <BellIcon class="size-4" />
                            <span v-if="unread > 0" class="absolute -right-0.5 -top-0.5 grid min-w-4 place-items-center rounded-full bg-danger px-1 text-[10px] leading-4 text-white">
                                {{ unread > 99 ? '99+' : unread }}
                            </span>
                        </button>
                        <div v-if="noticeOpen" class="notice-panel absolute right-0 top-9 z-50 w-80 overflow-hidden rounded-xl border border-line bg-surface shadow-xl">
                            <div class="flex items-center justify-between border-b border-line-soft px-3 py-2.5">
                                <span class="text-xs font-medium text-ink">消息</span>
                                <button type="button" class="text-xs text-brand hover:underline" @click="readAll">全部已读</button>
                            </div>
                            <p v-if="!notices.length" class="px-3 py-8 text-center text-xs text-ink-muted">暂无消息</p>
                            <div v-for="item in notices" :key="item.id" class="border-b border-line-soft px-3 py-2.5 last:border-0" :class="item.readAt ? '' : 'bg-brand-soft/40'">
                                <div class="text-xs font-medium text-ink">{{ item.title }}</div>
                                <div class="mt-1 text-xs leading-relaxed text-ink-muted">{{ item.content }}</div>
                            </div>
                            <button
                                v-if="notices.length < noticeTotal"
                                type="button"
                                class="w-full px-3 py-2 text-xs text-brand hover:bg-surface-2 disabled:opacity-50"
                                :disabled="noticeLoading"
                                @click="loadNotices(true)"
                            >
                                加载更多（{{ notices.length }}/{{ noticeTotal }}）
                            </button>
                        </div>
                    </div>
                    <el-dropdown trigger="click" @command="handleUserCommand">
                        <button type="button" class="header-user" title="用户菜单">
                            <span class="header-avatar">
                                <img v-if="user.avatar" :src="user.avatar" alt="" />
                                <template v-else>{{ initials }}</template>
                            </span>
                            <span class="hidden max-w-28 truncate text-xs font-medium text-ink sm:block">{{ displayName }}</span>
                            <ChevronDownIcon class="hidden size-3 text-ink-subtle sm:block" />
                        </button>
                        <template #dropdown>
                            <el-dropdown-menu>
                                <el-dropdown-item command="profile">个人资料</el-dropdown-item>
                                <el-dropdown-item command="manual">使用手册</el-dropdown-item>
                                <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
                            </el-dropdown-menu>
                        </template>
                    </el-dropdown>
                </div>
            </header>

            <div v-if="contentOwnerName" class="flex items-center justify-between gap-3 border-b border-warn/30 bg-warn-soft px-4 py-2 text-xs text-warn">
                <span>正在以学员「{{ contentOwnerName }}」的内容空间操作；写操作会记入管理员审计。</span>
                <button type="button" class="shrink-0 rounded border border-warn/30 px-2 py-1 hover:bg-surface" @click="exitContentMode">退出内容模式</button>
            </div>

            <main id="main-content" tabindex="-1" class="min-h-0 flex-1 overflow-y-auto p-5 pb-24 outline-none md:p-8 md:pb-8">
                <AiSetupBanner />
                <router-view v-slot="{ Component }">
                    <component :is="Component" v-bind="route.name === 'dashboard' ? { name: displayName } : {}" />
                </router-view>
            </main>
        </div>

        <!-- 移动端抽屉 -->
        <div v-if="layout.mobileDrawerOpen" class="fixed inset-0 z-40 md:hidden">
            <div class="absolute inset-0 bg-black/35" @click="layout.closeMobileDrawer"></div>
            <aside class="drawer-panel absolute inset-y-0 left-0 flex w-[280px] flex-col bg-surface shadow-2xl">
                <div class="flex items-center justify-between border-b border-line px-4 py-4">
                    <span class="text-xl font-semibold tracking-tight text-brand">CMMR</span>
                    <button type="button" class="rounded-md p-2 text-ink-muted hover:bg-surface-2" aria-label="关闭菜单" @click="layout.closeMobileDrawer">
                        <XIcon class="size-5" />
                    </button>
                </div>
                <nav class="flex flex-1 flex-col gap-1 overflow-y-auto px-3 py-3" aria-label="移动端导航">
                    <template v-for="item in NAV_ITEMS" :key="item.to">
                        <button v-if="item.children?.length" type="button" class="drawer-link w-full" :class="{ active: isItemActive(item) }" @click="openGroups[item.to] = !isGroupOpen(item)">
                            <component :is="item.icon" class="size-[18px]" />
                            <span class="flex-1 text-left">{{ item.label }}</span>
                            <ChevronDownIcon class="size-4 transition-transform" :class="{ 'rotate-180': isGroupOpen(item) }" />
                        </button>
                        <RouterLink v-else :to="item.to" class="drawer-link" :class="{ active: isItemActive(item) }" @click="layout.closeMobileDrawer()">
                            <component :is="item.icon" class="size-[18px]" />
                            <span>{{ item.label }}</span>
                        </RouterLink>
                        <RouterLink v-for="child in (isGroupOpen(item) ? item.children : [])" :key="child.to" :to="child.to" class="drawer-child" :class="{ active: isActive(child.to) }" @click="layout.closeMobileDrawer">
                            {{ child.label }}
                        </RouterLink>
                    </template>
                </nav>
            </aside>
        </div>
    </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch, type Component } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { getNotifications, getProfile, markNotificationsRead } from '@/api';
import AiSetupBanner from '@/components/ai-setup-banner.vue';
import { useLayoutStore } from '@/store/layout';
import { clearSession } from '@/utils/session';
import {
    ArchiveIcon,
    BarChart3Icon,
    CalendarDaysIcon,
    BellIcon,
    BookOpenIcon,
    LayoutDashboardIcon,
    SettingsIcon,
    FileTextIcon,
    ListChecksIcon,
    SparklesIcon,
    TargetIcon,
    MenuIcon,
    ChevronDownIcon,
    PanelLeftCloseIcon,
    PanelLeftOpenIcon,
    XIcon,
    TriangleAlertIcon,
    ZapIcon
} from '@lucide/vue';

const route = useRoute();
const router = useRouter();
const layout = useLayoutStore();
const contentOwnerName = ref('');

const handleUserCommand = (command: string) => {
    if (command === 'profile') {
        router.push('/profile');
    } else if (command === 'manual') {
        router.push('/manual');
    } else if (command === 'logout') {
        logout();
    }
};

const syncContentOwner = () => {
    const user = JSON.parse(localStorage.getItem('user') || '{}');
    contentOwnerName.value = user.role === 'ADMIN' ? (localStorage.getItem('contentOwnerName') || '') : '';
};

const exitContentMode = () => {
    localStorage.removeItem('contentOwnerId');
    localStorage.removeItem('contentOwnerName');
    contentOwnerName.value = '';
    router.push('/admin');
};

const noticeOpen = ref(false);
const notices = ref<any[]>([]);
const unread = ref(0);
const noticePage = ref(1);
const noticeTotal = ref(0);
const noticeLoading = ref(false);

const loadNotices = async (append = false) => {
    noticeLoading.value = true;
    const target = append ? noticePage.value + 1 : 1;
    try {
        const data = await getNotifications(target, 10);
        notices.value = append ? [...notices.value, ...(data.items || [])] : data.items || [];
        unread.value = data.unread || 0;
        noticeTotal.value = data.total || 0;
        noticePage.value = target;
    } catch {
        // 后端不可用时不打断主页面
    } finally {
        noticeLoading.value = false;
    }
};

const toggleNotices = async () => {
    noticeOpen.value = !noticeOpen.value;
    if (noticeOpen.value) {
        await loadNotices();
    }
};

const readAll = async () => {
    await markNotificationsRead();
    await loadNotices();
};


const userVersion = ref(0);
const user = computed(() => {
    userVersion.value;
    try {
        return JSON.parse(localStorage.getItem('user') || '{}');
    } catch {
        return {};
    }
});
const displayName = computed(() => user.value.nickname || user.value.username || '未登录');
const roleLabel = computed(() => user.value.role === 'ADMIN' ? '管理员' : '学生');
const initials = computed(() => (displayName.value || 'C').slice(0, 1).toUpperCase());
const pageTitle = computed(() => (route.meta.title as string) || '');

watch(() => route.path, () => {
    layout.closeMobileDrawer();
    syncContentOwner();
    noticeOpen.value = false;
}, { immediate: true });
watch(() => route.path, () => {
    for (const item of ALL_NAV_ITEMS) {
        if (item.children?.length && !item.children.some((child) => isActive(child.to))) {
            openGroups.value[item.to] = false;
        }
    }
});

const syncUser = () => {
    userVersion.value += 1;
};

const loadProfile = async () => {
    try {
        const data = await getProfile();
        const cached = JSON.parse(localStorage.getItem('user') || '{}');
        localStorage.setItem('user', JSON.stringify({
            ...cached,
            nickname: data.nickname || cached.nickname,
            avatar: data.avatar || cached.avatar
        }));
        syncUser();
    } catch {
        // 顶栏头像失败不阻塞页面
    }
};

onMounted(() => {
    loadProfile();
    window.addEventListener('profile-updated', syncUser);
    loadNotices();
});
onBeforeUnmount(() => {
    window.removeEventListener('profile-updated', syncUser);
});

interface NavItem {
    to: string;
    label: string;
    icon: Component;
    children?: { to: string; label: string }[];
}

const ALL_NAV_ITEMS: NavItem[] = [
    { to: '/dashboard', label: '首页', icon: LayoutDashboardIcon },
    { to: '/courses', label: '课程', icon: BookOpenIcon },
    { to: '/chapters', label: '章节与资料', icon: ListChecksIcon },
    { to: '/practice', label: '做题', icon: ZapIcon },
    { to: '/questions', label: '题库', icon: ArchiveIcon },
    { to: '/ai', label: 'AI 出题', icon: SparklesIcon },
    { to: '/stats', label: '统计', icon: BarChart3Icon },
    { to: '/calendar', label: '复习日历', icon: CalendarDaysIcon },
    {
        to: '/ai-settings', label: '设置', icon: SettingsIcon,
        children: [
            { to: '/ai-settings', label: 'AI 设置' },
            { to: '/admin', label: '用户管理' }
        ]
    }
];

// 内容模式只管理内容；练习/错题/统计仍属于管理员自己的数据
const NAV_ITEMS = computed(() => {
    let items = ALL_NAV_ITEMS;
    if (user.value.role !== 'ADMIN') {
        items = items
            .filter((item) => item.to !== '/admin')
            .map((item) => item.children
                ? { ...item, children: item.children.filter((child) => child.to !== '/admin') }
                : item);
    }
    if (!contentOwnerName.value) {
        return items;
    }
    const blocked = new Set(['/practice', '/stats', '/quiz', '/predict', '/admin']);
    return items.filter((item) => !blocked.has(item.to));
});

function isActive(to: string) {
    return route.path === to || route.path.startsWith(to + '/');
}

function isItemActive(item: NavItem) {
    if (item.to === '/practice' && ['/quiz', '/exams', '/predict'].includes(route.path)) return true;
    return isActive(item.to) || Boolean(item.children?.some((child) => isActive(child.to)));
}

const openGroups = ref<Record<string, boolean>>({});
const isGroupOpen = (item: NavItem) => {
    if (!item.children?.length) return false;
    return item.children.some((child) => isActive(child.to)) || Boolean(openGroups.value[item.to]);
};

function logout() {
    layout.closeMobileDrawer();
    clearSession();
    router.push('/login');
}

onMounted(() => {
    window.scrollTo(0, 0);
});
</script>

<style scoped>
.collapse-button {
    display: flex;
    width: 100%;
    align-items: center;
    gap: 8px;
    border-radius: 8px;
    padding: 8px 10px;
    color: inherit;
    font-size: 12px;
    transition: background 150ms, color 150ms;
}
.collapse-button:hover {
    background: var(--color-surface);
    color: var(--color-ink);
}
.mobile-menu-button {
    display: grid;
    width: 34px;
    height: 34px;
    place-items: center;
    border-radius: 8px;
    color: var(--color-ink-muted);
}
.mobile-menu-button:hover {
    background: var(--color-surface-2);
    color: var(--color-ink);
}
@media (min-width: 768px) {
    .mobile-menu-button {
        display: none;
    }
}
.drawer-link {
    display: flex;
    align-items: center;
    gap: 10px;
    border-radius: 8px;
    padding: 9px 12px;
    color: var(--color-ink);
    font-size: 14px;
    text-decoration: none;
}
.drawer-link:hover,
.drawer-link.active {
    background: var(--color-brand-soft);
    color: var(--color-ink-blue);
}
.drawer-child {
    display: block;
    margin-left: 34px;
    border-radius: 6px;
    padding: 6px 10px;
    color: var(--color-ink-muted);
    font-size: 13px;
    text-decoration: none;
}
.drawer-child.active {
    color: var(--color-brand);
    font-weight: 600;
}
.nav-children {
    display: flex;
    flex-direction: column;
    gap: 2px;
    margin: 2px 0 4px 28px;
}

.nav-child {
    border-radius: 6px;
    padding: 6px 12px;
    color: inherit;
    font-size: 13px;
    text-decoration: none;
    transition: color 150ms, background 150ms;
}
.sidebar-user {
    display: flex;
    justify-content: flex-start;
    min-width: 0;
    flex: 1;
    align-items: center;
    gap: 10px;
    border-radius: 8px;
    padding: 3px;
    text-align: left;
    transition: background 150ms;
}
.sidebar-user:hover {
    background: var(--color-surface);
}
.sidebar-avatar,
.header-avatar {
    display: grid;
    flex: none;
    place-items: center;
    overflow: hidden;
    border-radius: 50%;
    background: var(--color-brand-soft);
    color: var(--color-ink-blue);
    font-weight: 600;
}
.sidebar-avatar {
    width: 32px;
    height: 32px;
    font-size: 12px;
}
.header-avatar {
    width: 28px;
    height: 28px;
    font-size: 11px;
}
.sidebar-avatar img,
.header-avatar img {
    width: 100%;
    height: 100%;
    object-fit: cover;
}
.header-user {
    display: flex;
    align-items: center;
    gap: 7px;
    border-radius: 999px;
    padding: 4px 6px 4px 4px;
    outline: none;
}
.header-user:hover {
    background: var(--color-surface-2);
}
.nav-indicator {
    position: absolute;
    left: 12px;
    right: 12px;
    top: 0;
    border-radius: 8px;
    background: var(--color-brand-soft);
    transition: transform 380ms cubic-bezier(0.32, 0.72, 0, 1),
        height 380ms cubic-bezier(0.32, 0.72, 0, 1),
        opacity 160ms ease;
    pointer-events: none;
}
.mobile-indicator {
    position: absolute;
    left: 0;
    top: 0;
    height: 2px;
    border-radius: 2px;
    background: var(--color-brand);
    transition: transform 380ms cubic-bezier(0.32, 0.72, 0, 1),
        width 380ms cubic-bezier(0.32, 0.72, 0, 1),
        opacity 160ms ease;
    pointer-events: none;
}
@media (prefers-reduced-motion: reduce) {
    .nav-indicator,
    .mobile-indicator {
        transition: opacity 150ms linear;
    }
}
</style>
