<template>
    <div class="mx-auto max-w-5xl">
        <LoadError v-if="loadError" :message="loadError" @retry="loadMonth" />

        <header class="mb-4 flex flex-wrap items-end justify-between gap-3">
            <div>
                <p class="text-xs text-ink-muted">学习记录</p>
                <h1 class="mt-1 text-2xl font-semibold tracking-tight text-ink-strong">复习日历</h1>
            </div>
            <div class="flex items-center gap-2">
                <span v-if="loading" class="text-[11px] text-ink-muted">加载中…</span>
                <button
                    type="button"
                    class="grid size-8 place-items-center rounded-lg border border-line bg-surface text-ink hover:bg-surface-2"
                    aria-label="上个月"
                    @click="shiftMonth(-1)"
                >
                    ‹
                </button>
                <span class="min-w-[7rem] text-center text-sm font-medium text-ink">{{ monthLabel }}</span>
                <button
                    type="button"
                    class="grid size-8 place-items-center rounded-lg border border-line bg-surface text-ink hover:bg-surface-2"
                    aria-label="下个月"
                    @click="shiftMonth(1)"
                >
                    ›
                </button>
                <button
                    type="button"
                    class="h-8 rounded-lg border border-line bg-surface px-3 text-xs text-ink hover:bg-surface-2"
                    @click="goToday"
                >
                    今天
                </button>
            </div>
        </header>

        <div class="grid grid-cols-7 gap-1.5 text-center text-[11px] text-ink-muted">
            <span v-for="w in weekdays" :key="w">{{ w }}</span>
        </div>

        <div class="mt-1.5 grid grid-cols-7 gap-1.5">
            <button
                v-for="cell in cells"
                :key="cell.key"
                type="button"
                :disabled="!cell.inMonth"
                class="flex min-h-[5.5rem] flex-col rounded-xl border p-2 text-left transition-colors"
                :class="cellClasses(cell)"
                @click="cell.inMonth && selectDay(cell.date)"
            >
                <template v-if="cell.inMonth">
                    <span
                        class="text-[11px]"
                        :class="cell.strong ? 'text-brand-ink opacity-80' : 'text-ink-subtle'"
                    >
                        {{ cell.day }}
                    </span>
                    <template v-if="cell.stat && cell.stat.reviewCount > 0">
                        <span
                            class="mt-auto text-sm font-semibold"
                            :class="cell.strong ? 'text-brand-ink' : 'text-ink'"
                        >
                            {{ cell.stat.reviewCount }} 题
                        </span>
                        <span
                            class="text-[11px]"
                            :class="
                                cell.strong
                                    ? 'text-brand-ink opacity-80'
                                    : cell.wrong > 0
                                      ? 'text-danger'
                                      : 'text-ok'
                            "
                        >
                            {{ cell.wrong > 0 ? `错 ${cell.wrong}` : '全对' }}
                        </span>
                    </template>
                    <span v-else class="mt-auto text-[11px] text-ink-subtle">—</span>
                </template>
            </button>
        </div>

        <p class="mt-3 flex flex-wrap items-center justify-end gap-3 text-[11px] text-ink-muted">
            <span>颜色越深，当天复习得越多</span>
            <span class="inline-flex items-center gap-1">
                <i class="inline-block size-2 rounded-full bg-tint-blue"></i>1–4 题
            </span>
            <span class="inline-flex items-center gap-1">
                <i class="inline-block size-2 rounded-full bg-brand-soft"></i>5–14 题
            </span>
            <span class="inline-flex items-center gap-1">
                <i class="inline-block size-2 rounded-full bg-brand"></i>15 题以上
            </span>
        </p>

        <section v-if="selectedDate" class="mt-5 rounded-xl border border-line bg-surface p-5">
            <header class="flex flex-wrap items-baseline justify-between gap-2">
                <h2 class="text-base font-medium text-ink-strong">{{ selectedLabel }}</h2>
                <span v-if="detail" class="text-xs text-ink-muted">
                    共 {{ detail.reviewCount }} 题 · 正确 {{ detail.correctCount }} · 错误
                    {{ detail.wrongCount }}
                </span>
            </header>

            <p v-if="detailLoading" class="mt-4 text-sm text-ink-muted">加载中…</p>
            <p v-else-if="detailError" class="mt-4 text-sm text-danger">{{ detailError }}</p>
            <template v-else-if="detail">
                <div class="mt-4 grid grid-cols-3 gap-3">
                    <div class="rounded-lg bg-surface-2 p-3">
                        <p class="text-[11px] text-ink-muted">作答</p>
                        <p class="mt-1 text-xl font-semibold text-ink-strong">{{ detail.reviewCount }}</p>
                    </div>
                    <div class="rounded-lg bg-ok-soft p-3">
                        <p class="text-[11px] text-ink-muted">正确</p>
                        <p class="mt-1 text-xl font-semibold text-ink-strong">{{ detail.correctCount }}</p>
                    </div>
                    <div class="rounded-lg bg-danger-soft p-3">
                        <p class="text-[11px] text-ink-muted">错误</p>
                        <p class="mt-1 text-xl font-semibold text-ink-strong">{{ detail.wrongCount }}</p>
                    </div>
                </div>

                <h3 class="mt-5 text-sm font-medium text-ink">当天错题</h3>
                <p v-if="detail.wrongQuestions.length === 0" class="mt-2 text-sm text-ink-muted">
                    {{ detail.reviewCount > 0 ? '这天没有做错的题。' : '这天没有复习记录。' }}
                </p>
                <ul v-else class="mt-2 space-y-2">
                    <li
                        v-for="q in detail.wrongQuestions"
                        :key="q.questionId"
                        class="rounded-lg border border-line bg-reader p-3"
                    >
                        <div class="flex flex-wrap items-center gap-2 text-[11px] text-ink-muted">
                            <span class="rounded-full bg-brand-soft px-2 py-0.5 text-ink">
                                {{ typeText(q.type) }}
                            </span>
                            <span>{{ courseName(q.courseId) }}</span>
                            <span class="ml-auto">得分 {{ scoreText(q.score) }}</span>
                        </div>
                        <p class="mt-2 text-sm leading-relaxed text-ink">{{ q.stem }}</p>
                    </li>
                </ul>
            </template>
        </section>

        <section
            v-else
            class="mt-5 rounded-xl border border-line bg-surface p-8 text-center text-sm text-ink-muted"
        >
            点日历上的某一天，查看当天做了多少题、错了哪些题。
        </section>
    </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import LoadError from '@/components/load-error.vue';
