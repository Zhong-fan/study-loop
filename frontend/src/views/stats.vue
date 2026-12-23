<template>
    <div class="w-full">
        <div class="mb-3 flex flex-wrap items-end justify-between gap-3">
            <div>
                <h1 class="text-2xl font-semibold tracking-tight text-ink-strong">统计</h1>
                <p class="mt-1 text-sm text-ink-muted">按课程查看趋势、覆盖率和不熟知识点</p>
            </div>
            <select
                v-model.number="courseId"
                aria-label="选择统计课程"
                class="h-9 min-w-48 rounded-md border border-line bg-surface px-3 text-sm text-ink outline-none focus:border-brand"
                @change="onCourseChange"
            >
                <option :value="null">全部课程</option>
                <option v-for="c in courses" :key="c.id" :value="c.id">{{ c.name }}</option>
            </select>
        </div>
        <div v-if="!loading && overview.dueToday" class="mb-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-brand/20 bg-brand-soft px-3 py-2 text-sm">
            <span>今日待复习 <b>{{ overview.dueToday }}</b> 个知识点</span>
            <RouterLink :to="duePracticePath" class="font-medium text-brand no-underline hover:underline">开始复习 →</RouterLink>
        </div>
        <LoadError v-if="loadError" :message="loadError" @retry="reload" />

        <div v-if="loading" class="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <div v-for="i in 4" :key="i" class="h-20 animate-pulse rounded-xl border border-line bg-surface"></div>
        </div>

        <template v-else-if="!loadError">
            <div class="grid grid-cols-2 gap-3 lg:grid-cols-4">
                <div v-for="(item, index) in statCards" :key="item.label" class="metric-tile rounded-xl border border-line bg-surface p-4" :style="{ viewTransitionName: ['stat-total', 'stat-due', 'stat-mastered', 'stat-streak'][index] }">
                    <div class="flex items-center gap-2 text-xs text-ink-muted">
                        <span class="size-1.5 rounded-full" :style="{ background: item.color }"></span>
                        <span>{{ item.label }}</span>
                    </div>
                    <div class="mt-2 text-2xl font-semibold text-ink-strong">
                        {{ item.value }}<span class="ml-1 text-xs font-normal text-ink-muted">{{ item.unit }}</span>
                    </div>
                </div>
            </div>

            <div class="mt-3 grid grid-cols-1 gap-3 lg:grid-cols-12">
                <section class="min-w-0 rounded-xl border border-line bg-surface p-3 sm:p-5 lg:col-span-5">
                    <div class="mb-3 flex items-center justify-between gap-2">
                        <h2 class="text-base font-medium text-ink">知识点覆盖率</h2>
                        <span class="text-sm text-ink-muted">{{ courses.find((c: any) => c.id === courseId)?.name || (courseId ? '课程' : '全部课程') }}</span>
                    </div>
                    <div v-if="coverage.totalKnowledge" class="flex flex-wrap items-center gap-5">
                        <div class="min-w-[200px] flex-1">
                            <base-chart :option="coverageOption" height="190px" />
                        </div>
                        <div class="w-40 shrink-0 space-y-2 text-xs">
                            <div class="flex items-center gap-2">
                                <span class="size-2 rounded-full bg-[#15614f]"></span><span class="flex-1">已掌握</span><b>{{ coverage.mastered }}</b>
                            </div>
                            <div class="flex items-center gap-2">
                                <span class="size-2 rounded-full bg-[#cfe5da]"></span><span class="flex-1">未掌握</span>
                                <b>{{ Math.max(coverage.totalKnowledge - coverage.mastered, 0) }}</b>
                            </div>
                            <div class="flex items-center gap-2">
                                <span class="size-2 rounded-full bg-[#52a18b]"></span><span class="flex-1">练过</span><b>{{ coverage.practiced }}</b>
                            </div>
                            <div class="flex items-center gap-2">
                                <span class="size-2 rounded-full bg-[#cf8c24]"></span><span class="flex-1">总数</span><b>{{ coverage.totalKnowledge }}</b>
                            </div>
                        </div>
                    </div>
                    <div v-else class="chart-empty">还没有知识点<RouterLink to="/courses">查看课程资料</RouterLink></div>
                    <p v-if="coverage.totalKnowledge" class="mt-3 text-sm text-ink-muted">练过至少 2 次、正确率 80% 以上才算掌握。</p>
                </section>

                <section class="min-w-0 rounded-xl border border-line bg-surface p-3 sm:p-5 lg:col-span-7">
                    <div class="mb-3 flex flex-wrap items-center gap-3">
                        <h2 class="mr-auto text-sm font-medium text-ink">最近 14 天趋势</h2>
                        <span class="flex items-center gap-1 text-sm text-ink-muted"><span class="size-2 rounded-sm bg-[#cfe5da]"></span>复习次数</span>
                        <span class="flex items-center gap-1 text-sm text-ink-muted"><span class="size-2 rounded-full bg-[#15614f]"></span>正确率</span>
                    </div>
                    <base-chart v-if="trend.some(day => day.reviewCount > 0)" :option="trendOption" height="240px" />
                    <div v-else class="chart-empty">近 14 天还没有练习记录<RouterLink to="/practice">去做题</RouterLink></div>
                </section>
            </div>

            <section class="mt-3 rounded-xl border border-line bg-surface p-5">
                <div class="mb-3 flex items-center justify-between">
                    <h2 class="text-base font-medium text-ink">还不熟的知识点</h2>
                    <span v-if="weakKnowledge.length" class="text-sm text-warn">{{ weakKnowledge.length }} 个 · 点击知识点查看错题</span>
                </div>
                <div v-if="weakKnowledge.length === 0" class="py-10 text-center text-sm text-ink-muted">
                    暂时没有不熟的知识点。
                </div>
                <base-chart v-else :option="weakOption" :height="weakHeight" @chart-click="onWeakChartClick" />
                <div v-if="weakRows.length" class="mt-3 max-h-56 divide-y divide-line-soft overflow-y-auto border-t border-line-soft pr-1">
                    <div
                        v-for="item in weakRows"
                        :key="item.knowledgeId"
                        class="flex cursor-pointer flex-wrap items-center gap-3 rounded-md py-2.5 text-sm transition-colors hover:bg-surface-2"
                        role="button"
                        tabindex="0"
                        :title="`查看「${item.name}」的错题`"
                        @click="goToWrong(item)"
                        @keydown.enter="goToWrong(item)"
                        @keydown.space.prevent="goToWrong(item)"
                    >
                        <span class="min-w-0 flex-1 truncate text-ink">{{ item.name }}</span>
                        <span class="text-sm text-ink-muted">正确率 {{ percent(item.accuracy) }}</span>
                        <span class="text-sm text-ink-subtle">复习 {{ item.totalCount }} 次</span>
                        <button type="button" class="text-sm text-brand hover:underline" @click.stop="goToWrong(item)">查看错题</button>
                        <button type="button" class="text-sm text-danger hover:underline" @click.stop="resetWeak(item)">重置</button>
                    </div>
                </div>
            </section>

            <section v-if="weakChapters.length" class="mt-3 rounded-xl border border-line bg-surface p-5">
                <div class="mb-3 flex items-center justify-between">
                    <h2 class="text-base font-medium text-ink">薄弱章节</h2>
                    <span class="text-sm text-warn">错误率最高的章节</span>
                </div>
                <div class="divide-y divide-line-soft">
                    <div
                        v-for="item in weakChapters"
                        :key="item.chapterId"
                        class="flex cursor-pointer flex-wrap items-center gap-3 rounded-md py-2.5 text-sm transition-colors hover:bg-surface-2"
                        role="button"
                        tabindex="0"
                        :title="`查看「${chapterNames[item.chapterId] || '章节 #' + item.chapterId}」的错题`"
                        @click="goToChapterWrong(item)"
                        @keydown.enter="goToChapterWrong(item)"
                        @keydown.space.prevent="goToChapterWrong(item)"
                    >
                        <span class="min-w-0 flex-1 truncate text-ink">{{ chapterNames[item.chapterId] || `章节 #${item.chapterId}` }}</span>
                        <span class="text-sm text-ink-muted">错误率 {{ percent(item.wrongRate) }}</span>
                        <span class="text-sm text-ink-subtle">错 {{ item.wrongCount }} / 共 {{ item.totalCount }}</span>
                        <button type="button" class="text-sm text-brand hover:underline" @click.stop="goToChapterWrong(item)">查看错题</button>
                    </div>
                </div>
            </section>

            <section v-if="transferList.length" class="mt-3 rounded-xl border border-line bg-surface p-4">
                <div class="mb-3 flex items-center justify-between">
                    <h2 class="text-base font-medium text-ink">记住了，但不会用</h2>
                    <span class="text-sm text-warn">{{ transferList.length }} 个</span>
                </div>
                <div class="space-y-2">
                    <div
                        v-for="item in transferRows"
                        :key="item.knowledgeId"
                        class="flex flex-wrap items-center gap-3 rounded-md px-1 py-1 text-sm transition-colors hover:bg-surface-2"
                        role="button"
                        tabindex="0"
                        :title="`查看「${item.name}」的错题`"
                        @click="goToWrong(item)"
                        @keydown.enter="goToWrong(item)"
                        @keydown.space.prevent="goToWrong(item)"
                    >
                        <b class="text-ink">{{ item.name }}</b>
                        <span class="text-sm text-ink-muted">
                            单点 {{ percent(item.surfaceAccuracy) }} · 综合 {{ percent(item.deepAccuracy) }}
                        </span>
                        <span class="rounded-full bg-warn-soft px-2 py-0.5 text-sm text-warn">换个问法就不会</span>
                        <button type="button" class="text-sm text-brand hover:underline" @click.stop="goToWrong(item)">查看错题</button>
                    </div>
                </div>
                <p class="mt-3 text-sm text-ink-muted">这类知识点说明单一知识点会背，但综合运用还不稳，建议重点练综合题。</p>
            </section>
        </template>
    </div>
