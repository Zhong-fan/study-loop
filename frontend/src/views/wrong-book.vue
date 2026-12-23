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
                    @change="onFilterChange"
                >
                    <option :value="null">全部章节</option>
                    <option v-for="c in chapters" :key="c.id" :value="c.id">{{ c.title }}</option>
                </select>
                <span v-if="knowledgeId" class="flex items-center gap-1 rounded-md border border-line px-2 py-1 text-xs text-ink">
                    知识点：{{ knowledgeLabel(knowledgeId) }}
                    <button type="button" class="text-brand hover:underline" @click="clearKnowledge">清除</button>
                </span>
                <input
                    v-model="date"
                    type="date"
                    aria-label="按日期筛选错题"
                    class="h-8 rounded-md border border-line bg-reader px-2 text-xs text-ink outline-none focus:border-brand"
                    @change="onFilterChange"
                />
                <button
                    v-if="date"
                    type="button"
                    class="h-8 rounded-md border border-line px-2 text-xs text-ink-muted hover:bg-surface-2"
                    @click="clearDate"
                >清除日期</button>
                <span class="text-xs text-ink-muted">共 {{ total }} 题</span>
            </div>
        </header>

        <div v-if="!loading && rows.length" class="mb-4 flex flex-wrap items-center gap-2">
            <button v-if="chapterId" type="button" class="batch-button is-primary" @click="startBatch(true)">
                重练本章错题
            </button>
            <button v-if="courseId" type="button" class="batch-button" @click="startBatch(false)">
                重练本课程错题
            </button>
            <button v-else type="button" class="batch-button" @click="startBatch(false)">
                重练全部错题
            </button>
            <span class="ml-1 text-sm text-ink-muted">点击任意错题也可以直接重练</span>
        </div>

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
            <article
                v-for="row in rows"
                :key="row.id"
                class="question-card cursor-pointer rounded-2xl border border-line bg-surface p-6 transition-colors hover:border-brand"
                role="link"
                tabindex="0"
                title="点击开始重练"
                @click="startOne(row)"
                @keydown.enter="startOne(row)"
                @keydown.space.prevent="startOne(row)"
            >
                <div class="flex items-start justify-between gap-4">
                    <div class="min-w-0">
                        <div class="mb-2 flex flex-wrap items-center gap-2">
                            <span class="rounded-full bg-brand-soft px-2 py-0.5 text-xs text-ink-blue">{{ typeText(row.type) }}</span>
                            <span v-if="row.knowledgeId" class="text-xs text-ink-muted">知识点：{{ knowledgeLabel(row.knowledgeId) }}</span>
                            <span v-if="row.wrongCount" class="text-xs text-danger">错 {{ row.wrongCount }} 次</span>
                                                        <SourceTag v-if="row.sourceExamItemId" type="EXAM" />
                            <SourceTag v-else-if="row.materialId" type="PPT" />
                        </div>
                        <p class="text-base leading-relaxed text-ink">{{ row.stem }}</p>
                        <p v-if="row.lastUserAnswer?.length" class="mt-2 text-xs text-ink-muted">
                            上次错答：{{ row.lastUserAnswer.join('、') }}
                            <span v-if="row.lastWrongAt"> · {{ formatTime(row.lastWrongAt) }}</span>
                        </p>
                    </div>
                    <div class="flex shrink-0 items-center gap-2">
                        <RouterLink
                            :to="{ path: '/practice', query: singleQuery(row.id) }"
                            class="rounded-md bg-brand px-3 py-1.5 text-sm text-white no-underline hover:opacity-90"
                            @click.stop
                        >
                            重练
                        </RouterLink>
                        <button
                            type="button"
                            class="rounded-md border border-line px-2.5 py-1 text-xs text-ink hover:bg-surface-2"
                            @click.stop="toggle(row.id)"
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
        <div v-if="!loading && total > size" class="mt-4 flex items-center justify-between border-t border-line-soft pt-4 text-sm">
            <span class="text-ink-muted">第 {{ page }} / {{ Math.max(1, Math.ceil(total / size)) }} 页</span>
            <div class="flex items-center gap-2">
                <button type="button" class="rounded-md border border-line px-3 py-1.5 disabled:opacity-40" :disabled="page <= 1" @click="changePage(-1)">上一页</button>
                <button type="button" class="rounded-md border border-line px-3 py-1.5 disabled:opacity-40" :disabled="page >= Math.ceil(total / size)" @click="changePage(1)">下一页</button>
            </div>
        </div>
    </div>
</template>

<script setup lang="ts">
import LoadError from '@/components/load-error.vue';
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { getChapters, getCourses, getKnowledgeByCourse, getWrongBookPage } from '@/api';

const loading = ref(true);
const loadError = ref('');
const rows = ref<any[]>([]);
const page = ref(1);
const size = ref(12);
const total = ref(0);
const open = ref<number | null>(null);
const courses = ref<any[]>([]);
const courseId = ref<number | null>(null);
const chapterId = ref<number | null>(null);
const chapters = ref<any[]>([]);
const date = ref('');
const knowledgeId = ref<number | null>(null);
const knowledges = ref<any[]>([]);
const route = useRoute();
const router = useRouter();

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

const knowledgeLabel = (id: number) =>
    knowledges.value.find((k) => k.id === id)?.name || `知识点 #${id}`;

