<template>
    <div class="mx-auto max-w-6xl">
        <div class="mb-4 flex flex-wrap items-end justify-between gap-3">
            <div>
                <h1 class="text-2xl font-semibold tracking-tight text-ink-strong">统计</h1>
                <p class="mt-1 text-xs text-ink-muted">按课程查看趋势、覆盖率和不熟知识点</p>
            </div>
            <select
                v-model.number="courseId"
                aria-label="选择统计课程"
                class="h-9 min-w-48 rounded-md border border-line bg-surface px-3 text-sm text-ink outline-none focus:border-brand"
                @change="reload"
            >
                <option v-for="c in courses" :key="c.id" :value="c.id">{{ c.name }}</option>
            </select>
        </div>
        <LoadError v-if="loadError" :message="loadError" @retry="reload" />

        <div v-if="loading" class="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <div v-for="i in 4" :key="i" class="h-24 animate-pulse rounded-xl border border-line bg-surface"></div>
        </div>

        <template v-else>
            <div class="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                <div v-for="(item, index) in statCards" :key="item.label" class="rounded-xl border border-line bg-surface p-4" :style="{ viewTransitionName: ['stat-total', 'stat-due', 'stat-mastered', 'stat-streak'][index] }">
                    <div class="flex items-center gap-2 text-xs text-ink-muted">
                        <span class="size-1.5 rounded-full" :style="{ background: item.color }"></span>
                        <span>{{ item.label }}</span>
                    </div>
                    <div class="mt-3 text-2xl font-semibold text-ink-strong">
                        {{ item.value }}<span class="ml-1 text-xs font-normal text-ink-muted">{{ item.unit }}</span>
                    </div>
                </div>
            </div>

            <div class="mt-4 grid gap-4 lg:grid-cols-12">
                <section class="rounded-xl border border-line bg-surface p-4 lg:col-span-5">
                    <div class="mb-3 flex items-center justify-between gap-2">
                        <h2 class="text-sm font-medium text-ink">知识点覆盖率</h2>
                        <span class="text-xs text-ink-muted">{{ courses.find((c: any) => c.id === courseId)?.name || '课程' }}</span>
                    </div>
                    <div class="flex items-center gap-4">
                        <div class="min-w-0 flex-1">
                            <div class="coverage-ring" :style="coverageRingStyle">
                                <div class="coverage-ring-hole">
                                    <span class="coverage-ring-value">{{ coverage.totalKnowledge ? coveragePercent + '%' : '暂无数据' }}</span>
                                    <span class="coverage-ring-label">已掌握</span>
                                </div>
                            </div>
                        </div>
                        <div class="w-36 shrink-0 space-y-2 text-xs">
                            <div class="flex items-center gap-2">
                                <span class="size-2 rounded-full bg-[#4c6ef5]"></span><span class="flex-1">已掌握</span><b>{{ coverage.mastered }}</b>
                            </div>
                            <div class="flex items-center gap-2">
                                <span class="size-2 rounded-full bg-[#dbe4ff]"></span><span class="flex-1">未掌握</span>
                                <b>{{ Math.max(coverage.totalKnowledge - coverage.mastered, 0) }}</b>
                            </div>
                            <div class="flex items-center gap-2">
                                <span class="size-2 rounded-full bg-[#12b886]"></span><span class="flex-1">练过</span><b>{{ coverage.practiced }}</b>
                            </div>
                            <div class="flex items-center gap-2">
                                <span class="size-2 rounded-full bg-[#f59f00]"></span><span class="flex-1">总数</span><b>{{ coverage.totalKnowledge }}</b>
                            </div>
                        </div>
                    </div>
                    <p class="mt-3 text-xs text-ink-muted">练过至少 2 次、正确率 80% 以上才算掌握。</p>
                </section>

                <section class="rounded-xl border border-line bg-surface p-4 lg:col-span-7">
                    <div class="mb-3 flex items-center gap-3">
                        <h2 class="mr-auto text-sm font-medium text-ink">最近 30 天趋势</h2>
                        <span class="flex items-center gap-1 text-xs text-ink-muted"><span class="size-2 rounded-sm bg-[#dbe4ff]"></span>复习次数</span>
                        <span class="flex items-center gap-1 text-xs text-ink-muted"><span class="size-2 rounded-full bg-[#4c6ef5]"></span>正确率</span>
                    </div>
                    <base-chart :option="trendOption" height="240px" />
                </section>
            </div>

            <StudyCalendar :course-id="courseId" class="mt-4" />

            <section class="mt-4 rounded-xl border border-line bg-surface p-4">
                <div class="mb-3 flex items-center justify-between">
                    <h2 class="text-sm font-medium text-ink">还不熟的知识点</h2>
                    <span v-if="weakKnowledge.length" class="text-xs text-warn">{{ weakKnowledge.length }} 个</span>
                </div>
                <div v-if="weakKnowledge.length === 0" class="py-10 text-center text-sm text-ink-muted">
                    暂时没有不熟的知识点。
                </div>
                <base-chart v-else :option="weakOption" :height="weakHeight" />
                <div v-if="weakRows.length" class="mt-3 divide-y divide-line-soft border-t border-line-soft">
                    <div v-for="item in weakRows" :key="item.knowledgeId" class="flex items-center gap-3 py-2 text-sm">
                        <span class="min-w-0 flex-1 truncate text-ink">{{ item.name }}</span>
                        <span class="text-xs text-ink-muted">正确率 {{ percent(item.accuracy) }}</span>
                        <span class="text-xs text-ink-subtle">复习 {{ item.totalCount }} 次</span>
                        <button type="button" class="text-xs text-danger hover:underline" @click="resetWeak(item)">重置</button>
                    </div>
                </div>
            </section>

            <section v-if="transferList.length" class="mt-4 rounded-xl border border-line bg-surface p-4">
                <div class="mb-3 flex items-center justify-between">
                    <h2 class="text-sm font-medium text-ink">记住了，但不会用</h2>
                    <span class="text-xs text-warn">{{ transferList.length }} 个</span>
                </div>
                <div class="space-y-2">
                    <div v-for="item in transferRows" :key="item.knowledgeId" class="flex flex-wrap items-center gap-3 text-sm">
                        <b class="text-ink">{{ item.name }}</b>
                        <span class="text-xs text-ink-muted">
                            单点 {{ percent(item.surfaceAccuracy) }} · 综合 {{ percent(item.deepAccuracy) }}
                        </span>
                        <span class="rounded-full bg-warn-soft px-2 py-0.5 text-xs text-warn">换个问法就不会</span>
                    </div>
                </div>
                <p class="mt-3 text-xs text-ink-muted">这类知识点不会拉长复习间隔，下次优先给综合题。</p>
            </section>
        </template>
    </div>