</template>


<script setup lang="ts">
import LoadError from '@/components/load-error.vue';
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { getCoverage, getCourses, getKnowledgeByCourse, getOverview, getChapters, getTransfer, getTrend, getWeakChapters, getWeakKnowledge, resetMastery } from '@/api';
import { ElMessage, ElMessageBox } from 'element-plus';
import BaseChart from '@/components/base-chart.vue';

const route = useRoute();
const router = useRouter();
const loading = ref(true);
const loadError = ref('');

const overview = ref<any>({
    totalQuestions: 0,
    dueToday: 0,
    masteredQuestions: 0,
    streakDays: 0,
    reviewedToday: 0,
    totalReviews: 0
});
const coverage = ref<any>({ totalKnowledge: 0, practiced: 0, mastered: 0, coverage: 0 });
const courses = ref<any[]>([]);
const courseId = ref<number | null>(null);
const duePracticePath = computed(() => ({
    path: '/practice',
    query: courseId.value ? { mode: 'due', courseId: String(courseId.value) } : { mode: 'due' }
}));
const courseInitialized = ref(false);
const weakKnowledge = ref<any[]>([]);
const weakChapters = ref<any[]>([]);
const chapterNames = ref<Record<number, string>>({});
const knowledgeNames = ref<Record<number, string>>({});
const knowledgeCourseIds = ref<Record<number, number>>({});
const chapterCourseIds = ref<Record<number, number>>({});
const transferList = ref<any[]>([]);
const trend = ref<any[]>([]);