const ensureRowKnowledgeNames = async () => {
    const missingCourseIds = [...new Set(rows.value
        .filter((row: any) => row.knowledgeId && !knowledges.value.some((k: any) => k.id === row.knowledgeId))
        .map((row: any) => Number(row.courseId))
        .filter(Boolean))];
    if (!missingCourseIds.length) return;
    const lists = await Promise.all(missingCourseIds.map(async (courseIdValue) => {
        try {
            return await getKnowledgeByCourse(courseIdValue);
        } catch {
            return [];
        }
    }));
    const loadedIds = new Set(knowledges.value.map((k: any) => k.id));
    for (const list of lists) {
        for (const knowledge of list || []) {
            if (knowledge?.id && !loadedIds.has(knowledge.id)) {
                knowledges.value.push(knowledge);
                loadedIds.add(knowledge.id);
            }
        }
    }
};

const formatTime = (value: string) => String(value || '').replace('T', ' ').slice(0, 16);

const clearKnowledge = async () => {
    knowledgeId.value = null;
    page.value = 1;
    await syncFilterQuery();
    await load();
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
    page.value = 1;
    await syncFilterQuery();
    await load();
};

const loadChapters = async () => {
    chapters.value = [];
    if (courseId.value) {
        try {
            chapters.value = await getChapters(courseId.value);
        } catch {
            chapters.value = [];
        }
    }
    if (chapterId.value && !chapters.value.some((c: any) => c.id === chapterId.value)) {
        chapterId.value = null;
    }
};

const loadKnowledges = async () => {
    knowledges.value = [];
    if (courseId.value) {
        try {
            knowledges.value = await getKnowledgeByCourse(courseId.value);
        } catch {
            knowledges.value = [];
        }
    }
    if (knowledgeId.value && !knowledges.value.some((k: any) => k.id === knowledgeId.value)) {
        // 保留 id，页面会退化成「知识点 #id」；由用户决定是否清除
    }
};

const onCourseChange = async () => {
    chapterId.value = null;
    knowledgeId.value = null;
    page.value = 1;
    await loadChapters();
    await loadKnowledges();
    await syncFilterQuery();
    await load();
};

const onFilterChange = async () => {
    page.value = 1;
    await syncFilterQuery();
    await load();
};

const filterQuery = computed(() => {
    const query: Record<string, string> = {};
    if (courseId.value) query.courseId = String(courseId.value);
    if (chapterId.value) query.chapterId = String(chapterId.value);
    if (date.value) query.date = date.value;
    if (knowledgeId.value) query.knowledgeId = String(knowledgeId.value);
    return query;
});

const syncFilterQuery = async () => {
    const query: Record<string, any> = { ...route.query };
    for (const key of ['courseId', 'chapterId', 'date', 'knowledgeId']) {
        delete query[key];
    }
    Object.assign(query, filterQuery.value);
    await router.replace({ query });
};

const singleQuery = (questionId: number) => ({
    questionId,
    from: 'wrongbook',
    ...filterQuery.value
});

const startOne = (row: any) => {
    router.push({ path: '/practice', query: singleQuery(row.id) });
};

const startBatch = (chapterOnly: boolean) => {
    const query: Record<string, string> = { mode: 'wrong', from: 'wrongbook', ...filterQuery.value };
    if (!chapterOnly) {
        delete query.chapterId;
    }
    router.push({ path: '/practice', query });
};

const changePage = async (delta: number) => {
    page.value += delta;
    await load();
};

const load = async () => {
    loading.value = true;
    loadError.value = '';
    try {
        const data: any = await getWrongBookPage({
            page: page.value,
            size: size.value,
            courseId: courseId.value,
            chapterId: chapterId.value,
            date: date.value || null,
            knowledgeId: knowledgeId.value
        });
        rows.value = data?.records || [];
        total.value = data?.total ?? rows.value.length;
        if (!courseId.value) await ensureRowKnowledgeNames();
    } catch (error: any) {
        loadError.value = error?.message || '错题加载失败';
    } finally {
        loading.value = false;
    }
};

const applyRouteFilters = async () => {
    const nextCourse = Number(route.query.courseId || 0) || null;
    const nextChapter = Number(route.query.chapterId || 0) || null;
    const nextKnowledge = Number(route.query.knowledgeId || 0) || null;
    const nextDate = typeof route.query.date === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(route.query.date)
        ? route.query.date : '';
    const unchanged = courseId.value === nextCourse && chapterId.value === nextChapter
        && knowledgeId.value === nextKnowledge && date.value === nextDate;
    if (unchanged) return;
    courseId.value = nextCourse;
    chapterId.value = nextChapter;
    knowledgeId.value = nextKnowledge;
    date.value = nextDate;
    page.value = 1;
    await loadChapters();
    await loadKnowledges();
    await load();
};

watch(
    () => [route.query.courseId, route.query.chapterId, route.query.knowledgeId, route.query.date],
    () => {
        applyRouteFilters();
    }
);

onMounted(async () => {
    const queryCourse = Number(route.query.courseId || 0);
    if (queryCourse) {
        courseId.value = queryCourse;
    }
    const queryChapter = Number(route.query.chapterId || 0) || null;
    if (queryChapter) chapterId.value = queryChapter;
    const queryKnowledge = Number(route.query.knowledgeId || 0) || null;
    if (queryKnowledge) knowledgeId.value = queryKnowledge;
    if (typeof route.query.date === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(route.query.date)) {
        date.value = route.query.date;
    }
    try {
        const data = await getCourses({ page: 1, size: 100 });
        courses.value = data.records || [];
        await loadChapters();
        await loadKnowledges();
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
.batch-button {
    height: 40px;
    border: 1px solid var(--color-line);
    border-radius: 9px;
    padding: 0 16px;
    color: var(--color-ink);
    font-size: 14px;
    font-weight: 600;
}
.batch-button:hover {
    border-color: var(--color-brand);
    color: var(--color-brand);
}
.batch-button.is-primary {
    border-color: var(--color-brand);
    background: var(--color-brand);
    color: #fff;
}
.question-card:focus-visible {
    outline: 2px solid var(--color-brand);
    outline-offset: -2px;
}
</style>

