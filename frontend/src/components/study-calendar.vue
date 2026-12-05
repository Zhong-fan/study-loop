<template>
    <section class="rounded-xl border border-line bg-surface p-4">
        <div class="mb-4 flex flex-wrap items-center gap-3">
            <div class="mr-auto">
                <h2 class="text-sm font-medium text-ink">学习日历</h2>
                <p class="mt-1 text-xs text-ink-muted">颜色越深，当天练得越多；点日期看当天错题</p>
            </div>
            <div class="flex items-center gap-1">
                <button
                    type="button"
                    class="grid size-7 place-items-center rounded-md border border-line text-ink-muted hover:bg-surface-2"
                    aria-label="上个月"
                    @click="shiftMonth(-1)"
                >‹</button>
                <span class="min-w-24 text-center text-xs font-medium text-ink">{{ monthLabel }}</span>
                <button
                    type="button"
                    class="grid size-7 place-items-center rounded-md border border-line text-ink-muted hover:bg-surface-2"
                    aria-label="下个月"
                    @click="shiftMonth(1)"
                >›</button>
            </div>
        </div>

        <div v-if="error" class="rounded-md border border-danger/30 bg-danger-soft px-3 py-2 text-xs text-danger">
            {{ error }}
            <button type="button" class="ml-2 underline" @click="loadMonth">重试</button>
        </div>

        <div v-else class="grid gap-4 lg:grid-cols-[minmax(0,1fr)_minmax(0,20rem)]">
            <div>
                <div class="calendar-weekdays">
                    <span v-for="w in weekdays" :key="w">{{ w }}</span>
                </div>
                <div class="calendar-grid">
                    <template v-for="(cell, i) in cells" :key="i">
                        <span v-if="!cell.date" class="calendar-blank"></span>
                        <button
                            v-else
                            type="button"
                            class="calendar-day"
                            :class="[
                                `heat-${heat(cell.date)}`,
                                selectedDate === cell.date ? 'is-selected' : '',
                                cell.isToday ? 'is-today' : ''
                            ]"
                            :aria-pressed="selectedDate === cell.date"
                            :aria-label="`${cell.date}，${cell.reviewCount} 题`"
                            @click="selectDay(cell.date)"
                        >
                            <span class="calendar-day-number">{{ cell.day }}</span>
                            <span v-if="cell.reviewCount" class="calendar-day-count">{{ cell.reviewCount }}</span>
                            <span v-if="cell.wrongCount" class="calendar-day-wrong" title="有错题"></span>
                        </button>
                    </template>
                </div>
                <div class="mt-2 flex items-center justify-end gap-1 text-[10px] text-ink-subtle">
                    <span>少</span>
                    <span class="size-2.5 rounded-sm heat-1"></span>
                    <span class="size-2.5 rounded-sm heat-2"></span>
                    <span class="size-2.5 rounded-sm heat-3"></span>
                    <span>多</span>
                </div>
            </div>

            <aside class="min-w-0 rounded-lg border border-line-soft bg-reader/60 p-3">
                <template v-if="selectedDate && daily">
                    <div class="flex items-start justify-between gap-2">
                        <div>
                            <p class="text-sm font-medium text-ink">{{ selectedLabel }}</p>
                            <p class="mt-1 text-xs text-ink-muted">
                                学习 {{ daily.reviewCount }} 题 · 对 {{ daily.correctCount }} · 错 {{ daily.wrongCount }}
                            </p>
                        </div>
                        <span class="rounded-full bg-surface px-2 py-0.5 text-xs text-ink-muted">
                            {{ daily.reviewCount ? Math.round(daily.accuracy * 100) + '%' : '—' }}
                        </span>
                    </div>

                    <div v-if="daily.wrongQuestions.length" class="mt-3 space-y-2">
                        <p class="text-xs font-medium text-ink-muted">当天错题</p>
                        <article
                            v-for="item in daily.wrongQuestions"
                            :key="item.attemptId"
                            class="rounded-md border border-line bg-surface p-2.5"
                        >
                            <div class="flex items-center gap-2 text-[11px] text-ink-muted">
                                <span>{{ typeText(item.type) }}</span>
                                <span class="text-danger">得分 {{ Math.round(item.score * 100) }}%</span>
                                <span class="ml-auto">{{ timeOf(item.answeredAt) }}</span>
                            </div>
                            <RouterLink
                                :to="{ path: '/practice', query: { questionId: item.questionId } }"
                                class="mt-1 line-clamp-3 block text-xs leading-relaxed text-ink no-underline hover:text-brand"
                                title="去重练这道题"
                            >{{ item.stem }}</RouterLink>
                        </article>
                    </div>
                    <p v-else-if="daily.reviewCount" class="mt-4 rounded-md bg-ok-soft px-3 py-2 text-xs text-ok">
                        这天没有错题，保持住。
                    </p>
                    <p v-else class="mt-4 text-center text-xs text-ink-muted">这天没有练习记录。</p>
                </template>
                <div v-else class="grid h-full min-h-36 place-items-center text-center text-xs text-ink-muted">
                    点击左侧日期，查看当天学习量和错题。
                </div>
            </aside>
        </div>
    </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { getCalendar, getDailyStats } from '@/api';
import type { CalendarDay, DailyStats } from '@/api/types';

const props = defineProps<{ courseId: number | null }>();

