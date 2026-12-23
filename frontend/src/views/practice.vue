<template>
    <div class="practice practice-page w-full">
        <PracticeModeTabs />
        <button v-if="stage !== 'course'" type="button" class="header-back-button" @click="backFromHeader">
            <ArrowLeftIcon class="size-4" />
            {{ headerBackLabel }}
        </button>

        <LoadError v-if="loadError" :message="loadError" @retry="reload" />

        <!-- 1. 先选课程 -->
        <section v-if="stage === 'course'" class="stage">
            <div v-if="loadingCourses" class="course-grid">
                <div v-for="i in 4" :key="i" class="h-44 animate-pulse rounded-2xl border border-line bg-surface"></div>
            </div>

            <div v-else-if="courses.length" class="course-grid">
                <button
                    v-for="(course, i) in courses"
                    :key="course.id"
                    type="button"
                    class="course-card group"
                    @click="chooseCourse(course)"
                >
                    <div class="course-card-top">
                        <span class="course-no">{{ String(i + 1).padStart(2, '0') }}</span>
                        <h2 class="course-name" :title="course.name">{{ course.name }}</h2>
                    </div>
                    <div class="course-tags">
                        <span v-for="tag in courseTags(course)" :key="tag" class="course-tag">{{ tag }}</span>
                    </div>
                    <span class="course-enter">
                        进入课程
                        <ArrowRightIcon class="size-5 transition-transform group-hover:translate-x-1" />
                    </span>
                </button>
            </div>

            <div v-else class="empty-panel">
                <BookOpenIcon class="size-10 text-ink-subtle" />
                <h2>还没有课程</h2>
                <p>先去课程新建一门课，再回来做题。</p>
                <button type="button" class="primary-button" @click="router.push('/courses?create=1')">去新建课程</button>
            </div>
        </section>

        <!-- 2. 选章节 / 自主复习 -->
        <section v-else-if="stage === 'chapter'" class="stage">
            <button type="button" class="autonomous-card group" @click="startAutonomous">
                <span class="autonomous-icon"><ShuffleIcon class="size-7" /></span>
                <div class="min-w-0 flex-1 text-left">
                    <h2>自主复习</h2>
                    <p>
                        从这门课的全部 {{ bankQuestions.length }} 道题里随机抽题，不限定章节；
                        {{ parsedPracticeLimit == null ? '本次练全部题目' : `本次最多练 ${effectiveAutonomousCount} 题` }}。
                    </p>
                </div>
                <span class="autonomous-count">{{ effectiveAutonomousCount }} 题</span>
                <ArrowRightIcon class="size-6 shrink-0 transition-transform group-hover:translate-x-1" />
            </button>

            <div class="study-mode-switch" role="group" aria-label="做题模式">
                <button type="button" :class="{ active: !testMode }" @click="testMode = false">
                    <b>练习模式</b>
                    <span>每题提交后立即看解析</span>
                </button>
                <button type="button" :class="{ active: testMode }" @click="testMode = true">
                    <b>自测模式</b>
                    <span>整组做完再交卷，不提前看答案</span>
                </button>
            </div>

            <div class="practice-options">
                <label class="practice-option" for="practice-count-input">
                    <span>本次题量</span>
                    <input
                        id="practice-count-input"
                        v-model="practiceLimitInput"
                        type="number"
                        min="1"
                        step="1"
                        inputmode="numeric"
                        placeholder="全部"
                        class="practice-option-input"
                    />
                    <span class="practice-option-hint">题；留空 = 全部 {{ bankQuestions.length }} 题</span>
                </label>
                <label v-if="testMode" class="practice-option" for="test-time-input">
                    <span>自测限时</span>
                    <input
                        id="test-time-input"
                        v-model="testTimeLimitInput"
                        type="number"
                        min="1"
                        step="1"
                        inputmode="numeric"
                        placeholder="不限时"
                        class="practice-option-input"
                    />
                    <span class="practice-option-hint">分钟；留空 = 不限时</span>
                </label>
            </div>

            <button v-if="resumeSnapshot" type="button" class="resume-session" @click="resumeSession">
                继续上次练习
                <span>{{ resumeSnapshot.answered }}/{{ resumeSnapshot.questions?.length || 0 }} 题 · {{ resumeSnapshot.courseName }}</span>
            </button>

            <div class="chapter-head">
                <h2>按章节练习</h2>
                <div class="chapter-head-side">
                    <span v-if="!loadingChapters">已有题 {{ readyChapterCount }} / {{ chapters.length }} 章</span>
                    <button
                        v-if="!loadingChapters && zeroQuestionChapterCount > 0"
                        type="button"
                        class="prep-refresh"
                        :disabled="refreshingPrep"
                        @click="refreshQuestionPrep"
                    >
                        {{ refreshingPrep ? '刷新中…' : '刷新题量' }}
                    </button>
                </div>
            </div>
            <p v-if="!loadingChapters && zeroQuestionChapterCount > 0" class="prep-note">
                还有 {{ zeroQuestionChapterCount }} 章暂未出题（后台准备中、出题未完成或暂无知识点），已有题章节可直接练习。
            </p>

            <div v-if="loadingChapters" class="chapter-grid">
                <div v-for="i in 6" :key="i" class="h-28 animate-pulse rounded-xl border border-line bg-surface"></div>
            </div>
            <div v-else-if="chapters.length" class="chapter-grid">
                <button
                    v-for="chapter in chapters"
                    :key="chapter.id"
                    type="button"
                    class="chapter-card group"
                    :class="{ 'is-empty': chapterQuestionCount(chapter.id) === 0 }"
                    :disabled="chapterQuestionCount(chapter.id) === 0"
                    @click="startChapter(chapter)"
                >
                    <span class="chapter-no">{{ String(chapter.sort ?? 0).padStart(2, '0') }}</span>
                    <span class="chapter-title">{{ chapter.title }}</span>
                    <span class="chapter-meta">
                        {{ chapterQuestionCount(chapter.id) }} 题
                        <span
                            v-if="chapterQuestionCount(chapter.id) > 0 && parsedPracticeLimit != null && effectiveChapterCount(chapter.id) < chapterQuestionCount(chapter.id)"
                            class="text-ink-subtle"
                        >
                            · 本次 {{ effectiveChapterCount(chapter.id) }} 题
                        </span>
                        <span v-if="chapterQuestionCount(chapter.id) === 0" class="text-ink-subtle">{{ chapterPrepLabel(chapter.id) }}</span>
                        <ArrowRightIcon v-else class="size-4 transition-transform group-hover:translate-x-0.5" />
                    </span>
                </button>
            </div>
            <div v-else class="empty-panel">
                <p>这门课还没有章节。</p>
            </div>
        </section>

        <!-- 3. 答题会话 -->
        <section v-else class="stage session-stage">
            <header class="session-head">
                <div class="session-crumb">
                    <span>{{ sessionCourseLabel }}</span>
                    <span v-if="sessionChapter" class="text-ink-subtle">/</span>
                    <span v-if="sessionChapter" class="text-ink-muted">{{ sessionChapter }}</span>
                    <span class="text-ink-subtle">/</span>
                    <span class="text-ink-muted">{{ modeLabel }}</span>
                </div>
                <div v-if="questions.length && !finished" class="session-progress-text">
                    <span v-if="sessionTestMode" class="session-timer" :class="{ urgent: remainingSeconds > 0 && remainingSeconds <= 60 }">
                        {{ remainingSeconds > 0 ? countdownText : '不限时' }}
                    </span>
                    第 <b>{{ index + 1 }}</b> / {{ questions.length }} 题
                </div>
            </header>

            <div
                v-if="sessionMode === 'DUE' && duePendingCount && questions.length"
                class="mb-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-line bg-warn-soft px-3 py-2 text-xs text-warn"
            >
                <span>还有 {{ duePendingCount }} 个到期知识点暂时没有题目</span>
                <button type="button" class="font-medium underline" @click="router.push('/chapters')">去章节与资料生成</button>
            </div>

            <div v-if="questions.length && !finished" class="session-bar">
                <span :style="{ width: `${Math.round(((index + (result ? 1 : 0)) / questions.length) * 100)}%` }"></span>
            </div>

            <div v-if="loadingSession" class="question-loading">
                <div class="h-6 w-1/3 animate-pulse rounded bg-surface-2"></div>
                <div class="mt-5 h-10 w-4/5 animate-pulse rounded bg-surface-2"></div>
                <div v-for="i in 4" :key="i" class="mt-3 h-14 animate-pulse rounded-lg bg-surface-2"></div>
            </div>

            <div v-else-if="finished" class="finished-card">
                <span class="finished-kicker">{{ sessionTestMode ? 'SELF TEST COMPLETE' : 'SESSION COMPLETE' }}</span>
                <h1>{{ sessionTestMode ? '自测完成' : '这一组完成' }}</h1>
                <p>共作答 <b>{{ answered }}</b> 题，答对 <b>{{ correct }}</b> 题，用时 <b>{{ elapsedText }}</b>。</p>
                <div v-if="wrongQuestions.length" class="finished-wrong">
                    <p class="finished-wrong-title">需要回看</p>
                    <button v-for="item in wrongQuestions" :key="item.questionId" type="button" @click="jumpTo(item.index)">
                        {{ item.stem }}
                    </button>
                </div>
                <div class="finished-actions">
                    <button type="button" class="primary-button" @click="restart">再练一组</button>
                    <button type="button" class="secondary-button" @click="leaveSession">{{ ['AUTO', 'CHAPTER'].includes(sessionMode) ? '返回选章节' : headerBackLabel }}</button>
                </div>
            </div>

            <div v-else-if="!questions.length" class="empty-panel">
                <h2>{{ sessionMode === 'SINGLE' ? '题目不存在' : '当前范围没有题目' }}</h2>
                <p>{{ sessionMode === 'SINGLE' ? '这道题可能已被删除。' : '可能是资料还在准备题目，或 AI 生成失败。去章节与资料查看准备进度，失败可重试。' }}</p>
                <div class="flex gap-2">
                    <button type="button" class="primary-button" @click="leaveSession">返回选择</button>
                    <button v-if="sessionMode !== 'SINGLE'" type="button" class="secondary-button" @click="router.push({ path: '/chapters', query: selectedCourse ? { courseId: String(selectedCourse.id) } : {} })">去章节与资料</button>
                </div>
            </div>

            <div v-else class="session-grid">
                <article class="question-card">
                    <div class="question-meta">
                        <span class="type-pill">{{ typeText(current.type) }}</span>
                        <span v-if="current.difficulty" class="text-ink-subtle">难度 {{ current.difficulty }}</span>
                    </div>
                    <button v-if="!sessionTestMode" type="button" class="flag-button" :class="{ flagged: flagged[current.questionId] }" @click="toggleFlag">
                        {{ flagged[current.questionId] ? '已标记不确定' : '标记不确定' }}
                    </button>

                    <div v-if="hasSource" class="source-block">
                        <button
                            type="button"
                            class="source-toggle"
                            :aria-expanded="sourceOpen"
                            @click="toggleSource"
                        >
                            <BookOpenIcon class="size-4" />
                            <span>题目依据</span>
                            <span class="source-page">{{ sourcePageLabel }}</span>
                            <ChevronDownIcon class="source-chevron size-4" :class="{ open: sourceOpen }" />
                        </button>
                        <div v-if="sourceOpen" class="source-panel">
                            <p v-if="current.quote" class="source-quote">「{{ current.quote }}」</p>
                            <p v-if="sourceLoading" class="source-loading">正在加载该页原文…</p>
                            <p v-else-if="sourceContent" class="source-content">{{ sourceContent }}</p>
                            <p v-else-if="!current.quote" class="source-loading">该题没有保存原文片段。</p>
                            <button v-if="current.materialId" type="button" class="source-file-button" @click="openSourceFile">
                                打开来源文件
                            </button>
                        </div>
                    </div>

                    <transition name="question-swap" mode="out-in">
                        <div :key="index">
                            <h1 ref="stemEl" tabindex="-1" class="question-stem outline-none" :style="{ fontSize: stemFontSize }">{{ current.stem }}</h1>

                            <div v-if="isChoice" class="option-stack">
                                <button
                                    v-for="option in displayOptions"
                                    :key="option.value"
                                    type="button"
                                    class="option-button"
                                    :class="optionTone(option.value)"
                                    :aria-pressed="selectedValues.includes(option.value)"
                                    :disabled="!!result"
                                    @click="select(option.value)"
                                >
                                    <span class="option-badge">{{ option.badge }}</span>
                                    <span>{{ option.text }}</span>
                                </button>
                            </div>

                            <input
                                v-else-if="current.type === 'BLANK'"
                                v-model="blank"
                                class="answer-input"
                                placeholder="输入答案后提交"
                                :disabled="!!result"
                                @keyup.enter="submit"
                            />

                            <div v-else class="mt-6">
                                <textarea
                                    v-model="subjectiveAnswer"
                                    rows="7"
                                    class="answer-input resize-y"
                                    placeholder="输入你的答案"
                                    :disabled="!!result"
                                ></textarea>
                                <div class="mt-3 flex flex-wrap items-center gap-3">
                                    <button
                                        type="button"
                                        class="primary-button !h-9 !px-4 !text-sm"
                                        :disabled="!subjectiveAnswer.trim() || !!result || grading"
                                        @click="gradeSubjective"
                                    >{{ grading ? '判分中…' : 'AI 判分' }}</button>
                                    <button
                                        v-if="!revealed"
                                        type="button"
                                        class="text-sm text-ink-muted underline-offset-2 hover:underline"
                                        @click="revealAnswer"
                                    >显示参考答案</button>
                                </div>

                                <div v-if="gradeResult" class="grade-box">
                                    <div class="flex items-baseline gap-3">
                                        <b>{{ Math.round((gradeResult.score || 0) * 100) }} 分</b>
                                        <span>{{ gradeResult.comment }}</span>
                                    </div>
                                    <div v-for="(point, i) in gradeResult.points || []" :key="i" class="mt-2 flex gap-2">
                                        <span :class="point.hit ? 'text-ok' : 'text-danger'">{{ point.hit ? '✓' : '✕' }}</span>
                                        <span class="text-ink">{{ point.point }}</span>
                                        <span v-if="point.comment" class="text-ink-muted">{{ point.comment }}</span>
                                    </div>
                                </div>

                                <div v-if="revealed" class="reveal-box">
                                    <div><span>答案</span>{{ revealedAnswer || '—' }}</div>
                                    <div v-if="revealedAnalysis"><span>解析</span>{{ revealedAnalysis }}</div>
                                </div>
                            </div>

                            <div class="question-actions">
                                <template v-if="!result">
                                    <button
                                        v-if="isObjective"
                                        type="button"
                                        class="primary-button"
                                        :disabled="!canSubmit || submitting"
                                        @click="submit"
                                    >{{ submitting ? '提交中…' : '提交作答' }}</button>
                                    <template v-else-if="revealed || gradeResult">
                                        <button type="button" class="secondary-button" :disabled="submitting" @click="rate(0)">忘记</button>
                                        <button type="button" class="secondary-button" :disabled="submitting" @click="rate(1)">模糊</button>
                                        <button type="button" class="secondary-button" :disabled="submitting" @click="rate(2)">记住</button>
                                    </template>
                                    <button type="button" class="skip-link" @click="skip">跳过这题</button>
                                </template>
                                <button v-else type="button" class="primary-button" @click="next">
                                    {{ index + 1 === questions.length ? '查看结果' : '下一题' }}
                                </button>
                            </div>

                            <div v-if="result && !sessionTestMode" class="result-box" :class="resultTone">
                                <div class="flex items-baseline justify-between gap-3">
                                    <b>{{ result.score >= 1 ? '回答正确' : result.score > 0 ? '部分正确' : '回答错误' }}</b>
                                    <span v-if="result.nextDueDate" class="text-sm font-normal text-ink-muted">下次 {{ relativeDue(result.nextDueDate) }}</span>
                                </div>
                                <p>正确答案：{{ (result.correctAnswer || []).join('、') || '—' }}</p>
                                <p v-if="result.analysis">解析：{{ result.analysis }}</p>
                                <p v-if="result.masterySynced === false" class="text-sm">成绩已保存，掌握度统计会在一分钟内补上。</p>
                            </div>
                        </div>
                    </transition>
                </article>

                <aside class="progress-panel" aria-label="答题进度">
                    <div class="progress-panel-head">
                        <div>
                            <p class="aside-label">答题进度</p>
                            <p class="progress-summary">{{ answered }} / {{ questions.length }} 已答 · {{ correct }} 答对</p>
                        </div>
                        <span class="progress-legend"><i class="legend-dot is-correct"></i>对</span>
                        <span class="progress-legend"><i class="legend-dot is-wrong"></i>错</span>
                        <span class="progress-legend"><i class="legend-dot"></i>未答</span>
                    </div>

                    <div v-for="group in progressGroups" :key="group.type" class="progress-group">
                        <div class="progress-group-head">
                            <span>{{ group.label }}</span>
                            <span>{{ group.items.length }} 题</span>
                        </div>
                        <div class="progress-grid">
                            <button
                                v-for="item in group.items"
                                :key="item.questionId"
                                type="button"
                                class="progress-square"
                                :class="[item.state, { current: index === item.index }]"
                                :aria-current="index === item.index ? 'true' : undefined"
                                :aria-label="`第 ${item.index + 1} 题，${group.label}，${stateLabel(item.state)}`"
                                @click="jumpTo(item.index)"
                            >{{ item.index + 1 }}</button>
                        </div>
                    </div>
                </aside>
            </div>
        </section>
    </div>
