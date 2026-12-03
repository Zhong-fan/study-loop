<template>
    <div class="app-ui flex h-screen overflow-hidden bg-canvas font-sans text-ink">
        <a href="#main-content" class="sr-only focus:not-sr-only focus:absolute focus:left-3 focus:top-3 focus:z-50 focus:rounded-md focus:bg-surface focus:px-3 focus:py-2 focus:text-sm focus:text-ink focus:shadow">
            跳到主要内容
        </a>

        <!-- 桌面侧栏 -->
        <aside class="hidden w-[200px] shrink-0 flex-col border-r border-line bg-surface-2 md:flex">
            <div class="flex items-center gap-2.5 px-4 pb-3 pt-5">
                <div class="grid size-9 shrink-0 place-items-center rounded-lg bg-brand shadow-sm">
                    <BookOpenIcon class="size-5 text-white" />
                </div>
                <div class="leading-tight">
                    <div class="text-lg font-semibold tracking-tight text-brand">CMMR</div>
                    <div class="text-[10px] font-medium tracking-[0.2em] text-ink-subtle">STUDY</div>
                </div>
            </div>

            <nav ref="desktopNav" aria-label="主导航" class="relative flex flex-col gap-1 px-3 py-2">
                <span class="nav-indicator" :style="desktopIndicator"></span>
                <RouterLink
                    v-for="item in NAV_ITEMS"
                    :key="item.to"
                    :to="item.to"
                    class="nav-link relative z-10 flex items-center gap-2.5 rounded-md px-3 py-2 no-underline outline-none transition-colors focus-visible:ring-2 focus-visible:ring-focus" :aria-current="isActive(item.to) ? 'page' : undefined"
                    :class="isActive(item.to) ? 'active font-medium text-ink-blue' : 'text-ink hover:bg-surface'"
                >
                    <component
                        :is="item.icon"
                        class="size-4 shrink-0"
                        :class="isActive(item.to) ? 'active text-ink-blue' : 'text-ink-muted'"
                    />
                    <span>{{ item.label }}</span>
                </RouterLink>
            </nav>

            <div class="mt-auto border-t border-line-soft px-3 py-3">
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
            <header class="flex h-14 shrink-0 items-center justify-between border-b border-line bg-surface px-4 md:px-5">
                <div class="flex items-center gap-2.5">
                    <span class="text-base font-semibold tracking-tight text-brand md:hidden">CMMR</span>
                    <span class="hidden text-sm font-medium text-ink md:block">{{ pageTitle }}</span>
                </div>
                <div class="flex items-center gap-2">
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

            <main id="main-content" tabindex="-1" class="min-h-0 flex-1 overflow-y-auto p-4 pb-24 outline-none md:p-5 md:pb-5">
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
import {
    ArchiveIcon,
    BarChart3Icon,
    BookOpenIcon,
    LayoutDashboardIcon,
    LogOutIcon,
    TriangleAlertIcon,
    ZapIcon
} from '@lucide/vue';

const route = useRoute();
const router = useRouter();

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

watch(() => route.path, measureNav);
onMounted(() => {
    measureNav();
    window.addEventListener('resize', measureNav);
});
onBeforeUnmount(() => window.removeEventListener('resize', measureNav));

const NAV_ITEMS: { to: string; label: string; icon: Component }[] = [
    { to: '/dashboard', label: '概览', icon: LayoutDashboardIcon },
    { to: '/practice', label: '做题', icon: ZapIcon },
    { to: '/questions', label: '题库', icon: ArchiveIcon },
    { to: '/wrong-book', label: '错题', icon: TriangleAlertIcon },
    { to: '/stats', label: '统计', icon: BarChart3Icon }
];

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
