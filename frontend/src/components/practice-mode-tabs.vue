<template>
    <nav class="practice-mode-tabs" aria-label="做题模式">
        <RouterLink to="/practice" class="mode-tab" :class="{ active: isPractice }">练习</RouterLink>
        <RouterLink to="/predict" class="mode-tab" :class="{ active: route.path.startsWith('/predict') }">预测题</RouterLink>
        <RouterLink to="/exams" class="mode-tab" :class="{ active: route.path.startsWith('/exams') }">真题</RouterLink>
    </nav>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';

const route = useRoute();
const isPractice = computed(() => ['/practice', '/quiz'].some((path) => route.path.startsWith(path)));
</script>

<style scoped>
.practice-mode-tabs {
    display: flex;
    gap: 4px;
    margin-bottom: 14px;
    border-bottom: 1px solid var(--color-line);
    padding-bottom: 8px;
}
.mode-tab {
    border-radius: 6px;
    padding: 6px 14px;
    color: var(--color-ink-muted);
    font-size: 13px;
    text-decoration: none;
}
.mode-tab:hover { background: var(--color-surface-2); color: var(--color-ink); }
.mode-tab.active { background: var(--color-brand-soft); color: var(--color-brand); font-weight: 600; }
</style>