</template>

<script setup lang="ts">
import LoadError from '@/components/load-error.vue';
import PracticeModeTabs from '@/components/practice-mode-tabs.vue';
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { ArrowLeftIcon, ArrowRightIcon, BookOpenIcon, ChevronDownIcon, ShuffleIcon } from '@lucide/vue';
import {
    aiGradeQuestion,
    getChapters,
    getCourses,
    getDueQuestions,
    getLatestPlan,
    getQuestion,
    getQuestions,
    getMaterialPages,
    getPredictionPaper,
    getWrongBookPage,
    rateQuestion,
    submitQuestionAnswer
} from '@/api';
import { http, openBlob } from '@/utils/request';
import type { Chapter, Course, GenerationPlan, MaterialPage, Question } from '@/api/types';

type Stage = 'course' | 'chapter' | 'session';
type SessionMode = 'AUTO' | 'CHAPTER' | 'SINGLE' | 'WRONG' | 'DUE' | 'PAPER';

interface PracticeQuestion {
    questionId: number;
    type: string;
    stem: string;
    options: string[];
    difficulty?: number;
    materialId?: number | null;
    sourceExamItemId?: number | null;
    pageNo?: number | null;
    quote?: string | null;
}

const router = useRouter();
const route = useRoute();
const stage = ref<Stage>('course');
const loadingCourses = ref(true);
const loadingChapters = ref(false);
const loadingSession = ref(false);
const loadError = ref('');
const courses = ref<Course[]>([]);
const chapters = ref<Chapter[]>([]);
const selectedCourse = ref<Course | null>(null);
const bankQuestions = ref<Question[]>([]);
const plan = ref<GenerationPlan | null>(null);
const refreshingPrep = ref(false);
const questions = ref<PracticeQuestion[]>([]);
const questionStates = ref<Record<number, 'unanswered' | 'correct' | 'wrong'>>({});
const sessionMode = ref<SessionMode>('AUTO');
const testMode = ref(false);
const practiceLimitInput = ref('');
const testTimeLimitInput = ref('');
const flagged = ref<Record<number, boolean>>({});
const remainingSeconds = ref(0);
let timerHandle: number | undefined;
const sessionTestMode = ref(false);
const sessionTimeLimitSeconds = ref(0);
const startedAt = ref(Date.now());
const resumeSnapshot = ref<any>(null);
const SNAPSHOT_KEY = 'cmmr-practice-session-v1';
const sessionChapter = ref('');
const duePendingCount = ref(0);
const sessionSource = ref<PracticeQuestion[]>([]);

