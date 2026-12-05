<template>
    <div class="space-y-4">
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
                <button type="button" class="rounded-md bg-brand px-4 py-2 text-sm text-white disabled:opacity-40" :disabled="loading" @click="generate">
                    {{ loading ? '生成中…' : mode === 'exam' ? '生成模拟卷' : '生成试卷' }}
                </button>
                <button v-if="result" type="button" class="rounded-md border border-line px-3 py-2 text-sm text-ink hover:bg-surface-2" @click="reset">再来一套</button>
            </div>
            <p class="mt-3 text-xs text-ink-muted">只抽单选、多选、判断、填空；主观题没法自动判分，不参与组卷。</p>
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
                        <template v-if="quiz.knowledgeCount">覆盖 {{ quiz.coverage }}%（{{ quiz.coveredKnowledgeCount }}/{{ quiz.knowledgeCount }} 知识点）</template>
                    </p>
                </div>
                <span class="text-xs text-ink-subtle">答完记得交卷</span>
            </header>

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
                <span class="text-sm text-ink-muted">分 · 共 {{ result.total }} 题 · 全对 {{ result.correctCount }} 题</span>
                <span v-if="result.totalScore" class="text-xs text-ink-muted">卷面 {{ result.earnedScore }} / {{ result.totalScore }}</span>
            </header>

            <div class="divide-y divide-line-soft px-4">
                <article v-for="item in result.items" :key="item.questionId" class="py-4">
                    <p class="text-sm font-medium leading-relaxed text-ink">{{ item.stem }}</p>
                    <div class="mt-2 flex flex-wrap items-center gap-2 text-xs">
                        <span class="rounded-full px-2 py-0.5" :class="item.score >= 1 ? 'bg-ok-soft text-ok' : item.score > 0 ? 'bg-warn-soft text-warn' : 'bg-danger-soft text-danger'">
                            {{ item.score >= 1 ? '答对' : item.score > 0 ? '部分对' : '答错' }}
                        </span>
                        <span class="text-ink-muted">你的答案：{{ (item.yourAnswer || []).join('、') || '未作答' }}</span>
                        <span class="text-ink-muted">正确答案：{{ (item.correctAnswer || []).join('、') }}</span>
                    </div>
                    <p v-if="item.analysis" class="mt-2 text-xs leading-relaxed text-ink-muted">解析：{{ item.analysis }}</p>
                </article>
            </div>
        </section>
    </div>
</template>

<script setup lang="ts">
import LoadError from '@/components/load-error.vue';
import { onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { createQuiz, getAssessment, getCourses, getQuiz, submitQuiz } from '@/api';

const courses = ref<any[]>([]);
const courseId = ref<number | null>(null);
const count = ref(10);
const mode = ref<'quick' | 'exam'>('quick');
const loading = ref(false);
const loadError = ref('');
const submitting = ref(false);
const quiz = ref<any>(null);
const result = ref<any>(null);
const answers = reactive<Record<string, any>>({});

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
    return {
        totalScore: scheme?.finalExam?.totalScore || 100,
        durationMinutes: scheme?.finalExam?.durationMinutes || 120,
        items
    };
};

const generate = async () => {
    if (!courseId.value) {
        ElMessage.warning('请先选择课程');
        return;
    }
    loading.value = true;
    try {
        const payload: any = { courseId: courseId.value, count: count.value };
    if (mode.value === 'exam') {
        payload.blueprint = await buildBlueprint();
    }
    const quizId = await createQuiz(payload);
        quiz.value = await getQuiz(quizId);
        result.value = null;

        // 初始化作答容器，多选用数组，其余用字符串
        Object.keys(answers).forEach(k => delete answers[k]);
        for (const q of quiz.value.questions) {
            answers[q.questionId] = q.type === 'MULTIPLE' ? [] : '';
        }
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

const reset = () => {
    quiz.value = null;
    result.value = null;
};

const reload = async () => {
    loadError.value = '';
    try {
        const data = await getCourses({ page: 1, size: 100 });
        courses.value = data.records;
        courseId.value = data.records[0]?.id ?? null;
    } catch (error: any) {
        loadError.value = error?.message || '课程加载失败';
    }
};

onMounted(reload);
</script>
