<template>
    <div class="w-full">
        <LoadError v-if="loadError" :message="loadError" @retry="load" />
        <header class="mb-4 flex items-end justify-between">
            <div>
                <h1 class="text-3xl font-semibold tracking-tight text-ink-strong">错题本</h1>
                <p class="mt-2 text-base text-ink-muted">
                    {{ date ? `${dateLabel} 当天做错的题` : '最后一次作答仍未满分的题；答对后自动移出' }}
                </p>
            </div>
            <div class="flex flex-wrap items-center justify-end gap-2">
                <select
                    v-model.number="courseId"
                    aria-label="按课程筛选错题"
                    class="h-8 rounded-md border border-line bg-reader px-2 text-xs outline-none focus:border-brand"
                    @change="onCourseChange"
                >
                    <option :value="null">全部课程</option>
                    <option v-for="c in courses" :key="c.id" :value="c.id">{{ c.name }}</option>
                </select>
                <select
                    v-model.number="chapterId"
                    aria-label="按章节筛选错题"
                    class="h-8 max-w-40 rounded-md border border-line bg-reader px-2 text-xs outline-none focus:border-brand disabled:opacity-40"
                    :disabled="!chapterId && !chapters.length"
                    @change="load"
                >
                    <option :value="null">全部章节</option>
                    <option v-for="c in chapters" :key="c.id" :value="c.id">{{ c.title }}</option>
                </select>
                <input
                    v-model="date"
                    type="date"
                    aria-label="按日期筛选错题"
                    class="h-8 rounded-md border border-line bg-reader px-2 text-xs text-ink outline-none focus:border-brand"
                    @change="load"
                />
                <button
                    v-if="date"
                    type="button"
                    class="h-8 rounded-md border border-line px-2 text-xs text-ink-muted hover:bg-surface-2"
                    @click="clearDate"
                >清除日期</button>
                <span class="text-xs text-ink-muted">{{ rows.length }} 题</span>
            </div>
        </header>

        <div v-if="loading" class="space-y-3">
            <div v-for="i in 3" :key="i" class="h-24 animate-pulse rounded-xl border border-line bg-surface"></div>
        </div>

        <div v-else-if="!rows.length" class="rounded-xl border border-line bg-surface p-10 text-center">
            <p class="text-sm text-ink-muted">{{ date ? '这一天没有错题。' : '还没有错题。' }}</p>
            <RouterLink to="/practice" class="mt-4 inline-flex text-sm text-brand no-underline hover:underline">
                去做题
            </RouterLink>
        </div>

        <div v-else class="grid gap-4 xl:grid-cols-2">
            <article v-for="row in rows" :key="row.id" class="rounded-2xl border border-line bg-surface p-6">
                <div class="flex items-start justify-between gap-4">
                    <div class="min-w-0">
                        <div class="mb-2 flex flex-wrap items-center gap-2">
                            <span class="rounded-full bg-brand-soft px-2 py-0.5 text-xs text-ink-blue">{{ typeText(row.type) }}</span>
                            <span v-if="row.knowledgeId" class="text-xs text-ink-muted">知识点 #{{ row.knowledgeId }}</span>
                            <SourceTag v-if="row.materialId" type="PPT" />
                        </div>
                        <p class="text-base leading-relaxed text-ink">{{ row.stem }}</p>
                    </div>
                    <div class="flex shrink-0 items-center gap-2">
                        <RouterLink
                            :to="`/practice?questionId=${row.id}`"
                            class="rounded-md bg-brand px-2.5 py-1 text-xs text-white no-underline hover:opacity-90"
                        >
                            重练
                        </RouterLink>
                        <button
                            type="button"
                            class="rounded-md border border-line px-2.5 py-1 text-xs text-ink hover:bg-surface-2"
                            @click="toggle(row.id)"
                        >
                            {{ open === row.id ? '收起' : '看答案' }}
                        </button>
                    </div>
                </div>

                <div class="answer-collapse" :class="{ open: open === row.id }">
                <div class="answer-inner">
                <div class="mt-4 border-t border-line-soft pt-4">
                    <div v-if="row.options?.length" class="space-y-2">
                        <div
                            v-for="(option, i) in row.options"
                            :key="i"
                            class="flex gap-3 rounded-md border px-3 py-2 text-sm"
                            :class="isCorrect(row, i) ? 'border-ok bg-ok-soft' : 'border-line'"
                        >
                            <span class="text-xs text-ink-muted">{{ String.fromCharCode(65 + i) }}</span>
                            <span class="text-ink">{{ option }}</span>
                        </div>
                    </div>
                    <p class="mt-3 text-sm"><span class="text-xs text-ink-muted">答案</span> {{ (row.answer || []).join('、') || '—' }}</p>
                    <p v-if="row.analysis" class="mt-2 text-sm text-ink-muted">解析：{{ row.analysis }}</p>
                    <p v-if="row.quote" class="mt-2 text-xs text-ink-muted">原文：{{ row.quote }}</p>
                </div>
                </div>
                </div>
            </article>
        </div>
    </div>