import { getCalendar, getCourses, getDayDetail } from '@/api';
import type { Course, DayDetail, TrendPoint } from '@/api/types';

interface Cell {
    key: string;
    date: string;
    day: number;
    inMonth: boolean;
    stat: TrendPoint | null;
    wrong: number;
    strong: boolean;
}

const weekdays = ['一', '二', '三', '四', '五', '六', '日'];
const typeLabels: Record<string, string> = {
    SINGLE: '单选',
    MULTIPLE: '多选',
    JUDGE: '判断',
    BLANK: '填空',
    SUBJECTIVE: '主观',
    IMAGE: '图片'
};

const today = new Date();
const pad = (n: number) => String(n).padStart(2, '0');
const fmt = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const todayKey = fmt(today);

const cursor = ref(new Date(today.getFullYear(), today.getMonth(), 1));
const stats = ref<Map<string, TrendPoint>>(new Map());
const selectedDate = ref('');
const detail = ref<DayDetail | null>(null);
const courseNames = ref<Map<number, string>>(new Map());
const loading = ref(false);
const loadError = ref('');
const detailLoading = ref(false);
const detailError = ref('');

const monthLabel = computed(() => `${cursor.value.getFullYear()} 年 ${cursor.value.getMonth() + 1} 月`);
const monthStart = computed(() => new Date(cursor.value.getFullYear(), cursor.value.getMonth(), 1));
const monthEnd = computed(() => new Date(cursor.value.getFullYear(), cursor.value.getMonth() + 1, 0));
const monthKey = computed(() => `${cursor.value.getFullYear()}-${pad(cursor.value.getMonth() + 1)}`);

const selectedLabel = computed(() => {
    if (!selectedDate.value) {
        return '';
    }
    const d = new Date(`${selectedDate.value}T00:00:00`);
    const w = ['日', '一', '二', '三', '四', '五', '六'][d.getDay()];
    return `${d.getFullYear()} 年 ${d.getMonth() + 1} 月 ${d.getDate()} 日 · 周${w}`;
});