</template>


<script setup lang="ts">
import LoadError from '@/components/load-error.vue';
import { computed, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { getCoverage, getCourses, getKnowledgeByCourse, getOverview, getTransfer, getTrend, getWeakKnowledge, resetMastery } from '@/api';
import { ElMessage, ElMessageBox } from 'element-plus';
import BaseChart from '@/components/base-chart.vue';
import StudyCalendar from '@/components/study-calendar.vue';

const route = useRoute();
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
const courseInitialized = ref(false);
const weakKnowledge = ref<any[]>([]);
const knowledgeNames = ref<Record<number, string>>({});
const transferList = ref<any[]>([]);
const trend = ref<any[]>([]);

const percent = (value: number | null | undefined) =>
    value === null || value === undefined ? '—' : `${Math.round(value * 100)}%`;

const weakRows = computed(() =>
    weakKnowledge.value.map((item: any) => ({
        ...item,
        name: knowledgeNames.value[item.knowledgeId] || `知识点 #${item.knowledgeId}`
    }))
);

const transferRows = computed(() =>
    transferList.value.map((item: any) => ({
        ...item,
        name: knowledgeNames.value[item.knowledgeId] || `知识点 #${item.knowledgeId}`
    }))
);

const loadWeak = async () => {
    weakKnowledge.value = await getWeakKnowledge(courseId.value);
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
    overview.value = await getOverview();
    if (courseId.value) {
        coverage.value = await getCoverage(courseId.value);
    }
    ElMessage.success('已重置');
};

const statCards = computed(() => [
    {
        label: '已通过题目',
        value: overview.value.totalQuestions,
        unit: ' 道',
        color: '#4c6ef5',
        icon: 'Document'
    },
    {
        label: '今天该复习',
        value: overview.value.dueToday,
        unit: ' 个知识点',
        color: '#f59f00',
        icon: 'AlarmClock'
    },
    {
        label: '已经掌握',
        value: overview.value.masteredQuestions,
        unit: ' 个知识点',
        color: '#12b886',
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

const coverageRingStyle = computed(() => ({
    background: `conic-gradient(#4c6ef5 0 ${coveragePercent.value}%, #dbe4ff ${coveragePercent.value}% 100%)`
}));

const trendOption = computed(() => ({
    tooltip: { trigger: 'axis' },
    grid: { left: 8, right: 16, top: 40, bottom: 8, containLabel: true },
    xAxis: {
        type: 'category',
        data: trend.value.map((t) => t.statDate?.slice(5) ?? ''),
        axisLine: { lineStyle: { color: '#dbe4ff' } },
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
            itemStyle: { color: '#dbe4ff', borderRadius: [4, 4, 0, 0] },
            data: trend.value.map((t) => t.reviewCount)
        },
        {
            name: '正确率',
            type: 'line',
            yAxisIndex: 1,
            smooth: true,
            symbol: 'circle',
            symbolSize: 6,
            lineStyle: { width: 2, color: '#4c6ef5' },
            itemStyle: { color: '#4c6ef5' },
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

const weakHeight = computed(() => `${Math.max(weakKnowledge.value.length, 3) * 36 + 40}px`);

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
                : (courses.value[0]?.id ?? null);
            courseInitialized.value = true;
        }
        if (!courseId.value) {
            return;
        }
        const [o, t, w, tr, cov] = await Promise.all([
            getOverview(courseId.value),
            getTrend(30, courseId.value),
            getWeakKnowledge(courseId.value),
            getTransfer(courseId.value),
            getCoverage(courseId.value)
        ]);
        overview.value = o;
        trend.value = t;
        weakKnowledge.value = w;
        transferList.value = tr;
        coverage.value = cov || coverage.value;

        const lists = await Promise.all(
            courses.value.map((c: any) => getKnowledgeByCourse(c.id).catch(() => []))
        );
        const names: Record<number, string> = {};
        lists.flat().forEach((k: any) => { names[k.id] = k.name; });
        knowledgeNames.value = names;
    } catch (error: any) {
        loadError.value = error?.message || '统计数据加载失败';
    } finally {
        loading.value = false;
    }
};

onMounted(reload);
</script>

<style scoped>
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
