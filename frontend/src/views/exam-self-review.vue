<template>
    <div class="mx-auto max-w-4xl">
        <LoadError v-if="loadError" :message="loadError" @retry="load" />
        <header class="mb-4">
            <p class="text-xs text-ink-muted">真题整卷 · 简答题自评</p>
            <h1 class="mt-1 text-2xl font-semibold text-ink-strong">{{ title || '真题整卷自评' }}</h1>
            <p class="mt-1 text-sm text-ink-muted">先自己作答，再展开参考答案，逐题标记答对、部分掌握或答错。</p>
        </header>

        <div v-if="loading" class="rounded-xl border border-line bg-surface p-8 text-center text-sm text-ink-muted">加载中…</div>
        <div v-else class="space-y-4">
            <article v-for="(item, index) in items" :key="item.id" class="rounded-xl border border-line bg-surface p-4">
                <div class="mb-2 flex flex-wrap items-center gap-2 text-xs text-ink-muted">
                    <span>第 {{ index + 1 }} 题</span>
                    <span>{{ item.type }}</span>
                    <span v-if="item.score">{{ item.score }} 分</span>
                </div>
                <p class="whitespace-pre-wrap text-sm leading-relaxed text-ink">{{ item.stem }}</p>
                <textarea
                    v-model="answers[item.id]"
                    rows="4"
                    class="mt-3 w-full rounded-lg border border-line bg-reader px-3 py-2 text-sm text-ink outline-none focus:border-brand"
                    placeholder="在这里作答"
                />
                <div class="mt-2 flex flex-wrap items-center gap-2">
                    <button type="button" class="rounded-md border border-line px-3 py-1 text-xs text-ink hover:bg-surface-2" @click="toggle(item.id)">
                        {{ revealed[item.id] ? '隐藏参考答案' : '展开参考答案' }}
                    </button>
                    <template v-if="revealed[item.id]">
                        <button type="button" class="rounded-md bg-ok-soft px-3 py-1 text-xs text-ok" @click="mark(item, 2)">答对</button>
                        <button type="button" class="rounded-md bg-warn-soft px-3 py-1 text-xs text-warn" @click="mark(item, 1)">部分掌握</button>
                        <button type="button" class="rounded-md bg-danger-soft px-3 py-1 text-xs text-danger" @click="mark(item, 0)">答错</button>
                    </template>
                    <span v-if="reviewed[item.id] !== undefined" class="text-xs text-ink-muted">
                        已记录：{{ reviewed[item.id] === 2 ? '答对' : reviewed[item.id] === 1 ? '部分掌握' : '答错' }}
                    </span>
                </div>
                <p v-if="revealed[item.id]" class="mt-2 rounded-md bg-surface-2 p-2 text-xs leading-relaxed text-ink-muted">
                    参考答案：{{ item.answer || '未提供' }}
                </p>
            </article>
            <p v-if="!items.length" class="rounded-xl border border-line bg-surface p-8 text-center text-sm text-ink-muted">这份真题还没有题目。</p>
            <p v-else class="text-center text-xs text-ink-muted">已自评 {{ Object.keys(reviewed).length }} / {{ items.length }} 题</p>
        </div>
    </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRoute } from 'vue-router';
import { ElMessage } from 'element-plus';
import LoadError from '@/components/load-error.vue';
import { getExamItems, selfReviewExam } from '@/api';

const route = useRoute();
const items = ref<any[]>([]);
const answers = reactive<Record<number, string>>({});
const revealed = reactive<Record<number, boolean>>({});
const reviewed = reactive<Record<number, number>>({});
const loading = ref(false);
const loadError = ref('');
const title = String(route.query.title || '');
const examId = Number(route.params.examId);
const courseId = Number(route.query.courseId || 0);

const load = async () => {
    loading.value = true;
    loadError.value = '';
    try {
        items.value = await getExamItems(examId);
    } catch (e: any) {
        loadError.value = e?.message || '真题整卷加载失败';
    } finally {
        loading.value = false;
    }
};

const toggle = (id: number) => {
    revealed[id] = !revealed[id];
};

const mark = async (item: any, rating: number) => {
    try {
        await selfReviewExam(examId, courseId, { [item.id]: rating }, { [item.id]: answers[item.id] || '' });
        reviewed[item.id] = rating;
        ElMessage.success(rating === 2 ? '已记为答对' : rating === 1 ? '已记为部分掌握' : '已记为答错，进入错题本');
    } catch (e: any) {
        ElMessage.error(e?.message || '自评记录失败');
    }
};

onMounted(load);
</script>