const cells = computed<Cell[]>(() => {
    const first = new Date(monthStart.value);
    // 周一作为一周的第一天：JS 的 getDay() 周日是 0，这里换成 0=周一
    const offset = (first.getDay() + 6) % 7;
    const start = new Date(first);
    start.setDate(first.getDate() - offset);

    const out: Cell[] = [];
    for (let i = 0; i < 42; i++) {
        const d = new Date(start);
        d.setDate(start.getDate() + i);
        const date = fmt(d);
        const stat = stats.value.get(date) ?? null;
        const inMonth =
            d.getFullYear() === cursor.value.getFullYear() && d.getMonth() === cursor.value.getMonth();
        out.push({
            key: `${date}-${i}`,
            date,
            day: inMonth ? d.getDate() : 0,
            inMonth,
            stat,
            wrong: stat ? stat.reviewCount - (stat.correctCount ?? 0) : 0,
            strong: !!stat && stat.reviewCount >= 15
        });
    }
    return out;
});

const cellClasses = (cell: Cell) => {
    if (!cell.inMonth) {
        return 'border-transparent bg-transparent';
    }
    const parts = ['border-line'];
    if (cell.stat && cell.stat.reviewCount > 0) {
        if (cell.stat.reviewCount >= 15) {
            parts.push('bg-brand');
        } else if (cell.stat.reviewCount >= 5) {
            parts.push('bg-brand-soft');
        } else {
            parts.push('bg-tint-blue');
        }
    } else {
        parts.push('bg-surface hover:bg-surface-2');
    }
    if (cell.date === selectedDate.value) {
        parts.push('ring-2 ring-brand');
    }
    if (cell.date === todayKey) {
        parts.push('border-brand');
    }
    return parts.join(' ');
};

const typeText = (type: string) => typeLabels[type] ?? type;
const scoreText = (score: number) => `${Math.round(score * 100)}%`;
const courseName = (id?: number | null) =>
    id ? (courseNames.value.get(id) ?? `课程 #${id}`) : '未归属课程';

const selectDay = async (date: string) => {
    selectedDate.value = date;
    detail.value = null;
    detailError.value = '';
    detailLoading.value = true;
    try {
        detail.value = await getDayDetail(date);
    } catch (e) {
        detailError.value = e instanceof Error ? e.message : '当天明细加载失败';
    } finally {
        detailLoading.value = false;
    }
};

const loadMonth = async () => {
    loading.value = true;
    loadError.value = '';
    try {
        const rows = await getCalendar(fmt(monthStart.value), fmt(monthEnd.value));
        const map = new Map<string, TrendPoint>();
        rows.forEach((row) => map.set(row.statDate, row));
        stats.value = map;

        if (selectedDate.value && !selectedDate.value.startsWith(monthKey.value)) {
            selectedDate.value = '';
            detail.value = null;
        }
        if (!selectedDate.value) {
            const firstOfData = [...map.keys()].sort()[0];
            if (todayKey.startsWith(monthKey.value)) {
                await selectDay(todayKey);
            } else if (firstOfData) {
                await selectDay(firstOfData);
            }
        }
    } catch (e) {
        loadError.value = e instanceof Error ? e.message : '日历加载失败';
    } finally {
        loading.value = false;
    }
};

const shiftMonth = (delta: number) => {
    cursor.value = new Date(cursor.value.getFullYear(), cursor.value.getMonth() + delta, 1);
    selectedDate.value = '';
    detail.value = null;
    loadMonth();
};

const goToday = () => {
    cursor.value = new Date(today.getFullYear(), today.getMonth(), 1);
    selectedDate.value = '';
    detail.value = null;
    loadMonth();
};

const loadCourses = async () => {
    try {
        const page = await getCourses({ page: 1, size: 200 });
        const map = new Map<number, string>();
        page.records.forEach((item: Course) => map.set(item.id, item.name));
        courseNames.value = map;
    } catch {
        // 课程名只用于展示，取不到就退回“课程 #id”
    }
};

onMounted(async () => {
    await loadCourses();
    await loadMonth();
});
</script>