const index = ref(0);
const correct = ref(0);
const answered = ref(0);
const submitting = ref(false);
const single = ref('');
const multiple = ref<string[]>([]);
const blank = ref('');
const result = ref<any>(null);
const revealed = ref(false);
const revealedAnswer = ref('');
const revealedAnalysis = ref('');
const subjectiveAnswer = ref('');
const grading = ref(false);
const gradeResult = ref<any>(null);
const sourceOpen = ref(false);
const sourceLoading = ref(false);
const sourceContent = ref('');
const startAt = ref(Date.now());
const stemEl = ref<HTMLElement | null>(null);
const hasSource = computed(() => Boolean(current.value?.quote || current.value?.materialId || current.value?.sourceExamItemId));

const sourcePageLabel = computed(() => {
    if (current.value?.pageNo) return `第 ${current.value.pageNo} 页`;
    if (current.value?.sourceExamItemId) return '真实考题';
    return current.value?.materialId ? '资料原文' : '';
});


const current = computed<any>(() => questions.value[index.value] || {});
const finished = computed(() => questions.value.length > 0 && index.value >= questions.value.length);
const wrongQuestions = computed(() => questions.value
    .map((q, i) => ({ ...q, index: i }))
    .filter((q) => questionStates.value[q.questionId] === 'wrong'));
const countdownText = computed(() => {
    const seconds = Math.max(0, remainingSeconds.value);
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
});

const elapsedText = computed(() => {
    const seconds = Math.max(0, Math.round((Date.now() - startedAt.value) / 1000));
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return m ? `${m} 分 ${s} 秒` : `${s} 秒`;
});
const singleQuestionId = computed(() => Number(route.query.questionId || 0));

const wrongReturnQuery = computed(() => {
    const query: Record<string, string> = {};
    if (route.query.courseId) query.courseId = String(route.query.courseId);
    if (route.query.chapterId) query.chapterId = String(route.query.chapterId);
    if (route.query.date) query.date = String(route.query.date);
    if (route.query.knowledgeId) query.knowledgeId = String(route.query.knowledgeId);
    return query;
});

const singleReturn = computed(() => route.query.from === 'bank'
    ? { label: '返回题库', path: '/questions', query: {} }
    : { label: '返回错题本', path: '/wrong-book', query: wrongReturnQuery.value });

const isWrongSession = computed(() => sessionMode.value === 'WRONG' || route.query.mode === 'wrong');
const isChoice = computed(() => ['SINGLE', 'MULTIPLE', 'JUDGE'].includes(current.value?.type));
const isObjective = computed(() => ['SINGLE', 'MULTIPLE', 'JUDGE', 'BLANK'].includes(current.value?.type));
const headerBackLabel = computed(() => {
    if (stage.value === 'chapter') return '全部课程';
    if (sessionMode.value === 'SINGLE') return singleReturn.value.label;
    if (sessionMode.value === 'WRONG') return '返回错题本';
    if (sessionMode.value === 'DUE') return '返回统计';
    if (sessionMode.value === 'PAPER') return '返回预测卷';
    return '退出练习';
});

const backFromHeader = () => {
    if (stage.value === 'chapter') {
        backToCourses();
        return;
    }
    leaveSession();
};

const courseTags = (course: Course) => {
    const text = course.description || '';
    const tags: string[] = [];
    if (/PPT/i.test(text)) tags.push('PPT');
    if (/PDF/i.test(text)) tags.push('PDF');
    if (/AI/i.test(text)) tags.push('AI 抽取');
    if (/真实|本地/.test(text) && !tags.length) tags.push('本地导入');
    if (!tags.length) tags.push('课程资料');
    return Array.from(new Set(tags)).slice(0, 3);
};

const relativeDue = (value: string) => {
    const date = new Date(`${value.slice(0, 10)}T00:00:00`);
    if (Number.isNaN(date.getTime())) return value;
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const days = Math.round((date.getTime() - today.getTime()) / 86400000);
    if (days <= 0) return '今天';
    if (days === 1) return '明天';
    if (days === 2) return '后天';
    return `${days} 天后`;
};

const progressGroups = computed(() => {
    const order = ['SINGLE', 'MULTIPLE', 'JUDGE', 'BLANK', 'SUBJECTIVE', 'COMPOSITE', 'CODE', 'IMAGE'];
    const groups = new Map<string, { type: string; label: string; items: { index: number; questionId: number; state: string }[] }>();
    questions.value.forEach((question, index) => {
        const type = order.includes(question.type) ? question.type : 'OTHER';
        if (!groups.has(type)) {
            groups.set(type, { type, label: type === 'OTHER' ? '其他' : typeText(question.type), items: [] });
        }
        groups.get(type)!.items.push({
            index,
            questionId: question.questionId,
            state: questionStates.value[question.questionId] || 'unanswered'
        });
    });
    return [...groups.values()].sort((a, b) => order.indexOf(a.type) - order.indexOf(b.type));
});

const stemFontSize = computed(() => {
    const length = (current.value?.stem || '').length;
    if (length <= 30) return 'clamp(24px, 1.8vw, 30px)';
    if (length <= 80) return 'clamp(20px, 1.5vw, 26px)';
    if (length <= 160) return 'clamp(17px, 1.25vw, 22px)';
    return 'clamp(15px, 1.1vw, 19px)';
});

const stateLabel = (state: string) => {
    if (state === 'correct') return '答对';
    if (state === 'wrong') return '答错';
    return '未答';
};

const markQuestionState = (score: number) => {
    questionStates.value[current.value.questionId] = score >= 1 ? 'correct' : 'wrong';
};

const jumpTo = async (target: number) => {
    if (target === index.value) return;
    index.value = target;
    resetCard();
    await nextTick();
    stemEl.value?.focus({ preventScroll: true });
};

const modeLabel = computed(() => {
    if (sessionMode.value === 'SINGLE') return '单题练习';
    if (sessionMode.value === 'WRONG') return '错题批量重练';
    if (sessionMode.value === 'DUE') return '今日待复习';
    if (sessionMode.value === 'PAPER') return '预测卷';
    if (sessionMode.value === 'CHAPTER') return '章节练习';
    return '自主复习';
});

const sessionCourseLabel = computed(() => {
    if (selectedCourse.value?.name) return selectedCourse.value.name;
    if (sessionMode.value === 'DUE') return '全部课程';
    if (sessionMode.value === 'PAPER') return '预测卷';
    return '错题重练';
});

