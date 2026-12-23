<template>
    <div class="w-full space-y-4">
        <PracticeModeTabs />
        <LoadError v-if="loadError" :message="loadError" @retry="reload" />
        <div>
            <h1 class="text-3xl font-semibold tracking-tight text-ink-strong">预测卷</h1>
            <p class="mt-1 text-sm text-ink-muted">每次生成会保存为一套预测卷；点进去按题号顺序做题，右侧题号可跳转。</p>
        </div>

        <section class="rounded-xl border border-line bg-surface p-4">
            <div class="flex flex-wrap items-center gap-3">
                <el-select v-model="courseId" placeholder="选择课程" style="width: 220px" @change="onCourseChange">
                    <el-option v-for="c in courses" :key="c.id" :label="c.name" :value="c.id" />
                </el-select>
                <label class="flex items-center gap-2 text-xs text-ink-muted">
                    题量
                    <el-input-number v-model="size" :min="1" />
                </label>
                <button
                    type="button"
                    class="rounded-md bg-brand px-4 py-2 text-sm text-white disabled:opacity-40"
                    :disabled="!courseId || generating"
                    @click="generate"
                >
                    {{ generating ? '生成中…' : '生成一套预测卷' }}
                </button>
            </div>
            <p class="mt-3 text-xs text-ink-muted">只从老师提供的资料和真实考题中抽题。先按老师范围知识点逐点覆盖（复习大纲/重点优先），再按权重补题；题量不足时在结果中明确显示覆盖数，不用未确认来源的旧题凑数。一次题量小于知识点数时不可能覆盖全部，需要覆盖全部请把题量调到不小于老师范围知识点总数。</p>
        </section>

        <section class="rounded-xl border border-line bg-surface">
            <div class="flex items-center justify-between border-b border-line-soft px-4 py-3">
                <span class="text-sm font-medium text-ink">我的预测卷（{{ papers.length }} 套）</span>
                <span v-if="courseId" class="text-xs text-ink-muted">{{ courseName(courseId) }}</span>
            </div>

            <div v-if="loading" class="grid gap-3 p-4 md:grid-cols-2">
                <div v-for="i in 4" :key="i" class="h-28 animate-pulse rounded-lg bg-surface-2"></div>
            </div>

            <div v-else-if="papers.length === 0" class="px-4 py-12 text-center">
                <p class="text-sm text-ink-muted">还没有保存的预测卷。</p>
                <p class="mt-2 text-xs text-ink-subtle">选课程后点「生成一套预测卷」，每次都会保存成独立的一套卷。</p>
            </div>

            <div v-else class="grid gap-3 p-4 md:grid-cols-2">
                <article
                    v-for="paper in papers"
                    :key="paper.id"
                    class="predict-paper-card cursor-pointer rounded-xl border border-line bg-reader p-4 transition-colors hover:border-brand"
                    role="button"
                    tabindex="0"
                    @click="startPaper(paper)"
                    @keyup.enter="startPaper(paper)"
                >
                    <div class="flex items-start justify-between gap-3">
                        <div>
                            <span class="rounded-full bg-brand-soft px-2 py-0.5 text-xs text-ink-blue">预测套卷</span>
                            <h2 class="mt-2 text-lg font-semibold text-ink-strong">{{ paper.title }}</h2>
                        </div>
                        <button
                            type="button"
                            class="text-xs text-ink-subtle hover:text-danger"
                            @click.stop="remove(paper)"
                        >删除</button>
                    </div>
                    <div class="mt-4 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-ink-muted">
                        <span>{{ paper.questionCount }} 道题</span>
                        <span v-if="paper.teacherKnowledgeTotal">
                            覆盖老师范围知识点 {{ paper.coveredTeacherKnowledge }} / {{ paper.teacherKnowledgeTotal }}
                        </span>
                        <span v-if="paper.outlineKnowledgeTotal">
                            大纲 {{ paper.coveredOutlineKnowledge }} / {{ paper.outlineKnowledgeTotal }}
                        </span>
                        <span>生成于 {{ paper.createdAt }}</span>
                    </div>
                    <div class="mt-4 flex items-center justify-between border-t border-line-soft pt-3">
                        <span class="text-xs text-ink-muted">点击进入套卷做题</span>
                        <span class="text-sm font-medium text-brand">开始做题 →</span>
                    </div>
                </article>
            </div>
        </section>
    </div>