const weekdays = ['一', '二', '三', '四', '五', '六', '日'];
const now = new Date();
const month = ref(`${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`);
const selectedDate = ref('');
const days = ref<Map<string, CalendarDay>>(new Map());
const daily = ref<DailyStats | null>(null);
const error = ref('');

const monthLabel = computed(() => {
    const [y, m] = month.value.split('-').map(Number);
    return `${y} 年 ${m} 月`;
});

const selectedLabel = computed(() => {
    if (!selectedDate.value) {
        return '';
    }
    return new Date(`${selectedDate.value}T00:00:00`).toLocaleDateString('zh-CN', {
        month: 'long',
        day: 'numeric',
        weekday: 'long'
    });
});

const todayKey = () => {
    const d = new Date();
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

interface CalendarCell {
    date: string;
    day: number;
    reviewCount: number;
    wrongCount: number;
    isToday: boolean;
}

const cells = computed<CalendarCell[]>(() => {
    const [y, m] = month.value.split('-').map(Number);
    const first = new Date(y, m - 1, 1);
    const offset = (first.getDay() + 6) % 7;
    const total = new Date(y, m, 0).getDate();
    const today = todayKey();
    const result: CalendarCell[] = [];
    for (let i = 0; i < offset; i++) {
        result.push({ date: '', day: 0, reviewCount: 0, wrongCount: 0, isToday: false });
    }
    for (let d = 1; d <= total; d++) {
        const key = `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
        const item = days.value.get(key);
        result.push({
            date: key,
            day: d,
            reviewCount: item?.reviewCount || 0,
            wrongCount: item?.wrongCount || 0,
            isToday: key === today
        });
    }
    while (result.length % 7 !== 0) {
        result.push({ date: '', day: 0, reviewCount: 0, wrongCount: 0, isToday: false });
    }
    return result;
});

const heat = (date: string) => {
    const count = days.value.get(date)?.reviewCount || 0;
    if (count >= 10) return 3;
    if (count >= 5) return 2;
    if (count > 0) return 1;
    return 0;
};

const loadMonth = async () => {
    error.value = '';
    try {
        const list = await getCalendar(month.value, props.courseId);
        days.value = new Map((list || []).map((item) => [item.date, item]));
        if (selectedDate.value && !selectedDate.value.startsWith(month.value)) {
            selectedDate.value = '';
            daily.value = null;
        }
        if (!selectedDate.value) {
            const today = todayKey();
            const candidate = days.value.has(today) ? today : [...days.value.keys()].sort().pop();
            if (candidate) {
                await selectDay(candidate);
            }
        }
    } catch (e: any) {
        error.value = e?.message || '日历加载失败';
    }
};

const selectDay = async (date: string) => {
    selectedDate.value = date;
    try {
        daily.value = await getDailyStats(date, props.courseId);
    } catch (e: any) {
        error.value = e?.message || '当天记录加载失败';
    }
};

const shiftMonth = async (delta: number) => {
    const [y, m] = month.value.split('-').map(Number);
    const next = new Date(y, m - 1 + delta, 1);
    month.value = `${next.getFullYear()}-${String(next.getMonth() + 1).padStart(2, '0')}`;
    selectedDate.value = '';
    daily.value = null;
    await loadMonth();
};

const typeText = (type: string) => ({
    SINGLE: '单选', MULTIPLE: '多选', JUDGE: '判断', BLANK: '填空',
    SUBJECTIVE: '主观', CODE: '代码', COMPOSITE: '综合'
}[type] || type);

const timeOf = (iso: string) => new Date(iso).toLocaleTimeString('zh-CN', {
    hour: '2-digit',
    minute: '2-digit'
});

watch(() => props.courseId, async () => {
    selectedDate.value = '';
    daily.value = null;
    await loadMonth();
});

onMounted(loadMonth);
</script>

<style scoped>
.calendar-weekdays,
.calendar-grid {
    display: grid;
    grid-template-columns: repeat(7, minmax(0, 1fr));
    gap: 4px;
}
.calendar-weekdays {
    margin-bottom: 4px;
    color: var(--color-ink-subtle);
    font-size: 10px;
    text-align: center;
}
.calendar-blank {
    aspect-ratio: 1;
}
.calendar-day {
    position: relative;
    display: flex;
    aspect-ratio: 1;
    min-height: 36px;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    border: 1px solid transparent;
    border-radius: 6px;
    background: var(--color-surface-2);
    color: var(--color-ink);
    font-size: 12px;
    transition: background 0.15s, border-color 0.15s;
}
.calendar-day:hover {
    border-color: var(--color-brand);
}
.calendar-day.is-selected {
    border-color: var(--color-brand);
    box-shadow: 0 0 0 1px var(--color-brand) inset;
}
.calendar-day.is-today .calendar-day-number {
    color: var(--color-brand);
    font-weight: 700;
}
.calendar-day-number {
    line-height: 1;
}
.calendar-day-count {
    margin-top: 2px;
    font-size: 9px;
    color: var(--color-ink-muted);
}
.calendar-day-wrong {
    position: absolute;
    top: 4px;
    right: 4px;
    width: 4px;
    height: 4px;
    border-radius: 50%;
    background: #e03131;
}
.heat-0 {
    background: var(--color-surface-2);
}
.heat-1 {
    background: #e7edff;
}
.heat-2 {
    background: #b9c8ff;
}
.heat-3 {
    background: #7f96f5;
    color: #fff;
}
.heat-3 .calendar-day-count {
    color: #eef2ff;
}
</style>