const percent = (value: number | null | undefined) =>
    value === null || value === undefined ? '—' : `${Math.round(value * 100)}%`;

const weakRows = computed(() =>
    weakKnowledge.value.map((item: any) => ({
        ...item,
        courseId: knowledgeCourseIds.value[item.knowledgeId] || null,
        name: knowledgeNames.value[item.knowledgeId] || `知识点 #${item.knowledgeId}`
    }))
);

const transferRows = computed(() =>
    transferList.value.map((item: any) => ({
        ...item,
        courseId: knowledgeCourseIds.value[item.knowledgeId] || null,
        name: knowledgeNames.value[item.knowledgeId] || `知识点 #${item.knowledgeId}`
    }))
);

const loadWeak = async () => {
    weakKnowledge.value = await getWeakKnowledge(courseId.value);
};

const goToWrong = (item: any) => {
    if (!item?.knowledgeId) return;
    const query: Record<string, string> = {
        scope: 'wrong',
        knowledgeId: String(item.knowledgeId)
    };
    const targetCourseId = item.courseId || courseId.value;
    if (targetCourseId) query.courseId = String(targetCourseId);
    router.push({ path: '/wrong-book', query });
};

const goToChapterWrong = (item: any) => {
    if (!item?.chapterId) return;
    const query: Record<string, string> = {
        scope: 'wrong',
        chapterId: String(item.chapterId)
    };
    const targetCourseId = item.courseId || chapterCourseIds.value[item.chapterId] || courseId.value;
    if (targetCourseId) query.courseId = String(targetCourseId);
    router.push({ path: '/wrong-book', query });
};