</template>

<script setup lang="ts">
import PracticeModeTabs from '@/components/practice-mode-tabs.vue';
import LoadError from '@/components/load-error.vue';
import { onMounted, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { useRoute, useRouter } from 'vue-router';
import { createPredictionPaper, deletePredictionPaper, getCourses, getPredictionPapers } from '@/api';

const route = useRoute();
const router = useRouter();
const courses = ref<any[]>([]);
const courseId = ref<number | null>(null);
const size = ref(10);
const papers = ref<any[]>([]);
const loading = ref(false);
const generating = ref(false);
const loadError = ref('');

const courseName = (id: number) => courses.value.find((c: any) => c.id === id)?.name || '';

const loadPapers = async () => {
    loading.value = true;
    loadError.value = '';
    try {
        papers.value = await getPredictionPapers(courseId.value);
    } catch (error: any) {
        loadError.value = error?.message || '预测卷加载失败';
    } finally {
        loading.value = false;
    }
};

const onCourseChange = async () => {
    if (!courseId.value) return;
    router.replace({ path: '/predict', query: { courseId: String(courseId.value) } });
    await loadPapers();
};

const generate = async () => {
    if (!courseId.value) return;
    generating.value = true;
    loadError.value = '';
    try {
        const paper: any = await createPredictionPaper(courseId.value, size.value);
        const count = Number(paper?.questionCount || 0);
        const teacherTotal = Number(paper?.teacherKnowledgeTotal || 0);
        const coveredTeacher = Number(paper?.coveredTeacherKnowledge || 0);
        const outlineTotal = Number(paper?.outlineKnowledgeTotal || 0);
        const coveredOutline = Number(paper?.coveredOutlineKnowledge || 0);
        const coverage = teacherTotal
            ? `覆盖老师范围知识点 ${coveredTeacher} / ${teacherTotal}` +
              (outlineTotal ? `（大纲 ${coveredOutline} / ${outlineTotal}）` : '')
            : `已生成 ${count} 题`;
        if (teacherTotal && coveredTeacher < teacherTotal) {
            ElMessage.warning(`${coverage}；当前题量或可用题不足以覆盖全部，未用未确认来源旧题补足`);
        } else if (count < size.value) {
            ElMessage.warning(`${coverage}；可用题目只有 ${count} 道（请求 ${size.value} 题）`);
        } else {
            ElMessage.success(`已生成一套预测卷：${coverage}`);
        }
        await loadPapers();
    } catch (error: any) {
        ElMessage.error(error?.message || '生成预测卷失败');
    } finally {
        generating.value = false;
    }
};

const startPaper = (paper: any) => {
    router.push({ path: '/practice', query: { mode: 'predict', paperId: String(paper.id), courseId: String(paper.courseId) } });
};

const remove = async (paper: any) => {
    try {
        await ElMessageBox.confirm(`删除「${paper.title}」？`, '提示', { type: 'warning' });
    } catch {
        return;
    }
    try {
        await deletePredictionPaper(paper.id);
        ElMessage.success('已删除');
        await loadPapers();
    } catch (error: any) {
        ElMessage.error(error?.message || '删除预测卷失败');
    }
};

const reload = async () => {
    loadError.value = '';
    try {
        const data: any = await getCourses({ page: 1, size: 100 });
        courses.value = data.records || [];
        const wanted = Number(route.query.courseId || 0);
        courseId.value = courses.value.some((c: any) => c.id === wanted) ? wanted : (courses.value[0]?.id ?? null);
        if (courseId.value) {
            await loadPapers();
        }
    } catch (error: any) {
        loadError.value = error?.message || '课程加载失败';
    }
};

onMounted(reload);
</script>

<style scoped>
.predict-paper-card:focus-visible {
    outline: 2px solid var(--color-brand);
    outline-offset: 2px;
}
</style>
