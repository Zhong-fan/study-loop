<template>
    <div v-if="message" role="alert" class="mb-4 flex flex-wrap items-center gap-3 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger">
        <span class="mr-auto">加载失败：{{ message }}</span>
        <button type="button" class="rounded border border-danger/30 bg-surface px-2.5 py-1 text-xs hover:bg-surface-2" @click="$emit('retry')">
            重试
        </button>
    </div>
</template>

<script setup lang="ts">
defineProps<{ message: string }>();
defineEmits<{ retry: [] }>();
</script>