const onWeakChartClick = (params: any) => {
    const chartRows = [...weakRows.value].slice(0, 8).reverse();
    const item = chartRows[Number(params?.dataIndex)];
    if (item) goToWrong(item);
};

const resetWeak = async (item: any) => {
    try {
        await ElMessageBox.confirm(
            `重置《${item.name}》的掌握度？只清掌握度，不删除题目和历史作答。`,
            '重置掌握度',
            { type: 'warning', confirmButtonText: '重置', cancelButtonText: '取消' }
        );
    } catch {
        return;
    }
    await resetMastery(item.knowledgeId);
    await loadWeak();
    const [overviewData, transferData] = await Promise.all([
        getOverview(courseId.value),
        getTransfer(courseId.value)
    ]);
    overview.value = overviewData;
    transferList.value = transferData;
    coverage.value = await getCoverage(courseId.value);
    ElMessage.success('已重置');
};

const statCards = computed(() => [
    {
        label: '可用题目',
        value: overview.value.totalQuestions,
        unit: ' 道',
        color: '#15614f',
        icon: 'Document'
    },
    {
        label: '今天已复习',
        value: overview.value.reviewedToday,
        unit: ' 道题',
        color: '#cf8c24',
        icon: 'AlarmClock'
    },
    {
        label: '已掌握',
        value: overview.value.masteredQuestions,
        unit: ' 个知识点',
        color: '#52a18b',
        icon: 'CircleCheck'
    },
    {
        label: '连续复习',
        value: overview.value.streakDays,
        unit: ' 天',
        color: '#6b7280',
        icon: 'Calendar'
    }
]);

const coveragePercent = computed(() => {
    const total = coverage.value.totalKnowledge;
    if (!total) {
        return 0;
    }
    return Math.round((coverage.value.mastered / total) * 100);
});

