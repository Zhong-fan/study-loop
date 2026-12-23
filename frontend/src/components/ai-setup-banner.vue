<template>
    <div v-if="visible" class="ai-setup-banner" role="status">
        <div class="min-w-0">
            <strong>AI 还没有配置</strong>
            <span class="ml-2 text-ink-muted">上传后无法解析资料、生成知识点和题目。</span>
        </div>
        <RouterLink to="/ai-settings" class="ai-setup-link">去配置 AI</RouterLink>
    </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { getAiStatus } from '@/api';

const visible = ref(false);

onMounted(async () => {
    try {
        const status = await getAiStatus();
        visible.value = !status.usable;
    } catch {
        visible.value = false;
    }
});
</script>

<style scoped>
.ai-setup-banner {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    margin-bottom: 16px;
    border: 1px solid color-mix(in oklch, var(--color-warn) 45%, var(--color-line));
    border-radius: 10px;
    background: var(--color-warn-soft);
    padding: 10px 14px;
    color: var(--color-ink);
    font-size: 13px;
}
.ai-setup-link {
    flex-shrink: 0;
    border-radius: 7px;
    background: var(--color-warn);
    padding: 5px 10px;
    color: #fff;
    font-size: 12px;
    font-weight: 600;
    text-decoration: none;
}
.ai-setup-link:hover {
    opacity: 0.9;
}
</style>
