<template>
    <div class="app-ui flex h-screen overflow-hidden bg-canvas font-sans text-ink">
        <a href="#main-content" class="sr-only focus:not-sr-only focus:absolute focus:left-3 focus:top-3 focus:z-50 focus:rounded-md focus:bg-surface focus:px-3 focus:py-2 focus:text-sm focus:text-ink focus:shadow">
            跳到主要内容
        </a>

        <!-- 桌面侧栏 -->
        <aside class="hidden w-[240px] shrink-0 flex-col border-r border-line bg-surface-2 md:flex">
            <div class="flex items-center gap-3 px-5 pb-4 pt-6">
                <div class="grid size-10 shrink-0 place-items-center rounded-xl bg-brand shadow-sm">
                    <BookOpenIcon class="size-5 text-white" />
                </div>
                <div class="leading-tight">
                    <div class="text-xl font-semibold tracking-tight text-brand">CMMR</div>
                    <div class="text-[10px] font-medium tracking-[0.2em] text-ink-subtle">STUDY</div>
                </div>
            </div>

            <nav ref="desktopNav" aria-label="主导航" class="relative flex flex-col gap-1 px-3 py-3">
                <span class="nav-indicator" :style="desktopIndicator"></span>
                <RouterLink
                    v-for="item in NAV_ITEMS"
                    :key="item.to"
                    :to="item.to"
                    class="nav-link relative z-10 flex items-center gap-3 rounded-lg px-3.5 py-2.5 text-[15px] no-underline outline-none transition-colors focus-visible:ring-2 focus-visible:ring-focus" :aria-current="isActive(item.to) ? 'page' : undefined"
                    :class="isActive(item.to) ? 'active font-medium text-ink-blue' : 'text-ink hover:bg-surface'"
                >
                    <component
                        :is="item.icon"
                        class="size-[18px] shrink-0"
                        :class="isActive(item.to) ? 'active text-ink-blue' : 'text-ink-muted'"
                    />
                    <span>{{ item.label }}</span>
                </RouterLink>
            </nav>

            <div class="mt-auto border-t border-line-soft px-4 py-4">
                <div class="flex items-center gap-2.5">
                    <div class="grid size-8 shrink-0 place-items-center rounded-full bg-brand-soft text-xs font-semibold text-ink-blue">
                        {{ initials }}
                    </div>
                    <div class="min-w-0 flex-1">
                        <div class="truncate text-sm font-medium text-ink-strong">{{ displayName }}</div>
                        <div class="truncate text-xs text-ink-muted">学生</div>
                    </div>
                    <button
                        type="button"
                        class="rounded-sm p-1 text-ink-muted outline-none hover:text-danger focus-visible:ring-2 focus-visible:ring-focus"
                        title="退出登录"
                        aria-label="退出登录"
                        @click="logout"
                    >
                        <LogOutIcon class="size-4" />
                    </button>
                </div>
            </div>
        </aside>

        <!-- 主列 -->
        <div class="flex min-w-0 flex-1 flex-col">
            <header class="flex h-16 shrink-0 items-center justify-between border-b border-line bg-surface px-5 md:px-7">
                <div class="flex min-w-0 items-center gap-2.5">
                    <span class="text-base font-semibold tracking-tight text-brand md:hidden">CMMR</span>
                    <div id="page-title-slot" class="flex min-w-0 items-center"></div>
                    <span v-if="route.path !== '/practice'" class="hidden text-base font-medium text-ink md:block">{{ pageTitle }}</span>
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
                        <div v-if="noticeOpen" class="absolute right-0 top-9 z-50 w-80 overflow-hidden rounded-xl border border-line bg-surface shadow-xl">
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
                    <RouterLink
                        to="/tools"
                        class="rounded-md px-2 py-1 text-xs text-ink-muted no-underline hover:bg-surface-2 hover:text-ink"
                    >
                        资料与工具
                    </RouterLink>
                    <div class="grid size-7 place-items-center rounded-full bg-brand-soft text-[11px] font-semibold text-ink-blue md:hidden">
                        {{ initials }}
                    </div>
                </div>
            </header>

            <div v-if="contentOwnerName" class="flex items-center justify-between gap-3 border-b border-warn/30 bg-warn-soft px-4 py-2 text-xs text-warn">
                <span>正在以学员「{{ contentOwnerName }}」的内容空间操作；写操作会记入管理员审计。</span>
                <button type="button" class="shrink-0 rounded border border-warn/30 px-2 py-1 hover:bg-surface" @click="exitContentMode">退出内容模式</button>
            </div>

            <main id="main-content" tabindex="-1" class="min-h-0 flex-1 overflow-y-auto p-5 pb-24 outline-none md:p-8 md:pb-8">
                <router-view />
            </main>
        </div>

        <!-- 移动端底部导航 -->
        <nav ref="mobileNav" aria-label="底部导航" class="fixed inset-x-0 bottom-0 z-20 flex border-t border-line bg-surface/95 backdrop-blur md:hidden">
            <span class="mobile-indicator" :style="mobileIndicator"></span>
            <RouterLink
                v-for="item in NAV_ITEMS"
                :key="item.to"
                :to="item.to"
                class="mobile-link relative z-10 flex flex-1 flex-col items-center gap-0.5 py-2 text-[11px] no-underline" :aria-current="isActive(item.to) ? 'page' : undefined"
                :class="isActive(item.to) ? 'active text-ink-blue' : 'text-ink-muted'"
            >
                <component :is="item.icon" class="size-[18px]" />
                <span>{{ item.label }}</span>
            </RouterLink>
        </nav>
    </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch, type Component } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { getNotifications, markNotificationsRead } from '@/api';