const coverageOption = computed(() => {
    const total = Number(coverage.value.totalKnowledge || 0);
    const mastered = Number(coverage.value.mastered || 0);
    const practiced = Number(coverage.value.practiced || 0);
    const practicedNotMastered = Math.max(practiced - mastered, 0);
    const untouched = Math.max(total - practiced, 0);
    const hasData = total > 0;
    return {
        color: ['#15614f', '#52a18b', '#cfe5da'],
        tooltip: {
            trigger: 'item',
            formatter: hasData ? '{b}<br/>{c} 个知识点（{d}%）' : '暂无数据'
        },
        title: hasData ? {
            text: `${coveragePercent.value}%`,
            subtext: '已掌握',
            left: 'center',
            top: '36%',
            textAlign: 'center',
            textStyle: { color: '#222222', fontSize: 24, fontWeight: 700 },
            subtextStyle: { color: '#7a7a7a', fontSize: 11 }
        } : {
            text: '暂无数据',
            left: 'center',
            top: '40%',
            textStyle: { color: '#9a9a9a', fontSize: 13, fontWeight: 400 }
        },
        legend: {
            bottom: 0,
            left: 'center',
            icon: 'circle',
            itemWidth: 8,
            itemHeight: 8,
            textStyle: { color: '#666666', fontSize: 11 },
            data: ['已掌握', '练过未掌握', '未练']
        },
        series: [{
            name: '知识点覆盖',
            type: 'pie',
            radius: ['48%', '68%'],
            center: ['50%', '47%'],
            avoidLabelOverlap: true,
            itemStyle: { borderColor: '#ffffff', borderWidth: 3 },
            label: { show: false },
            labelLine: { show: false },
            data: [
                { name: '已掌握', value: mastered },
                { name: '练过未掌握', value: practicedNotMastered },
                { name: '未练', value: untouched }
            ]
        }]
    };
});

const trendOption = computed(() => ({
    tooltip: { trigger: 'axis' },
    grid: { left: 8, right: 16, top: 40, bottom: 8, containLabel: true },
    xAxis: {
        type: 'category',
        data: trend.value.map((t) => t.statDate?.slice(5) ?? ''),
        axisLine: { lineStyle: { color: '#cfe5da' } },
        axisLabel: { color: '#6b7280', fontSize: 11 }
    },
    yAxis: [
        {
            type: 'value',
            splitLine: { lineStyle: { color: '#eef0f4' } },
            axisLabel: { color: '#6b7280', fontSize: 11 }
        },
        {
            type: 'value',
            min: 0,
            max: 1,
            axisLabel: {
                formatter: (v: number) => `${Math.round(v * 100)}%`,
                color: '#6b7280',
                fontSize: 11
            },
            splitLine: { show: false }
        }
    ],
    series: [
        {
            name: '复习次数',
            type: 'bar',
            barMaxWidth: 18,
            itemStyle: { color: '#cfe5da', borderRadius: [4, 4, 0, 0] },
            data: trend.value.map((t) => t.reviewCount)
        },
        {
            name: '正确率',
            type: 'line',
            yAxisIndex: 1,
            smooth: true,
            symbol: 'circle',
            symbolSize: 6,
            lineStyle: { width: 2, color: '#15614f' },
            itemStyle: { color: '#15614f' },
            data: trend.value.map((t) => t.accuracy ?? 0)
        }
    ]
}));

const weakOption = computed(() => {
    const rows = [...weakRows.value].slice(0, 8).reverse();
    return {
        tooltip: {
            trigger: 'axis',
            axisPointer: { type: 'shadow' },
            formatter: (params: any[]) => {
                const p = params[0];
                return `${p.name}<br/>正确率 ${Math.round(p.value * 100)}%`;
            }
        },
        grid: { left: 8, right: 40, top: 8, bottom: 8, containLabel: true },
        xAxis: {
            type: 'value',
            min: 0,
            max: 1,
            axisLabel: {
                formatter: (v: number) => `${Math.round(v * 100)}%`,
                color: '#6b7280',
                fontSize: 11
            },
            splitLine: { lineStyle: { color: '#eef0f4' } }
        },
        yAxis: {
            type: 'category',
            data: rows.map((r) => r.name),
            axisLine: { show: false },
            axisTick: { show: false },
            axisLabel: { color: '#374151', fontSize: 12 }
        },
        series: [
            {
                type: 'bar',
                barMaxWidth: 16,
                showBackground: true,
                backgroundStyle: { color: '#eef0f4', borderRadius: [0, 4, 4, 0] },
                itemStyle: { color: '#ffa8a8', borderRadius: [0, 4, 4, 0] },
                label: {
                    show: true,
                    position: 'right',
                    formatter: (p: any) => `${Math.round(p.value * 100)}%`,
                    color: '#6b7280',
                    fontSize: 11
                },
                data: rows.map((r) => r.accuracy)
            }
        ]
    };
});