const typeMap: Record<string, string> = {
    SINGLE: '单选',
    MULTIPLE: '多选',
    JUDGE: '判断',
    BLANK: '填空',
    SUBJECTIVE: '主观',
    CODE: '代码',
    COMPOSITE: '综合',
    IMAGE: '图片'
};
const typeText = (type: string) => typeMap[type] || type || '题目';

const displayOptions = computed(() => {
    if (current.value?.type === 'JUDGE') {
        return [
            { value: '正确', badge: '✓', text: '正确' },
            { value: '错误', badge: '✕', text: '错误' }
        ];
    }
    return (current.value?.options || []).map((text: string, i: number) => ({
        value: String.fromCharCode(65 + i),
        badge: String.fromCharCode(65 + i),
        text
    }));
});

const selectedValues = computed(() => {
    if (current.value?.type === 'MULTIPLE') return multiple.value;
    return single.value ? [single.value] : [];
});

const canSubmit = computed(() => {
    if (current.value?.type === 'MULTIPLE') return multiple.value.length > 0;
    if (current.value?.type === 'BLANK') return blank.value.trim().length > 0;
    return single.value !== '';
});

const resultTone = computed(() => {
    if (!result.value) return '';
    if (result.value.score >= 1) return 'is-ok';
    return result.value.score > 0 ? 'is-part' : 'is-bad';
});

const optionTone = (value: string) => {
    if (sessionTestMode.value && result.value) return selectedValues.value.includes(value) ? 'is-selected' : '';
    if (!result.value) return selectedValues.value.includes(value) ? 'is-selected' : '';
    const correctAnswer = result.value.correctAnswer || [];
    if (correctAnswer.includes(value)) return 'is-correct';
    return selectedValues.value.includes(value) ? 'is-wrong' : 'is-muted';
};

const select = (value: string) => {
    if (result.value) return;
    if (current.value.type === 'MULTIPLE') {
        const i = multiple.value.indexOf(value);
        if (i >= 0) multiple.value.splice(i, 1);
        else multiple.value.push(value);
        return;
    }
    single.value = value;
};

const openSourceFile = async () => {
    if (!current.value?.materialId) return;
    await openBlob(`/materials/${current.value.materialId}/preview`);
};

const toggleSource = async () => {
    if (sourceOpen.value) {
        sourceOpen.value = false;
        return;
    }
    sourceOpen.value = true;
    if (!current.value?.materialId || sourceContent.value) {
        return;
    }
    sourceLoading.value = true;
    try {
        const pages: MaterialPage[] = await getMaterialPages(current.value.materialId);
        const page = pages.find((item) => item.pageNo === current.value.pageNo);
        sourceContent.value = page?.content || current.value.quote || '';
    } catch {
        sourceContent.value = current.value.quote || '';
    } finally {
        sourceLoading.value = false;
    }
};

const resetCard = () => {
    single.value = '';
    multiple.value = [];
    blank.value = '';
    result.value = null;
    revealed.value = false;
    revealedAnswer.value = '';
    revealedAnalysis.value = '';
    subjectiveAnswer.value = '';
    gradeResult.value = null;
    sourceOpen.value = false;
    sourceLoading.value = false;
    sourceContent.value = '';
    startAt.value = Date.now();
};

const loadCourses = async () => {
    loadingCourses.value = true;
    loadError.value = '';
    try {
        const data = await getCourses({ page: 1, size: 100 });
        courses.value = data.records || [];
    } catch (error: any) {
        loadError.value = error?.message || '课程加载失败';
    } finally {
        loadingCourses.value = false;
    }
};

const fetchBank = async (courseId: number) => {
    const all: Question[] = [];
    const pageSize = 100;
    let page = 1;
    while (true) {
        const data = await getQuestions({ page, size: pageSize, courseId });
        const rows = data.records || [];
        all.push(...rows.filter((q) => !q.reviewStatus || q.reviewStatus === 'ACCEPTED'));
        const total = Number(data.total || 0);
        if (rows.length < pageSize || (total > 0 && page * pageSize >= total)) break;
        if (!rows.length) break;
        page += 1;
    }
    return all;
};

const chooseCourse = async (course: Course) => {
    selectedCourse.value = course;
    stage.value = 'chapter';
    loadingChapters.value = true;
    chapters.value = [];
    bankQuestions.value = [];
    plan.value = null;
    try {
        const [chapterList, bank, latestPlan] = await Promise.all([
            getChapters(course.id),
            fetchBank(course.id),
            getLatestPlan(course.id).catch(() => null)
        ]);
        chapters.value = chapterList;
        bankQuestions.value = bank;
        plan.value = latestPlan;
    } catch (error: any) {
        loadError.value = error?.message || '章节加载失败';
    } finally {
        loadingChapters.value = false;
    }
};

const chapterQuestionCount = (chapterId: number) =>
    bankQuestions.value.filter((q) => q.chapterId === chapterId).length;

const parsedPracticeLimit = computed(() => {
    const value = Number(practiceLimitInput.value);
    return Number.isFinite(value) && value > 0 ? Math.floor(value) : null;
});
const requestedTimeLimitSeconds = computed(() => {
    const minutes = Number(testTimeLimitInput.value);
    return Number.isFinite(minutes) && minutes > 0 ? Math.floor(minutes * 60) : 0;
});
const effectivePracticeCount = (available: number) => {
    if (available <= 0) return 0;
    if (parsedPracticeLimit.value == null) return available;
    return Math.min(parsedPracticeLimit.value, available);
};
const effectiveAutonomousCount = computed(() => effectivePracticeCount(bankQuestions.value.length));
const effectiveChapterCount = (chapterId: number) => effectivePracticeCount(chapterQuestionCount(chapterId));

const readyChapterCount = computed(() =>
    chapters.value.filter((chapter) => chapterQuestionCount(chapter.id) > 0).length);
const zeroQuestionChapterCount = computed(() =>
    chapters.value.filter((chapter) => chapterQuestionCount(chapter.id) === 0).length);

const chapterPrepLabel = (chapterId: number) => {
    const task = plan.value?.chapters?.find((item) => item.chapterId === chapterId);
    if (task) {
        if (['PENDING', 'RUNNING', 'STALE'].includes(task.status)) return '后台准备中';
        if (task.status === 'FAILED') return '出题未完成';
    }
    if (plan.value && (plan.value.missingChapters || 0) > 0) return '暂无知识点';
    return '暂未出题';
};

const refreshQuestionPrep = async () => {
    const course = selectedCourse.value;
    if (!course || refreshingPrep.value) return;
    refreshingPrep.value = true;
    try {
        const [bank, latestPlan] = await Promise.all([
            fetchBank(course.id),
            getLatestPlan(course.id).catch(() => null)
        ]);
        bankQuestions.value = bank;
        plan.value = latestPlan;
    } catch (error: any) {
        ElMessage.error(error?.message || '刷新题量失败');
    } finally {
        refreshingPrep.value = false;
    }
};

const shuffle = <T,>(list: T[]) => {
    const copy = [...list];
    for (let i = copy.length - 1; i > 0; i -= 1) {
        const j = Math.floor(Math.random() * (i + 1));
        [copy[i], copy[j]] = [copy[j], copy[i]];
    }
    return copy;
};

const toPracticeQuestions = (list: Question[], preserveOrder = false, limit: number | null = null) => {
    const ordered = preserveOrder ? [...list] : shuffle(list);
    const picked = limit == null
        ? ordered
        : ordered.slice(0, Math.max(0, Math.min(Math.floor(limit), ordered.length)));
    return picked.map((q) => ({
        questionId: q.id,
        type: q.type,
        stem: q.stem,
        options: q.options || [],
        difficulty: q.difficulty,
        materialId: q.materialId,
        sourceExamItemId: q.sourceExamItemId,
        pageNo: q.pageNo,
        quote: q.quote
    }));
};

const stopTimer = () => {
    if (timerHandle !== undefined) {
        window.clearInterval(timerHandle);
        timerHandle = undefined;
    }
};

const startTimer = () => {
    stopTimer();
    remainingSeconds.value = 0;
    if (!sessionTestMode.value || sessionTimeLimitSeconds.value <= 0) return;
    remainingSeconds.value = sessionTimeLimitSeconds.value;
    timerHandle = window.setInterval(() => {
        if (remainingSeconds.value <= 1) {
            remainingSeconds.value = 0;
            stopTimer();
            index.value = questions.value.length;
            clearSnapshot();
            ElMessage.warning('自测限时结束，已自动交卷');
            return;
        }
        remainingSeconds.value -= 1;
    }, 1000);
};

const toggleFlag = () => {
    const id = current.value?.questionId;
    if (!id) return;
    flagged.value[id] = !flagged.value[id];
    persistSession();
};