import {
    ArchiveIcon,
    BarChart3Icon,
    BellIcon,
    BookOpenIcon,
    LayoutDashboardIcon,
    LogOutIcon,
    TriangleAlertIcon,
    ZapIcon
} from '@lucide/vue';

const route = useRoute();
const router = useRouter();
const contentOwnerName = ref('');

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


const user = computed(() => {
    try {
        return JSON.parse(localStorage.getItem('user') || '{}');
    } catch {
        return {};
    }
});
const displayName = computed(() => user.value.nickname || user.value.username || '未登录');
const initials = computed(() => (displayName.value || 'C').slice(0, 1).toUpperCase());
const pageTitle = computed(() => (route.meta.title as string) || '');

const desktopNav = ref<HTMLElement | null>(null);
const mobileNav = ref<HTMLElement | null>(null);
const desktopIndicator = ref<Record<string, string>>({ transform: 'translateY(0)', height: '0', opacity: '0' });
const mobileIndicator = ref<Record<string, string>>({ transform: 'translateX(0)', width: '0', opacity: '0' });

const measureNav = () => {
    nextTick(() => {
        const active = desktopNav.value?.querySelector<HTMLElement>('.nav-link.active');
        if (active) {
            desktopIndicator.value = {
                transform: `translateY(${active.offsetTop}px)`,
                height: `${active.offsetHeight}px`,
                opacity: '1'
            };
        } else {
            desktopIndicator.value = { ...desktopIndicator.value, opacity: '0' };
        }
        const mActive = mobileNav.value?.querySelector<HTMLElement>('.mobile-link.active');
        if (mActive) {
            mobileIndicator.value = {
                transform: `translateX(${mActive.offsetLeft}px)`,
                width: `${mActive.offsetWidth}px`,
                opacity: '1'
            };
        } else {
            mobileIndicator.value = { ...mobileIndicator.value, opacity: '0' };
        }
    });
};

watch(() => route.path, () => {
    syncContentOwner();
    noticeOpen.value = false;
    measureNav();
});
onMounted(() => {
    syncContentOwner();
    loadNotices();
    measureNav();
    window.addEventListener('resize', measureNav);
});
onBeforeUnmount(() => window.removeEventListener('resize', measureNav));

const ALL_NAV_ITEMS: { to: string; label: string; icon: Component }[] = [
    { to: '/dashboard', label: '首页', icon: LayoutDashboardIcon },
    { to: '/practice', label: '做题', icon: ZapIcon },
    { to: '/questions', label: '题库', icon: ArchiveIcon },
    { to: '/wrong-book', label: '错题', icon: TriangleAlertIcon },
    { to: '/stats', label: '统计', icon: BarChart3Icon }
];

// 内容模式只管理内容；练习/错题/统计仍属于管理员自己的数据
const NAV_ITEMS = computed(() => {
    if (!contentOwnerName.value) {
        return ALL_NAV_ITEMS;
    }
    const blocked = new Set(['/practice', '/wrong-book', '/stats']);
    return ALL_NAV_ITEMS.filter((item) => !blocked.has(item.to));
});

function isActive(to: string) {
    return route.path === to || route.path.startsWith(to + '/');
}

function logout() {
    localStorage.removeItem('token');
    localStorage.removeItem('user');
    router.push('/login');
}

onMounted(() => {
    window.scrollTo(0, 0);
});
</script>

<style scoped>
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
