<template>
    <span class="inline-flex items-center whitespace-nowrap rounded-full px-2 py-0.5 text-[11px] font-medium" :class="tone">
        {{ text }}
    </span>
</template>

<script setup lang="ts">
import { computed } from 'vue';

const props = withDefaults(defineProps<{ type?: string }>(), { type: 'MANUAL' });

const MAP: Record<string, { text: string; tone: string }> = {
    PPT: { text: '资料', tone: 'bg-brand-soft text-ink-blue' },
    EXAM: { text: '真实考题', tone: 'bg-warn-soft text-warn' },
    AI: { text: 'AI 生成', tone: 'bg-tint-violet text-ink-violet' },
    MANUAL: { text: '手动', tone: 'bg-surface-2 text-ink-muted' },
    DEFAULT: { text: '默认', tone: 'bg-surface-2 text-ink-muted' }
};

const item = computed(() => MAP[props.type] || MAP.MANUAL);
const text = computed(() => item.value.text);
const tone = computed(() => item.value.tone);
</script>