const persistSession = () => {
    if (stage.value !== 'session' || !questions.value.length) return;
    localStorage.setItem(SNAPSHOT_KEY, JSON.stringify({
        questions: questions.value,
        index: index.value,
        states: questionStates.value,
        answered: answered.value,
        correct: correct.value,
        mode: sessionMode.value,
        chapter: sessionChapter.value,
        duePendingCount: duePendingCount.value,
        courseId: selectedCourse.value?.id || null,
        courseName: selectedCourse.value?.name || '',
        testMode: sessionTestMode.value,
        timeLimitSeconds: sessionTimeLimitSeconds.value,
        flagged: flagged.value,
        savedAt: Date.now()
    }));
};

const clearSnapshot = () => {
    localStorage.removeItem(SNAPSHOT_KEY);
    resumeSnapshot.value = null;
};

const loadSnapshot = () => {
    try {
        const raw = localStorage.getItem(SNAPSHOT_KEY);
        if (!raw) return;
        const data = JSON.parse(raw);
        if (!Array.isArray(data.questions) || !data.questions.length) return;
        resumeSnapshot.value = data;
    } catch {
        clearSnapshot();
    }
};

const resumeSession = () => {
    const data = resumeSnapshot.value;
    if (!data?.questions?.length) return;
    questions.value = data.questions;
    sessionSource.value = [...data.questions];
    index.value = Number(data.index || 0);
    questionStates.value = data.states || {};
    answered.value = Number(data.answered || 0);
    correct.value = Number(data.correct || 0);
    sessionMode.value = data.mode || 'AUTO';
    sessionChapter.value = data.chapter || '';
    duePendingCount.value = Number(data.duePendingCount || 0);
    sessionTestMode.value = Boolean(data.testMode);
    testMode.value = Boolean(data.testMode);
    sessionTimeLimitSeconds.value = Number(data.timeLimitSeconds || 0);
    flagged.value = data.flagged || {};
    selectedCourse.value = courses.value.find((c) => c.id === data.courseId) || null;
    startedAt.value = Date.now();
    resetCard();
    stage.value = 'session';
    startTimer();
};

const beginSession = (list: Question[], mode: SessionMode, chapterTitle = '',
                      preserveOrder = false, limit: number | null = null) => {
    if (!list.length) {
        ElMessage.info('这个范围还没有题目');
        return;
    }
    questions.value = toPracticeQuestions(list, preserveOrder, limit);
    if (!questions.value.length) {
        ElMessage.info('这个范围还没有题目');
        return;
    }
    questionStates.value = {};
    sessionSource.value = [...questions.value];
    sessionMode.value = mode;
    sessionChapter.value = chapterTitle;
    sessionTestMode.value = testMode.value;
    sessionTimeLimitSeconds.value = sessionTestMode.value ? requestedTimeLimitSeconds.value : 0;
    flagged.value = {};
    index.value = 0;
    answered.value = 0;
    correct.value = 0;
    resetCard();
    startedAt.value = Date.now();
    stage.value = 'session';
    startTimer();
    persistSession();
};

const startAutonomous = () =>
    beginSession(bankQuestions.value, 'AUTO', '', false,
        parsedPracticeLimit.value == null ? null : effectiveAutonomousCount.value);

const startChapter = (chapter: Chapter) => {
    const list = bankQuestions.value.filter((q) => q.chapterId === chapter.id);
    beginSession(list, 'CHAPTER', chapter.title, false,
        parsedPracticeLimit.value == null ? null : effectivePracticeCount(list.length));
};

const loadSingleIntoSession = (detail: Question) => {
    questions.value = [{
        questionId: detail.id,
        type: detail.type,
        stem: detail.stem,
        options: detail.options || [],
        difficulty: detail.difficulty,
        materialId: detail.materialId,
        sourceExamItemId: detail.sourceExamItemId,
        pageNo: detail.pageNo,
        quote: detail.quote
    }];
    questionStates.value = {};
    sessionSource.value = [...questions.value];
    sessionMode.value = 'SINGLE';
    sessionChapter.value = '';
    sessionTestMode.value = false;
    sessionTimeLimitSeconds.value = 0;
    testMode.value = false;
    index.value = 0;
    answered.value = 0;
    correct.value = 0;
    resetCard();
    startedAt.value = Date.now();
    stage.value = 'session';
    persistSession();
};

const startSingle = async (questionId: number) => {
    loadingSession.value = true;
    loadError.value = '';
    try {
        const detail = await getQuestion(questionId);
        selectedCourse.value = courses.value.find((c) => c.id === detail.courseId) || null;
        loadSingleIntoSession(detail);
    } catch (error: any) {
        loadError.value = error?.message || '题目加载失败';
    } finally {
        loadingSession.value = false;
    }
};

const startWrongSession = async () => {
    const courseId = Number(route.query.courseId || 0) || null;
    const chapterId = Number(route.query.chapterId || 0) || null;
    const date = typeof route.query.date === 'string' ? route.query.date : null;
    const knowledgeId = Number(route.query.knowledgeId || 0) || null;
    const questionType = typeof route.query.type === 'string' ? route.query.type : null;
    loadingSession.value = true;
    loadError.value = '';
    try {
        const wrong: any = await getWrongBookPage({
            page: 1,
            size: 100,
            courseId,
            chapterId,
            date,
            knowledgeId,
            type: questionType || null
        });
        const list = (wrong?.records || []).filter((q: any) => !q.reviewStatus || q.reviewStatus === 'ACCEPTED');
        selectedCourse.value = courses.value.find((c) => c.id === courseId) || null;
        const chapterTitle = chapterId && courseId
            ? (await getChapters(courseId)).find((c) => c.id === chapterId)?.title || ''
            : '';
        if (!list.length) {
            stage.value = 'chapter';
            questions.value = [];
            loadError.value = '当前错题筛选下没有题目';
            return;
        }
        sessionMode.value = 'WRONG';
        sessionChapter.value = chapterTitle;
        sessionTestMode.value = false;
        sessionTimeLimitSeconds.value = 0;
        testMode.value = false;
        questions.value = toPracticeQuestions(list);
        sessionSource.value = [...questions.value];
        questionStates.value = {};
        index.value = 0;
        answered.value = 0;
        correct.value = 0;
        resetCard();
        startedAt.value = Date.now();
        stage.value = 'session';
        persistSession();
    } catch (error: any) {
        loadError.value = error?.message || '错题加载失败';
    } finally {
        loadingSession.value = false;
    }
};

const startDueSession = async () => {
    const courseId = Number(route.query.courseId || 0) || null;
    loadingSession.value = true;
    loadError.value = '';
    try {
        const data: any = await getDueQuestions(50, courseId);
        const list = (data?.questions || []).map((q: any) => ({
            id: q.questionId,
            questionId: q.questionId,
            courseId,
            chapterId: q.chapterId || null,
            knowledgeId: q.knowledgeId,
            type: q.type,
            stem: q.stem,
            options: q.options || [],
            difficulty: q.difficulty,
            reviewStatus: 'ACCEPTED'
        }));
        if (!list.length) {
            stage.value = 'chapter';
            questions.value = [];
            duePendingCount.value = 0;
            const pending = data?.pendingKnowledgeIds || [];
            loadError.value = pending.length
                ? '今日到期知识点暂时没有题目，可去章节与资料生成题目'
                : '今天没有到期复习题目';
            return;
        }
        duePendingCount.value = (data?.pendingKnowledgeIds || []).length;
        selectedCourse.value = courses.value.find((c) => c.id === courseId) || null;
        beginSession(list, 'DUE', '', true);
    } catch (error: any) {
        loadError.value = error?.message || '今日待复习加载失败';
    } finally {
        loadingSession.value = false;
    }
};

const startPaperSession = async () => {
    const paperId = Number(route.query.paperId || 0) || 0;
    if (!paperId) {
        loadError.value = '预测卷不存在';
        stage.value = 'course';
        return;
    }
    loadingSession.value = true;
    loadError.value = '';
    try {
        const detail: any = await getPredictionPaper(paperId);
        const list = (detail.questions || []).map((q: any) => ({
            id: q.id,
            questionId: q.id,
            courseId: q.courseId || detail.courseId,
            chapterId: q.chapterId || null,
            knowledgeId: q.knowledgeId,
            type: q.type,
            stem: q.stem,
            options: q.options || [],
            difficulty: q.difficulty,
            materialId: q.materialId,
            pageNo: q.pageNo,
            quote: q.quote,
            reviewStatus: 'ACCEPTED'
        }));
        if (!list.length) {
            throw new Error('这套预测卷里的题目已不可用');
        }
        selectedCourse.value = courses.value.find((c: Course) => c.id === detail.courseId) || null;
        beginSession(list, 'PAPER', detail.title || '预测卷', true);
    } catch (error: any) {
        loadError.value = error?.message || '预测卷加载失败';
        stage.value = 'course';
    } finally {
        loadingSession.value = false;
    }
};