</template>

<script setup lang="ts">
import LoadError from '@/components/load-error.vue';
import { computed, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { getChapters, getCourses, getWrongQuestions } from '@/api';

const loading = ref(true);
const loadError = ref('');
const rows = ref<any[]>([]);
const open = ref<number | null>(null);
const courses = ref<any[]>([]);
const courseId = ref<number | null>(null);
const chapterId = ref<number | null>(null);
const chapters = ref<any[]>([]);
const date = ref('');
const route = useRoute();

const typeMap: Record<string, string> = {
    SINGLE: '单选',
    MULTIPLE: '多选',
    JUDGE: '判断',
    BLANK: '填空',
    SUBJECTIVE: '主观',
    IMAGE: '图片',
    SHORT: '简答',
    COMPOSITE: '综合'
};

const typeText = (type: string) => typeMap[type] || type || '题目';

const isCorrect = (row: any, index: number) => {
    const letter = String.fromCharCode(65 + index);
    return (row.answer || []).includes(letter);
};

const toggle = (id: number) => {
    open.value = open.value === id ? null : id;
};

const dateLabel = computed(() => {
    if (!date.value) {
        return '';
    }
    return new Date(`${date.value}T00:00:00`).toLocaleDateString('zh-CN', {
        month: 'long',
        day: 'numeric'
    });
});

const clearDate = async () => {
    date.value = '';
    await load();
};

const loadChapters = async () => {
    chapterId.value = null;
    chapters.value = [];
    if (courseId.value) {
        try {
            chapters.value = await getChapters(courseId.value);
        } catch {
            chapters.value = [];
        }
    }
};

const onCourseChange = async () => {
    await loadChapters();
    await load();
};

const load = async () => {
    loading.value = true;
    loadError.value = '';
    try {
        rows.value = (await getWrongQuestions(courseId.value, chapterId.value, date.value || null)) || [];
    } catch (error: any) {
        loadError.value = error?.message || '错题加载失败';
    } finally {
        loading.value = false;
    }
};

onMounted(async () => {
    const queryCourse = Number(route.query.courseId || 0);
    if (queryCourse) {
        courseId.value = queryCourse;
    }
    if (typeof route.query.date === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(route.query.date)) {
        date.value = route.query.date;
    }
    try {
        const data = await getCourses({ page: 1, size: 100 });
        courses.value = data.records || [];
        await loadChapters();
        await load();
    } catch (error: any) {
        loadError.value = error?.message || '课程或错题加载失败';
    } finally {
        loading.value = false;
    }
});
</script>

<style scoped>
.answer-collapse {
    display: grid;
    grid-template-rows: 0fr;
    transition: grid-template-rows 240ms cubic-bezier(0.32, 0.72, 0, 1);
}
.answer-collapse.open {
    grid-template-rows: 1fr;
}
.answer-inner {
    overflow: hidden;
}
@media (prefers-reduced-motion: reduce) {
    .answer-collapse {
        transition: none;
    }
}
</style>