// 图表固定只画前 8 条；高度也必须按实际展示条数计算，否则 180 条知识点会撑出 6k+ 空白
const weakHeight = computed(() => `${Math.max(Math.min(weakKnowledge.value.length, 8), 3) * 30 + 40}px`);

const onCourseChange = async () => {
    const query = { ...route.query };
    if (courseId.value) {
        query.courseId = String(courseId.value);
    } else {
        delete query.courseId;
    }
    await router.replace({ query });
    await reload();
};

const reload = async () => {
    loading.value = true;
    loadError.value = '';
    try {
        if (!courses.value.length) {
            const data = await getCourses({ page: 1, size: 100 });
            courses.value = data.records || [];
            const queryCourse = Number(route.query.courseId || 0);
            courseId.value = courses.value.some((c: any) => c.id === queryCourse)
                ? queryCourse
                : null;
            courseInitialized.value = true;
        }
        const [o, t, w, tr] = await Promise.all([
            getOverview(courseId.value),
            getTrend(14, courseId.value),
            getWeakKnowledge(courseId.value),
            getTransfer(courseId.value)
        ]);
        overview.value = o;
        trend.value = t;
        weakKnowledge.value = w;
        transferList.value = tr;
        weakChapters.value = await getWeakChapters(courseId.value);
        coverage.value = await getCoverage(courseId.value);

        const lists = await Promise.all(
            courses.value.map((c: any) => getKnowledgeByCourse(c.id).catch(() => []))
        );
        const names: Record<number, string> = {};
        const courseByKnowledge: Record<number, number> = {};
        lists.forEach((list, index) => {
            const knowledgeCourseId = courses.value[index]?.id;
            (list || []).forEach((k: any) => {
                names[k.id] = k.name;
                if (knowledgeCourseId) courseByKnowledge[k.id] = knowledgeCourseId;
            });
        });
        knowledgeCourseIds.value = courseByKnowledge;
        const chapterLists = await Promise.all(
            courses.value.map((c: any) => getChapters(c.id).catch(() => []))
        );
        const chapters: Record<number, string> = {};
        const chapterCourses: Record<number, number> = {};
        chapterLists.forEach((list, index) => {
            const chapterCourseId = courses.value[index]?.id;
            (list || []).forEach((ch: any) => {
                chapters[ch.id] = ch.title;
                if (chapterCourseId) chapterCourses[ch.id] = chapterCourseId;
            });
        });
        chapterNames.value = chapters;
        chapterCourseIds.value = chapterCourses;
        knowledgeNames.value = names;
    } catch (error: any) {
        loadError.value = error?.message || '统计数据加载失败';
    } finally {
        loading.value = false;
    }
};

watch(
    () => route.query.courseId,
    async (value) => {
        const next = Number(value || 0) || null;
        if (next === courseId.value) return;
        courseId.value = next && courses.value.some((c: any) => c.id === next) ? next : null;
        await reload();
    }
);

onMounted(reload);
</script>

<style scoped>
.chart-empty {
    display: grid;
    justify-items: center;
    align-content: center;
    gap: 12px;
    min-height: 185px;
    background: var(--color-canvas);
    border-radius: 14px;
    color: var(--color-ink-muted);
    font-size: 14px;
}
.chart-empty a { color: var(--color-brand); font-weight: 600; }

.coverage-ring {
    width: 160px;
    height: 160px;
    border-radius: 50%;
    display: grid;
    place-items: center;
    flex: none;
}
.coverage-ring-hole {
    width: 108px;
    height: 108px;
    border-radius: 50%;
    background: var(--color-surface);
    display: grid;
    place-items: center;
    align-content: center;
    border: 1px solid var(--color-line-soft);
}
.coverage-ring-value {
    font-size: 22px;
    font-weight: 700;
    color: var(--color-ink-strong);
    line-height: 1.1;
}
.coverage-ring-label {
    margin-top: 2px;
    font-size: 11px;
    color: var(--color-ink-muted);
}
</style>