const backToCourses = () => {
    clearSnapshot();
    stage.value = 'course';
    selectedCourse.value = null;
    chapters.value = [];
    bankQuestions.value = [];
};

const leaveSession = () => {
    stopTimer();
    if (sessionMode.value === 'SINGLE') {
        router.push({ path: singleReturn.value.path, query: singleReturn.value.query });
        return;
    }
    if (sessionMode.value === 'WRONG') {
        router.push({ path: '/wrong-book', query: wrongReturnQuery.value });
        return;
    }
    if (sessionMode.value === 'DUE') {
        router.push({
            path: '/stats',
            query: selectedCourse.value ? { courseId: String(selectedCourse.value.id) } : {}
        });
        return;
    }
    if (sessionMode.value === 'PAPER') {
        router.push({
            path: '/predict',
            query: selectedCourse.value ? { courseId: String(selectedCourse.value.id) } : {}
        });
        return;
    }
    stage.value = 'chapter';
    questions.value = [];
    clearSnapshot();
    resetCard();
};

const restart = () => {
    if (!sessionSource.value.length) return;
    // DUE 会话顺序承载后端综合题优先策略，预测卷保持套卷顺序，重练时不能再次打乱
    questions.value = ['DUE', 'PAPER'].includes(sessionMode.value) ? [...sessionSource.value] : shuffle(sessionSource.value);
    questionStates.value = {};
    index.value = 0;
    answered.value = 0;
    correct.value = 0;
    resetCard();
    flagged.value = {};
    startedAt.value = Date.now();
    startTimer();
    persistSession();
};

const buildAnswer = () => {
    if (current.value.type === 'MULTIPLE') return [...multiple.value].sort();
    if (current.value.type === 'BLANK') return [blank.value.trim()];
    return [single.value];
};

const submit = async () => {
    if (!canSubmit.value) {
        ElMessage.warning('请先作答');
        return;
    }
    submitting.value = true;
    try {
        const data = await submitQuestionAnswer(
            current.value.questionId,
            buildAnswer(),
            Date.now() - startAt.value
        );
        result.value = data;
        markQuestionState(data.score);
        answered.value += 1;
        if (data.score >= 1) correct.value += 1;
        persistSession();
    } finally {
        submitting.value = false;
    }
};

const revealAnswer = async () => {
    const detail = await http.get<Question>(`/questions/${current.value.questionId}`);
    revealedAnswer.value = (detail.answer || []).join('、');
    revealedAnalysis.value = detail.analysis || '';
    revealed.value = true;
};

const gradeSubjective = async () => {
    if (!subjectiveAnswer.value.trim()) return;
    grading.value = true;
    try {
        gradeResult.value = await aiGradeQuestion(current.value.questionId, subjectiveAnswer.value.trim());
    } finally {
        grading.value = false;
    }
};

const rate = async (rating: number) => {
    submitting.value = true;
    try {
        const answerText = isObjective.value ? JSON.stringify(buildAnswer()) : JSON.stringify([subjectiveAnswer.value.trim()]);
        const data = await rateQuestion(current.value.questionId, rating, Date.now() - startAt.value, answerText);
        result.value = data;
        markQuestionState(data.score);
        answered.value += 1;
        if (data.score >= 1) correct.value += 1;
        persistSession();
    } finally {
        submitting.value = false;
    }
};

const next = async () => {
    index.value += 1;
    resetCard();
    if (index.value >= questions.value.length) {
        stopTimer();
        clearSnapshot();
    } else {
        persistSession();
    }
    await nextTick();
    stemEl.value?.focus({ preventScroll: true });
};

const skip = () => next();

const reload = () => {
    loadError.value = '';
    if (stage.value === 'course') loadCourses();
    else if (selectedCourse.value) chooseCourse(selectedCourse.value);
};

const handleKey = (event: KeyboardEvent) => {
    if (stage.value !== 'session' || finished.value) return;
    const target = event.target as HTMLElement | null;
    if (target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)) return;
    if (event.key === 'Enter') {
        if (result.value && !sessionTestMode.value) {
            event.preventDefault();
            next();
            return;
        }
        if (!result.value && canSubmit.value) {
            event.preventDefault();
            submit();
        }
        return;
    }
    if (!isChoice.value || result.value) return;
    const position = Number(event.key) - 1;
    const option = displayOptions.value[position];
    if (option) {
        event.preventDefault();
        select(option.value);
    }
};

onMounted(async () => {
    loadSnapshot();
    window.addEventListener('keydown', handleKey);
    await loadCourses();
    if (route.query.mode === 'wrong') {
        await startWrongSession();
        return;
    }
    if (route.query.mode === 'due') {
        await startDueSession();
        return;
    }
    if (route.query.mode === 'predict') {
        await startPaperSession();
        return;
    }
    if (singleQuestionId.value) await startSingle(singleQuestionId.value);
});

watch(() => route.query.questionId, async (value) => {
    if (Number(value || 0)) await startSingle(Number(value));
});

onUnmounted(() => {
    window.removeEventListener('keydown', handleKey);
    stopTimer();
});
</script>

