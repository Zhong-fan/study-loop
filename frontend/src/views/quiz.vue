<template>
    <div class="space-y-4">
        <PracticeModeTabs />
        <LoadError v-if="loadError" :message="loadError" @retry="reload" />
        <section class="rounded-xl border border-line bg-surface p-4">
            <div class="flex flex-wrap items-center gap-3">
                <el-select v-model="courseId" placeholder="选择课程" class="w-52">
                    <el-option v-for="c in courses" :key="c.id" :label="c.name" :value="c.id" />
                </el-select>
                <div class="inline-flex rounded-lg border border-line bg-surface-2 p-0.5">
                    <button type="button" class="rounded-md px-3 py-1.5 text-xs transition-colors" :class="mode === 'quick' ? 'bg-surface text-ink shadow-sm' : 'text-ink-muted'" @click="mode = 'quick'">快速自测</button>
                    <button type="button" class="rounded-md px-3 py-1.5 text-xs transition-colors" :class="mode === 'exam' ? 'bg-surface text-ink shadow-sm' : 'text-ink-muted'" @click="mode = 'exam'">按考核方案</button>
                </div>
                <label v-if="mode === 'quick'" class="flex items-center gap-2 text-xs text-ink-muted">
                    题量
                    <input v-model.number="count" type="number" min="1" max="50" class="w-16 rounded-md border border-line bg-reader px-2 py-1.5 text-sm text-ink outline-none focus:border-brand" />
                </label>
                <label v-if="mode === 'exam'" class="flex items-center gap-2 text-xs text-ink-muted">
                    综合题（按章均衡）
                    <input v-model.number="chainCount" type="number" min="0" max="20" class="w-16 rounded-md border border-line bg-reader px-2 py-1.5 text-sm text-ink outline-none focus:border-brand" />
                </label>
                <button type="button" class="rounded-md bg-brand px-4 py-2 text-sm text-white disabled:opacity-40" :disabled="loading" @click="generate">
                    {{ loading ? '生成中…' : mode === 'exam' ? '生成模拟卷' : '生成试卷' }}
                </button>
                <button v-if="result" type="button" class="rounded-md border border-line px-3 py-2 text-sm text-ink hover:bg-surface-2" @click="reset">再来一套</button>
            </div>
            <p class="mt-3 text-xs text-ink-muted">只从老师提供资料和真实考题抽题；客观题自动判分，综合题交卷后自评。按考核方案模拟时，题型或题量不足会明确提示，不使用未确认来源旧题补足。</p>
            <p v-if="errorMsg" class="mt-2 rounded-md bg-danger-soft px-3 py-2 text-sm text-danger" role="alert">{{ errorMsg }}</p>
        </section>

        <section v-if="loading" class="rounded-xl border border-line bg-surface p-6">
            <div class="space-y-3">
                <div v-for="i in 6" :key="i" class="h-4 animate-pulse rounded bg-surface-2" :style="{ width: `${92 - i * 8}%` }"></div>
            </div>
        </section>

        <section v-else-if="!quiz && !result" class="rounded-xl border border-line bg-surface p-10 text-center">
            <p class="text-sm text-ink">选好课程，生成一套自测卷。</p>
            <p class="mt-2 text-xs text-ink-muted">交卷后按题型和知识点回写掌握度。</p>
        </section>

        <section v-else-if="quiz && !result" class="rounded-xl border border-line bg-surface">
            <header class="flex flex-wrap items-center justify-between gap-2 border-b border-line-soft px-4 py-3">
                <div>
                    <h1 class="text-sm font-medium text-ink">{{ quiz.title }} · 共 {{ quiz.questions.length }} 题</h1>
                    <p class="mt-1 text-xs text-ink-muted">
                        <template v-if="quiz.requestedTotalScore">目标 {{ quiz.requestedTotalScore }} 分 · </template>
                        <template v-if="quiz.totalScore">实际 {{ quiz.totalScore }} 分 · </template>
                        <template v-if="quiz.durationMinutes">{{ quiz.durationMinutes }} 分钟 · </template>
                    </p>
                </div>
                <span class="text-xs text-ink-subtle">答完记得交卷</span>
            </header>
            <div v-if="quiz.blueprintMessage || quiz.teacherKnowledgeCount"
                 class="border-b border-line-soft px-4 py-3 text-xs">
                <p v-if="quiz.blueprintMessage" class="rounded-md bg-warn-soft px-3 py-2 leading-relaxed text-warn">
                    {{ quiz.blueprintMessage }}
                </p>
                <p v-if="quiz.teacherKnowledgeCount" class="mt-2 text-ink-muted">
                    本卷覆盖老师范围知识点 {{ quiz.coveredTeacherKnowledgeCount }} / {{ quiz.teacherKnowledgeCount }}<span v-if="quiz.outlineKnowledgeCount">；复习大纲 {{ quiz.coveredOutlineKnowledgeCount }} / {{ quiz.outlineKnowledgeCount }}</span>
                </p>
            </div>

            <div class="divide-y divide-line-soft px-4">
                <article v-for="q in quiz.questions" :key="q.questionId" class="py-4">
                    <p class="text-sm font-medium leading-relaxed text-ink">{{ q.sort }}. {{ q.stem }} <span class="text-xs font-normal text-ink-muted">（{{ q.score }} 分）</span></p>

                    <div v-if="q.type === 'SINGLE' || q.type === 'JUDGE'" class="mt-3 grid gap-2 sm:grid-cols-2">
                        <button v-for="(opt, i) in optionsOf(q)" :key="i" type="button" class="rounded-lg border px-3 py-2 text-left text-sm transition-colors" :class="optionClass(q, opt.value)" :aria-pressed="answers[q.questionId] === opt.value" @click="selectOption(q, opt.value)">
                            {{ opt.label }}
                        </button>
                    </div>

                    <div v-else-if="q.type === 'MULTIPLE'" class="mt-3 grid gap-2 sm:grid-cols-2">
                        <button v-for="(opt, i) in optionsOf(q)" :key="i" type="button" class="rounded-lg border px-3 py-2 text-left text-sm transition-colors" :class="optionClass(q, opt.value)" :aria-pressed="Array.isArray(answers[q.questionId]) && answers[q.questionId].includes(opt.value)" @click="toggleOption(q, opt.value)">
                            {{ opt.label }}
                        </button>
                    </div>

                    <textarea v-else-if="q.type === 'SUBJECTIVE'" v-model="answers[q.questionId]" rows="3" placeholder="写下解题步骤，交卷后自评" class="mt-3 w-full max-w-2xl rounded-md border border-line bg-reader px-3 py-2 text-sm text-ink outline-none focus:border-brand"></textarea>
                    <input v-else v-model="answers[q.questionId]" type="text" placeholder="填写答案" class="mt-3 w-full max-w-md rounded-md border border-line bg-reader px-3 py-2 text-sm text-ink outline-none focus:border-brand" />
                </article>
            </div>

            <div class="border-t border-line-soft px-4 py-4">
                <button type="button" class="rounded-md bg-brand px-5 py-2.5 text-sm text-white disabled:opacity-40" :disabled="submitting" @click="submit">
                    {{ submitting ? '交卷中…' : '交卷' }}
                </button>
            </div>
        </section>

        <section v-if="result" role="status" aria-live="polite" class="rounded-xl border border-line bg-surface">
            <header class="flex flex-wrap items-baseline gap-3 border-b border-line-soft px-4 py-4">
                <b class="text-3xl font-semibold text-ink-strong">{{ result.score }}</b>
                <span class="text-sm text-ink-muted">分 · 共 {{ result.total }} 题 · 客观题全对 {{ result.correctCount }} 题<span v-if="result.selfReviewCount"> · 待自评 {{ result.selfReviewCount }} 题</span></span>
                <span v-if="result.totalScore" class="text-xs text-ink-muted">{{ result.selfReviewCount ? '客观题卷面' : '卷面' }} {{ result.earnedScore }} / {{ result.totalScore }}</span>
            </header>

            <div class="divide-y divide-line-soft px-4">
                <article v-for="item in result.items" :key="item.questionId" class="py-4">
                    <p class="text-sm font-medium leading-relaxed text-ink">{{ item.stem }}</p>
                    <div class="mt-2 flex flex-wrap items-center gap-2 text-xs">
                        <span class="rounded-full px-2 py-0.5" :class="item.selfReview ? 'bg-warn-soft text-warn' : item.score >= 1 ? 'bg-ok-soft text-ok' : item.score > 0 ? 'bg-warn-soft text-warn' : 'bg-danger-soft text-danger'">
                            {{ item.selfReview ? '待自评' : item.score >= 1 ? '答对' : item.score > 0 ? '部分对' : '答错' }}
                        </span>
                        <span class="text-ink-muted">你的答案：{{ (item.yourAnswer || []).join('、') || '未作答' }}</span>
                        <span v-if="item.selfReview" class="text-ink-muted">参考答案：{{ (item.correctAnswer || []).join('、') }}</span>
                        <span v-else class="text-ink-muted">正确答案：{{ (item.correctAnswer || []).join('、') }}</span>
                    </div>
                    <p v-if="item.analysis" class="mt-2 text-xs leading-relaxed text-ink-muted">解析：{{ item.analysis }}</p>
                    <div v-if="item.selfReview" class="mt-2 flex flex-wrap items-center gap-2">
                        <button type="button" class="rounded-md bg-ok-soft px-3 py-1 text-xs text-ok" :disabled="reviewed[item.questionId] !== undefined" @click="markSelfReview(item, 2)">答对</button>
                        <button type="button" class="rounded-md bg-warn-soft px-3 py-1 text-xs text-warn" :disabled="reviewed[item.questionId] !== undefined" @click="markSelfReview(item, 1)">部分掌握</button>
                        <button type="button" class="rounded-md bg-danger-soft px-3 py-1 text-xs text-danger" :disabled="reviewed[item.questionId] !== undefined" @click="markSelfReview(item, 0)">答错</button>
                        <span v-if="reviewed[item.questionId] !== undefined" class="text-xs text-ink-muted">已记录自评：{{ reviewed[item.questionId] === 2 ? '答对' : reviewed[item.questionId] === 1 ? '部分掌握' : '答错' }}</span>
                    </div>
                </article>
            </div>
        </section>
    </div>