<style scoped>
.practice-page {
    min-height: calc(100vh - 7.5rem);
    color: var(--color-ink);
}
.study-mode-switch {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    column-gap: 16px;
    row-gap: 16px;
    margin: 0 0 18px;
    padding: 0 2px;
}
.study-mode-switch button {
    display: flex;
    flex-direction: column;
    gap: 4px;
    border: 1px solid var(--color-line);
    border-radius: 12px;
    background: var(--color-surface);
    padding: 13px 16px;
    text-align: left;
    transition: border-color 160ms, background 160ms;
}
.study-mode-switch button b {
    font-size: 13px;
    font-weight: 650;
}
.study-mode-switch button span {
    color: var(--color-ink-muted);
    font-size: 12px;
}
.study-mode-switch button.active {
    border-color: var(--color-brand);
    background: var(--color-brand-soft);
}
.practice-options {
    display: flex;
    flex-wrap: wrap;
    gap: 10px 16px;
    margin: 0 2px 18px;
}
.practice-option {
    display: inline-flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 6px;
    border: 1px solid var(--color-line);
    border-radius: 10px;
    background: var(--color-surface);
    padding: 8px 12px;
    color: var(--color-ink-muted);
    font-size: 12px;
}
.practice-option-input {
    width: 72px;
    border: 1px solid var(--color-line);
    border-radius: 6px;
    background: var(--color-surface);
    color: var(--color-ink);
    padding: 4px 8px;
    font-size: 13px;
}
.practice-option-input::placeholder {
    color: var(--color-ink-subtle);
}
.practice-option-hint {
    color: var(--color-ink-subtle);
    font-size: 12px;
}
.resume-session {
    display: flex;
    width: 100%;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    margin-bottom: 18px;
    border: 1px dashed color-mix(in srgb, var(--color-brand) 45%, var(--color-line));
    border-radius: 10px;
    padding: 11px 14px;
    color: var(--color-brand);
    font-size: 13px;
    font-weight: 600;
}
.resume-session span {
    color: var(--color-ink-muted);
    font-size: 12px;
    font-weight: 400;
}
.finished-wrong {
    width: min(100%, 560px);
    margin: 18px auto 0;
    text-align: left;
}
.finished-wrong-title {
    margin-bottom: 7px;
    color: var(--color-ink-subtle);
    font-size: 11px;
    font-weight: 700;
    letter-spacing: 0.12em;
}
.finished-wrong button {
    display: block;
    width: 100%;
    overflow: hidden;
    border-bottom: 1px solid var(--color-line);
    padding: 8px 0;
    color: var(--color-ink-muted);
    font-size: 13px;
    line-height: 1.5;
    text-align: left;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.finished-wrong button:hover {
    color: var(--color-brand);
}
.stage {
    width: 100%;
    padding: 10px 4px 40px;
}
.practice .practice-workspace-tabs {
    display: flex;
    gap: 4px;
    margin-bottom: 14px;
    border-bottom: 1px solid var(--color-line);
    padding-bottom: 8px;
}
.workspace-tab {
    border-radius: 6px;
    padding: 6px 14px;
    color: var(--color-ink-muted);
    font-size: 13px;
    text-decoration: none;
}
.workspace-tab:hover { background: var(--color-surface-2); color: var(--color-ink); }
.workspace-tab.active { background: var(--color-brand-soft); color: var(--color-brand); font-weight: 600; }
.header-back-button {
    margin-bottom: 10px;
}
.header-back-button {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    color: var(--color-ink-muted);
    font-size: 14px;
    white-space: nowrap;
}
.header-back-button:hover {
    color: var(--color-ink);
}
.stage-head {
    margin-bottom: 30px;
}
.stage-eyebrow {
    color: var(--color-brand);
    font-size: 11px;
    font-weight: 700;
    letter-spacing: 0.18em;
}
.stage-title {
    margin-top: 8px;
    color: var(--color-ink-strong);
    font-size: clamp(30px, 2.4vw, 46px);
    font-weight: 650;
    letter-spacing: -0.035em;
    line-height: 1.1;
}
.stage-subtitle {
    margin-top: 10px;
    color: var(--color-ink-muted);
    font-size: clamp(14px, 1vw, 17px);
}
.course-grid {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(min(100%, 390px), 1fr));
    gap: 18px;
}
.course-card {
    display: flex;
    min-height: 190px;
    flex-direction: column;
    align-items: stretch;
    gap: 16px;
    border: 1px solid var(--color-line);
    border-radius: 18px;
    background: var(--color-surface);
    padding: 26px;
    text-align: left;
    transition: border-color 160ms, box-shadow 160ms, transform 160ms;
}
.course-card-top {
    display: flex;
    align-items: center;
    gap: 16px;
}
.course-card:hover {
    border-color: color-mix(in srgb, var(--color-brand) 45%, var(--color-line));
    box-shadow: 0 18px 40px rgb(28 50 90 / 0.08);
    transform: translateY(-2px);
}
.course-no {
    display: grid;
    width: 48px;
    height: 48px;
    flex: none;
    place-items: center;
    border-radius: 12px;
    background: var(--color-brand-soft);
    color: var(--color-ink-blue);
    font-size: 13px;
    font-weight: 700;
    letter-spacing: 0.04em;
}
.course-name {
    color: var(--color-ink-strong);
    font-size: clamp(19px, 1.4vw, 25px);
    font-weight: 650;
    letter-spacing: -0.02em;
    line-height: 1.25;
}
.course-tags {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
}
.course-tag {
    border: 1px solid var(--color-line);
    border-radius: 6px;
    padding: 3px 8px;
    color: var(--color-ink-muted);
    font-size: 11px;
    line-height: 1.4;
}
.course-enter {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    margin-top: auto;
    align-self: flex-end;
    color: var(--color-brand);
    font-size: 12px;
    font-weight: 650;
    white-space: nowrap;
}
.autonomous-card {
    display: flex;
    width: 100%;
    align-items: center;
    gap: 18px;
    border: 1px solid color-mix(in srgb, var(--color-brand) 26%, var(--color-line));
    border-radius: 16px;
    background: color-mix(in srgb, var(--color-brand) 5%, var(--color-surface));
    padding: 24px 26px;
    text-align: left;
    transition: border-color 160ms, background 160ms;
}
.autonomous-card:hover {
    border-color: var(--color-brand);
    background: color-mix(in srgb, var(--color-brand) 8%, var(--color-surface));
}
.autonomous-icon {
    display: grid;
    width: 54px;
    height: 54px;
    flex: none;
    place-items: center;
    border-radius: 14px;
    background: var(--color-surface);
    color: var(--color-brand);
}
.autonomous-card h2 {
    color: var(--color-ink-strong);
    font-size: 20px;
    font-weight: 650;
}
.autonomous-card p {
    margin-top: 4px;
    color: var(--color-ink-muted);
    font-size: 13px;
}
.autonomous-count {
    color: var(--color-ink-muted);
    font-size: 13px;
    white-space: nowrap;
}
.chapter-head {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    margin: 34px 0 14px;
}
.chapter-head h2 {
    color: var(--color-ink-strong);
    font-size: 18px;
    font-weight: 650;
}
.chapter-head span {
    color: var(--color-ink-subtle);
    font-size: 12px;
}
.chapter-head-side {
    display: flex;
    align-items: center;
    gap: 10px;
}
.prep-refresh {
    border: 0;
    background: transparent;
    color: var(--color-brand);
    font-size: 12px;
    font-weight: 600;
    cursor: pointer;
    padding: 0;
}
.prep-refresh:hover:not(:disabled) {
    text-decoration: underline;
}
.prep-refresh:disabled {
    color: var(--color-ink-subtle);
    cursor: default;
}
.prep-note {
    margin: -4px 0 14px;
    color: var(--color-ink-muted);
    font-size: 12px;
    line-height: 1.5;
}
.chapter-grid {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(min(100%, 280px), 1fr));
    gap: 12px;
}
.chapter-card {
    display: flex;
    min-height: 112px;
    flex-direction: column;
    align-items: flex-start;
    border: 1px solid var(--color-line);
    border-radius: 13px;
    background: var(--color-surface);
    padding: 17px 18px;
    text-align: left;
    transition: border-color 150ms, background 150ms;
}
.chapter-card:hover:not(:disabled) {
    border-color: color-mix(in srgb, var(--color-brand) 45%, var(--color-line));
    background: color-mix(in srgb, var(--color-brand) 3%, var(--color-surface));
}
.chapter-card.is-empty {
    cursor: not-allowed;
    opacity: 0.52;
}
.chapter-no {
    color: var(--color-ink-subtle);
    font-size: 10px;
    font-weight: 650;
    letter-spacing: 0.08em;
}
.chapter-title {
    display: -webkit-box;
    margin-top: 5px;
    overflow: hidden;
    color: var(--color-ink-strong);
    font-size: 15px;
    font-weight: 600;
    line-height: 1.45;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
}
.chapter-meta {
    display: flex;
    align-items: center;
    gap: 4px;
    margin-top: auto;
    padding-top: 10px;
    color: var(--color-ink-muted);
    font-size: 11px;
}
.empty-panel {
    display: flex;
    min-height: 300px;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 10px;
    border: 1px dashed var(--color-line);
    border-radius: 16px;
    background: var(--color-surface);
    padding: 30px;
    text-align: center;
}
.empty-panel h2 {
    color: var(--color-ink-strong);
    font-size: 20px;
    font-weight: 650;
}
.empty-panel p {
    max-width: 460px;
    color: var(--color-ink-muted);
    font-size: 13px;
    line-height: 1.7;
}
.session-stage {
    padding-top: 0;
}
.session-head {
    display: flex;
    align-items: center;
    gap: 18px;
    padding-bottom: 14px;
}
.session-crumb {
    display: flex;
    min-width: 0;
    align-items: center;
    gap: 8px;
    overflow: hidden;
    color: var(--color-ink);
    font-size: 13px;
    white-space: nowrap;
}
.session-crumb span {
    overflow: hidden;
    text-overflow: ellipsis;
}
.session-progress-text {
    margin-left: auto;
    color: var(--color-ink-muted);
    font-size: 13px;
    white-space: nowrap;
}
.session-progress-text b {
    color: var(--color-ink-strong);
}
.session-bar {
    height: 4px;
    overflow: hidden;
    border-radius: 999px;
    background: var(--color-surface-2);
}
.session-bar span {
    display: block;
    height: 100%;
    border-radius: inherit;
    background: var(--color-brand);
    transition: width 240ms ease;
}
.session-grid {
    display: grid;
    gap: 22px;
    padding-top: 22px;
}
.question-card {
    min-height: 620px;
    border: 1px solid var(--color-line);
    border-radius: 18px;
    background: var(--color-surface);
    padding: 32px clamp(24px, 4vw, 56px) 38px;
}
.flag-button {
    margin-top: 8px;
    border: 1px solid var(--color-line);
    border-radius: 999px;
    padding: 4px 10px;
    color: var(--color-ink-muted);
    font-size: 11px;
}
.flag-button.flagged {
    border-color: #d97706;
    color: #b45309;
    background: #fffbeb;
}
.session-timer {
    color: #b45309;
    font-variant-numeric: tabular-nums;
    margin-right: 10px;
}
.session-timer.urgent {
    color: #dc2626;
    font-weight: 700;
}
.question-meta {
    display: flex;
    align-items: center;
    gap: 12px;
    color: var(--color-ink-subtle);
    font-size: 12px;
}
.type-pill {
    border-radius: 999px;
    background: var(--color-brand-soft);
    padding: 4px 10px;
    color: var(--color-ink-blue);
    font-weight: 600;
}
.question-stem {
    max-width: 1200px;
    margin-top: 22px;
    color: var(--color-ink-strong);
    font-size: clamp(22px, 1.7vw, 34px);
    font-weight: 600;
    letter-spacing: -0.02em;
    line-height: 1.55;
}
.source-block {
    max-width: 1200px;
    margin-top: 18px;
    border: 1px solid var(--color-line-soft);
    border-radius: 10px;
    background: var(--color-surface-2);
}
.source-toggle {
    display: flex;
    width: 100%;
    align-items: center;
    gap: 8px;
    padding: 11px 14px;
    color: var(--color-ink-muted);
    font-size: 13px;
    text-align: left;
}
.source-toggle:hover {
    color: var(--color-ink);
}
.source-page {
    color: var(--color-ink-subtle);
    font-size: 12px;
}
.source-chevron {
    margin-left: auto;
    transition: transform 150ms;
}
.source-chevron.open {
    transform: rotate(180deg);
}
.source-panel {
    max-height: 300px;
    overflow-y: auto;
    border-top: 1px solid var(--color-line-soft);
    padding: 14px;
}
.source-file-button {
    margin-top: 10px;
    border-radius: 6px;
    border: 1px solid var(--color-line);
    padding: 5px 10px;
    color: var(--color-brand);
    font-size: 12px;
}
.source-file-button:hover { background: var(--color-surface-2); }
.source-quote {
    color: var(--color-ink);
    font-size: 14px;
    line-height: 1.7;
}
.source-content {
    margin-top: 8px;
    color: var(--color-ink-muted);
    font-size: 14px;
    line-height: 1.8;
    white-space: pre-wrap;
}
.source-loading {
    margin-top: 6px;
    color: var(--color-ink-subtle);
    font-size: 13px;
}
.option-stack {
    display: flex;
    max-width: 1200px;
    flex-direction: column;
    gap: 12px;
    margin-top: 30px;
}
.option-button {
    display: flex;
    width: 100%;
    align-items: flex-start;
    gap: 14px;
    border: 1px solid var(--color-line);
    border-radius: 11px;
    background: var(--color-surface);
    padding: 16px 18px;
    color: var(--color-ink);
    font-size: clamp(14px, 0.95vw, 16px);
    line-height: 1.6;
    text-align: left;
    transition: border-color 140ms, background 140ms;
}
.option-button:hover:not(:disabled) {
    border-color: color-mix(in srgb, var(--color-brand) 45%, var(--color-line));
    background: var(--color-brand-soft);
}
.option-button.is-selected {
    border-color: var(--color-brand);
    background: var(--color-brand-soft);
}
.option-button.is-correct {
    border-color: #55a894;
    background: #edf8f4;
}
.option-button.is-wrong {
    border-color: #df7b61;
    background: #fdf1ed;
}
.option-button.is-muted {
    opacity: 0.55;
}
.option-badge {
    display: grid;
    width: 28px;
    height: 28px;
    flex: none;
    place-items: center;
    border: 1px solid currentColor;
    border-radius: 999px;
    font-size: 12px;
    font-weight: 600;
}
.answer-input {
    width: 100%;
    max-width: 1200px;
    margin-top: 30px;
    border: 1px solid var(--color-line);
    border-radius: 9px;
    background: var(--color-reader);
    padding: 14px 16px;
    color: var(--color-ink);
    font-size: 16px;
    outline: none;
}
.answer-input:focus {
    border-color: var(--color-brand);
}
.question-actions {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 10px;
    margin-top: 32px;
}
.primary-button,
.secondary-button {
    height: 44px;
    padding: 0 22px;
    border-radius: 9px;
    font-size: 14px;
    font-weight: 600;
}
.primary-button {
    background: var(--color-brand);
    color: #fff;
}
.primary-button:hover:not(:disabled) {
    opacity: 0.9;
}
.primary-button:disabled {
    cursor: not-allowed;
    opacity: 0.42;
}
.secondary-button {
    border: 1px solid var(--color-line);
    color: var(--color-ink);
}
.secondary-button:hover:not(:disabled) {
    background: var(--color-surface-2);
}
.skip-link {
    color: var(--color-ink-muted);
    font-size: 13px;
}
.skip-link:hover {
    color: var(--color-ink);
}
.grade-box,
.reveal-box {
    max-width: 1200px;
    margin-top: 20px;
    border: 1px solid var(--color-line);
    border-radius: 10px;
    background: var(--color-surface-2);
    padding: 16px;
    color: var(--color-ink-muted);
    font-size: 14px;
    line-height: 1.7;
}
.grade-box b {
    color: var(--color-ink-strong);
    font-size: 20px;
}
.reveal-box > div + div {
    margin-top: 8px;
}
.reveal-box span {
    margin-right: 10px;
    color: var(--color-ink-subtle);
    font-size: 12px;
}
.result-box {
    max-width: 1200px;
    margin-top: 24px;
    border: 1px solid var(--color-line);
    border-radius: 11px;
    padding: 18px;
    font-size: 15px;
    line-height: 1.7;
}
.result-box b {
    font-size: 17px;
}
.result-box p {
    margin-top: 4px;
}
.result-box.is-ok {
    border-color: #8cc9b8;
    background: #edf8f4;
}
.result-box.is-part {
    border-color: #e6c47a;
    background: #fdf8eb;
}
.result-box.is-bad {
    border-color: #e2a18e;
    background: #fdf1ed;
}
.progress-panel {
    border: 1px solid var(--color-line);
    border-radius: 14px;
    background: var(--color-surface);
    padding: 18px;
}
.progress-panel-head {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 8px;
    border-bottom: 1px solid var(--color-line-soft);
    padding-bottom: 12px;
}
.progress-panel-head > div {
    flex: 1;
}
.progress-summary {
    margin-top: 3px;
    color: var(--color-ink-muted);
    font-size: 12px;
}
.progress-legend {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    color: var(--color-ink-muted);
    font-size: 10px;
}
.legend-dot {
    width: 7px;
    height: 7px;
    border-radius: 2px;
    background: var(--color-surface-2);
}
.legend-dot.is-correct {
    background: #55a894;
}
.legend-dot.is-wrong {
    background: #df7b61;
}
.progress-group {
    margin-top: 14px;
}
.progress-group-head {
    display: flex;
    align-items: baseline;
    justify-content: space-between;
    color: var(--color-ink-muted);
    font-size: 11px;
}
.progress-group-head span:first-child {
    color: var(--color-ink);
    font-weight: 600;
}
.progress-grid {
    display: grid;
    grid-template-columns: repeat(6, minmax(0, 1fr));
    gap: 6px;
    margin-top: 7px;
}
.progress-square {
    display: grid;
    aspect-ratio: 1;
    place-items: center;
    border: 1px solid var(--color-line);
    border-radius: 6px;
    background: var(--color-surface-2);
    color: var(--color-ink-muted);
    font-size: 11px;
    font-weight: 600;
    transition: border-color 120ms, background 120ms;
}
.progress-square:hover {
    border-color: var(--color-brand);
}
.progress-square.correct {
    border-color: #8cc9b8;
    background: #edf8f4;
    color: #2e7d68;
}
.progress-square.wrong {
    border-color: #e2a18e;
    background: #fdf1ed;
    color: #b94f35;
}
.progress-square.current {
    outline: 2px solid var(--color-brand);
    outline-offset: 1px;
}
.question-loading {
    margin-top: 22px;
    border: 1px solid var(--color-line);
    border-radius: 18px;
    background: var(--color-surface);
    padding: 44px;
}
.finished-card {
    display: flex;
    min-height: 500px;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    margin-top: 22px;
    border: 1px solid var(--color-line);
    border-radius: 18px;
    background: var(--color-surface);
    padding: 40px;
    text-align: center;
}
.finished-kicker {
    color: var(--color-brand);
    font-size: 10px;
    font-weight: 700;
    letter-spacing: 0.18em;
}
.finished-card h1 {
    margin-top: 10px;
    color: var(--color-ink-strong);
    font-size: 36px;
    font-weight: 650;
    letter-spacing: -0.03em;
}
.finished-card p {
    margin-top: 10px;
    color: var(--color-ink-muted);
    font-size: 15px;
}
.finished-card b {
    color: var(--color-ink-strong);
}
.finished-actions {
    display: flex;
    gap: 10px;
    margin-top: 28px;
}
@media (min-width: 1180px) {
    .session-grid {
        grid-template-columns: minmax(0, 1fr) 340px;
        align-items: start;
    }
    .session-aside {
        position: sticky;
        top: 0;
    }
}
@media (max-width: 720px) {
    .stage {
        padding-left: 0;
        padding-right: 0;
    }
    .course-card {
        min-height: 0;
        flex-wrap: wrap;
        padding: 20px;
    }
    .course-enter {
        margin-left: 0;
    }
    .autonomous-count {
        display: none;
    }
    .session-head {
        flex-wrap: wrap;
        gap: 10px;
    }
    .session-crumb {
        order: 3;
        width: 100%;
    }
    .session-progress-text {
        margin-left: auto;
    }
    .question-card {
        min-height: 0;
        padding: 22px 18px 26px;
    }
    .question-stem {
        margin-top: 16px;
    }
    .progress-panel {
        order: -1;
        max-height: 46vh;
        overflow-y: auto;
    }
}
.question-swap-enter-active {
    transition: opacity 180ms ease-out, transform 180ms cubic-bezier(0.32, 0.72, 0, 1);
}
.question-swap-leave-active {
    transition: opacity 120ms ease-in;
}
.question-swap-enter-from {
    opacity: 0;
    transform: translateY(8px);
}
.question-swap-leave-to {
    opacity: 0;
}
@media (prefers-reduced-motion: reduce) {
    .question-swap-enter-active,
    .question-swap-leave-active {
        transition: opacity 150ms linear;
    }
    .question-swap-enter-from {
        transform: none;
    }
}
</style>