</template>

<script setup lang="ts">
import PracticeModeTabs from '@/components/practice-mode-tabs.vue';
import LoadError from '@/components/load-error.vue';
import { onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { createQuiz, getAssessment, getCourses, getKnowledgeChainSummary, getQuiz, getQuizResult, selfReviewQuiz, submitQuiz } from '@/api';

const route = useRoute();
const router = useRouter();
const courses = ref<any[]>([]);
const courseId = ref<number | null>(null);
const count = ref(10);
const chainCount = ref(2);
const mode = ref<'quick' | 'exam'>('quick');
const loading = ref(false);
const errorMsg = ref('');
const loadError = ref('');
const submitting = ref(false);
const quiz = ref<any>(null);
const result = ref<any>(null);
const answers = reactive<Record<string, any>>({});
const reviewed = reactive<Record<number, number>>({});

const LETTERS = ['A', 'B', 'C', 'D', 'E', 'F'];

const optionsOf = (q: any) => {
    if (q.type === 'JUDGE') {
        return [
            { value: '正确', label: '正确' },
            { value: '错误', label: '错误' }
        ];
    }
    return (q.options || []).map((text: string, i: number) => ({
        value: LETTERS[i],
        label: `${LETTERS[i]}. ${text}`
    }));
};

const optionClass = (q: any, value: string) => {
    const selected = q.type === 'MULTIPLE'
        ? (answers[q.questionId] || []).includes(value)
        : answers[q.questionId] === value;
    return selected
        ? 'border-brand bg-brand-soft text-ink-blue'
        : 'border-line bg-surface text-ink hover:bg-surface-2';
};

const selectOption = (q: any, value: string) => {
    answers[q.questionId] = value;
};

const toggleOption = (q: any, value: string) => {
    const current = Array.isArray(answers[q.questionId]) ? answers[q.questionId] : [];
    answers[q.questionId] = current.includes(value)
        ? current.filter((item: string) => item !== value)
        : [...current, value];
};

const buildBlueprint = async () => {
    const scheme: any = await getAssessment(courseId.value);
    const raw = scheme?.finalExam?.questionTypes || [];
    const allowed = ['SINGLE', 'MULTIPLE', 'JUDGE', 'BLANK'];
    let items = raw
        .filter((t: any) => allowed.includes(t.type))
        .map((t: any) => ({ type: t.type, count: t.count || 5, score: t.score || 2 }));
    if (!items.length) {
        items = [
            { type: 'SINGLE', count: 20, score: 2 },
            { type: 'MULTIPLE', count: 10, score: 3 },
            { type: 'JUDGE', count: 10, score: 1 }
        ];
    }
    const objectiveTotal = items.reduce((sum: number, t: any) => sum + (t.count || 0) * (t.score || 0), 0);
    const target = Number(scheme?.finalExam?.totalScore || 100);
    let chainTotal = 0;
    try {
        const summary: any = await getKnowledgeChainSummary(courseId.value);
        chainTotal = Number(summary?.chains || 0);
    } catch {
        chainTotal = 0;
    }
    const useChains = Math.min(Math.max(0, Number(chainCount.value) || 0), chainTotal);
    if (useChains > 0) {
        const remaining = Math.max(0, target - objectiveTotal);
        const score = remaining > 0 ? Math.round((remaining / useChains) * 10) / 10 : 10;
        items.push({ type: 'CHAIN', count: useChains, score });
    }
    return {
        totalScore: Math.max(target, objectiveTotal + useChains * (items[items.length - 1]?.type === 'CHAIN' ? items[items.length - 1].score : 0)),
        durationMinutes: scheme?.finalExam?.durationMinutes || 120,
        items
    };
};

const generate = async () => {
    if (!courseId.value) {
        ElMessage.warning('请先选择课程');
        return;
    }
    errorMsg.value = '';
    loading.value = true;
    try {
        const payload: any = { courseId: courseId.value, count: count.value };
        if (mode.value === 'exam') {
            payload.blueprint = await buildBlueprint();
        }
        const quizId = await createQuiz(payload);
        await router.replace({ query: { ...route.query, id: quizId } });
        quiz.value = await getQuiz(quizId);
        result.value = null;

        // 初始化作答容器，多选用数组，其余用字符串
        Object.keys(answers).forEach(k => delete answers[k]);
        for (const q of quiz.value.questions) {
            answers[q.questionId] = q.type === 'MULTIPLE' ? [] : '';
        }
    } catch (error: any) {
        errorMsg.value = error?.message || '组卷失败，请换一门有题的课程';
        ElMessage.error(errorMsg.value);
    } finally {
        loading.value = false;
    }
};

const submit = async () => {
    const payload = quiz.value.questions.map((q: any) => {
        const value = answers[q.questionId];
        let list: string[] = [];
        if (Array.isArray(value)) {
            list = [...value].sort();
        } else if (value) {
            list = [value];
        }
        return { questionId: q.questionId, answer: list };
    });

    submitting.value = true;
    try {
        result.value = await submitQuiz(quiz.value.id, payload);
        ElMessage.success('已交卷，这次结果已经影响复习计划');
    } finally {
        submitting.value = false;
    }
};

const markSelfReview = async (item: any, rating: number) => {
    try {
        await selfReviewQuiz(quiz.value.id, { [item.questionId]: rating });
        reviewed[item.questionId] = rating;
        ElMessage.success(rating === 2 ? '已记为答对' : rating === 1 ? '已记为部分掌握' : '已记为答错');
    } catch (error: any) {
        ElMessage.error(error?.message || '自评记录失败');
    }
};

const reset = () => {
    quiz.value = null;
    result.value = null;
    errorMsg.value = '';
    Object.keys(reviewed).forEach((k) => delete reviewed[Number(k)]);
    router.replace({ query: {} });
};

const reload = async () => {
    loadError.value = '';
    try {
        const data: any = await getCourses({ page: 1, size: 100 });
        const list = data?.records ?? (Array.isArray(data) ? data : []);
        courses.value = list;
        courseId.value = list[0]?.id ?? null;
    } catch (error) {
        console.error('quiz course load failed', error);
        loadError.value = '课程加载失败，请重试';
    }
};

onMounted(async () => {
    const id = Number(route.query.id || 0);
    if (id) {
        quiz.value = await getQuiz(id);
        if (quiz.value.status === 1) {
            result.value = await getQuizResult(id);
            for (const item of result.value.items || []) {
                if (item.selfRating != null) reviewed[item.questionId] = item.selfRating;
            }
        }
        return;
    }
    await reload();
});
</script>

