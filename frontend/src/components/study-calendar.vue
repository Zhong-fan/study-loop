<template>
    <section class="calendar-card">
        <header class="calendar-header">
            <div class="min-w-0">
                <p class="calendar-eyebrow">学习记录</p>
                <h2 class="calendar-title">学习日历</h2>
                <p class="calendar-subtitle">点日期看当天答对、答错和错题</p>
            </div>
            <div class="month-nav">
                <button type="button" class="icon-button" aria-label="上个月" @click="shiftMonth(-1)">
                    <ChevronLeftIcon class="size-4" />
                </button>
                <button type="button" class="today-button" @click="goToday">今天</button>
                <span class="month-label">{{ monthLabel }}</span>
                <button type="button" class="icon-button" aria-label="下个月" @click="shiftMonth(1)">
                    <ChevronRightIcon class="size-4" />
                </button>
            </div>
        </header>

        <div v-if="error" class="calendar-error">
            {{ error }}
            <button type="button" class="underline" @click="loadMonth">重试</button>
        </div>

        <div v-else class="calendar-layout">
            <div class="calendar-month">
                <div class="weekdays">
                    <span v-for="w in weekdays" :key="w">{{ w }}</span>
                </div>
                <div class="days">
                    <template v-for="(cell, i) in cells" :key="i">
                        <span v-if="!cell.date" class="calendar-blank"></span>
                        <button
                            v-else
                            type="button"
                            class="calendar-day"
                            :class="{
                                'is-selected': selectedDate === cell.date,
                                'is-today': cell.isToday,
                                [`activity-${heat(cell.date)}`]: true
                            }"
                            :aria-pressed="selectedDate === cell.date"
                            :aria-label="`${cell.date}，${cell.reviewCount} 题`"
                            @click="selectDay(cell.date)"
                        >
                            <span class="day-number">{{ cell.day }}</span>
                            <span v-if="cell.reviewCount" class="day-meta">
                                <span class="activity-dot"></span>
                                <span>{{ cell.reviewCount }}</span>
                            </span>
                            <span v-if="cell.wrongCount" class="wrong-dot" title="有错题"></span>
                        </button>
                    </template>
                </div>
                <div class="calendar-foot">
                    <span class="flex items-center gap-1.5"><span class="today-ring"></span>今天</span>
                    <span class="flex items-center gap-1.5"><span class="activity-dot"></span>有练习</span>
                    <span class="flex items-center gap-1.5"><span class="legend-wrong"></span>有错题</span>
                </div>
            </div>

            <aside class="detail-panel">
                <template v-if="selectedDate && daily">
                    <div class="detail-head">
                        <div>
                            <p class="detail-date">{{ selectedLabel }}</p>
                            <p class="detail-caption">
                                {{ daily.reviewCount ? '当天练习记录' : '这天还没有练习' }}
                            </p>
                        </div>
                        <span class="accuracy-badge">{{ accuracyText }}</span>
                    </div>

                    <div class="metrics">
                        <div class="metric">
                            <b>{{ daily.reviewCount }}</b>
                            <span>题</span>
                        </div>
                        <div class="metric">
                            <b class="text-ok">{{ daily.correctCount }}</b>
                            <span>对</span>
                        </div>
                        <div class="metric">
                            <b class="text-danger">{{ daily.wrongCount }}</b>
                            <span>错</span>
                        </div>
                        <div class="metric">
                            <b>{{ daily.reviewCount ? Math.round(daily.accuracy * 100) : 0 }}%</b>
                            <span>正确率</span>
                        </div>
                    </div>

                    <div class="accuracy-track" aria-hidden="true">
                        <span :style="{ width: `${Math.round((daily.accuracy || 0) * 100)}%` }"></span>
                    </div>

                    <div v-if="daily.wrongQuestions.length" class="wrong-block">
                        <div class="wrong-head">
                            <span>当天错题</span>
                            <span class="wrong-total">{{ daily.wrongQuestions.length }}</span>
                        </div>
                        <div class="wrong-list">
                            <RouterLink
                                v-for="item in daily.wrongQuestions"
                                :key="item.attemptId"
                                :to="{ path: '/practice', query: { questionId: item.questionId } }"
                                class="wrong-item"
                                title="去重练这道题"
                            >
                                <div class="wrong-meta">
                                    <span>{{ typeText(item.type) }}</span>
                                    <span class="wrong-score">得分 {{ Math.round(item.score * 100) }}%</span>
                                    <span class="ml-auto">{{ timeOf(item.answeredAt) }}</span>
                                </div>
                                <p class="wrong-stem">{{ item.stem }}</p>
                            </RouterLink>
                        </div>
                    </div>
                    <p v-else-if="daily.reviewCount" class="detail-clean">
                        这天没有错题，保持住。
                    </p>
                    <p v-else class="detail-empty-copy">换一天看看，或者去做一组题。</p>
                </template>

                <div v-else class="detail-placeholder">
                    <CalendarDaysIcon class="size-6" />
                    <p>选一个日期</p>
                    <span>当天的学习量和错题会出现在这里</span>
                </div>
            </aside>
        </div>
    </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { CalendarDaysIcon, ChevronLeftIcon, ChevronRightIcon } from '@lucide/vue';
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

const accuracyText = computed(() => {
    if (!daily.value || !daily.value.reviewCount) {
        return '—';
    }
    return `${Math.round(daily.value.accuracy * 100)}%`;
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

const goToday = async () => {
    const d = new Date();
    month.value = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
    selectedDate.value = todayKey();
    daily.value = null;
    await loadMonth();
    await selectDay(selectedDate.value);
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
.calendar-card {
    border: 1px solid var(--color-line);
    border-radius: 14px;
    background: var(--color-surface);
    padding: 20px;
}
.calendar-header {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 16px;
    padding-bottom: 16px;
    border-bottom: 1px solid var(--color-line-soft);
}
.calendar-eyebrow {
    color: var(--color-ink-subtle);
    font-size: 10px;
    font-weight: 600;
    letter-spacing: 0.14em;
    text-transform: uppercase;
}
.calendar-title {
    margin-top: 3px;
    color: var(--color-ink-strong);
    font-size: 15px;
    font-weight: 600;
    letter-spacing: -0.01em;
}
.calendar-subtitle {
    margin-top: 3px;
    color: var(--color-ink-muted);
    font-size: 11px;
}
.month-nav {
    display: flex;
    align-items: center;
    gap: 4px;
    flex: none;
}
.icon-button {
    display: grid;
    width: 28px;
    height: 28px;
    place-items: center;
    border: 1px solid var(--color-line);
    border-radius: 7px;
    color: var(--color-ink-muted);
    transition: background 0.15s, color 0.15s;
}
.icon-button:hover {
    background: var(--color-surface-2);
    color: var(--color-ink);
}
.today-button {
    height: 28px;
    padding: 0 10px;
    border: 1px solid var(--color-line);
    border-radius: 7px;
    color: var(--color-ink-muted);
    font-size: 11px;
}
.today-button:hover {
    background: var(--color-surface-2);
    color: var(--color-ink);
}
.month-label {
    min-width: 88px;
    color: var(--color-ink);
    font-size: 12px;
    font-weight: 600;
    text-align: center;
}
.calendar-layout {
    display: grid;
    gap: 20px;
    padding-top: 16px;
}
.calendar-month {
    min-width: 0;
}
.weekdays,
.days {
    display: grid;
    grid-template-columns: repeat(7, minmax(0, 1fr));
    gap: 4px;
}
.weekdays {
    margin-bottom: 6px;
    color: var(--color-ink-subtle);
    font-size: 9px;
    font-weight: 600;
    letter-spacing: 0.08em;
    text-align: center;
}
.calendar-blank {
    height: 46px;
}
.calendar-day {
    position: relative;
    display: flex;
    height: 46px;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 2px;
    border: 1px solid color-mix(in srgb, var(--color-line) 70%, transparent);
    border-radius: 9px;
    background: var(--color-surface);
    color: var(--color-ink);
    transition: background 0.15s, border-color 0.15s, color 0.15s;
}
.calendar-day:hover {
    background: var(--color-surface-2);
}
.calendar-day.activity-1 {
    background: color-mix(in srgb, var(--color-brand) 6%, transparent);
}
.calendar-day.activity-2 {
    background: color-mix(in srgb, var(--color-brand) 10%, transparent);
}
.calendar-day.activity-3 {
    background: color-mix(in srgb, var(--color-brand) 15%, transparent);
}
.calendar-day.is-today {
    border-color: color-mix(in srgb, var(--color-brand) 55%, transparent);
}
.calendar-day.is-selected {
    background: var(--color-brand);
    border-color: var(--color-brand);
    color: #fff;
}
.calendar-day.is-selected:hover {
    background: var(--color-brand);
}
.day-number {
    font-size: 12px;
    font-weight: 500;
    line-height: 1;
}
.calendar-day.is-today:not(.is-selected) .day-number {
    color: var(--color-brand);
    font-weight: 700;
}
.day-meta {
    display: flex;
    align-items: center;
    gap: 2px;
    height: 9px;
    color: var(--color-ink-muted);
    font-size: 8px;
    line-height: 1;
}
.activity-dot {
    display: inline-block;
    width: 3px;
    height: 3px;
    border-radius: 999px;
    background: currentColor;
    opacity: 0.7;
}
.calendar-day.is-selected .day-meta {
    color: #eef2ff;
}
.wrong-dot {
    position: absolute;
    top: 5px;
    right: 5px;
    width: 4px;
    height: 4px;
    border-radius: 999px;
    background: #e03131;
}
.calendar-day.is-selected .wrong-dot {
    background: #ffd8d8;
}
.calendar-foot {
    display: flex;
    align-items: center;
    gap: 12px;
    margin-top: 10px;
    color: var(--color-ink-subtle);
    font-size: 9px;
}
.today-ring {
    display: inline-block;
    width: 9px;
    height: 9px;
    border: 1px solid color-mix(in srgb, var(--color-brand) 60%, transparent);
    border-radius: 3px;
}
.legend-wrong {
    display: inline-block;
    width: 4px;
    height: 4px;
    border-radius: 999px;
    background: #e03131;
}
.detail-panel {
    min-width: 0;
    border: 1px solid var(--color-line-soft);
    border-radius: 12px;
    background: var(--color-surface-2);
    padding: 14px;
}
.detail-head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 8px;
}
.detail-date {
    color: var(--color-ink-strong);
    font-size: 13px;
    font-weight: 600;
}
.detail-caption {
    margin-top: 2px;
    color: var(--color-ink-muted);
    font-size: 10px;
}
.accuracy-badge {
    padding: 3px 7px;
    border: 1px solid var(--color-line);
    border-radius: 999px;
    background: var(--color-surface);
    color: var(--color-ink-muted);
    font-size: 10px;
    font-weight: 600;
}
.metrics {
    display: grid;
    grid-template-columns: repeat(4, minmax(0, 1fr));
    gap: 6px;
    margin-top: 14px;
}
.metric {
    display: flex;
    min-width: 0;
    flex-direction: column;
    gap: 1px;
}
.metric b {
    color: var(--color-ink-strong);
    font-size: 18px;
    font-weight: 650;
    line-height: 1.1;
}
.metric span {
    color: var(--color-ink-muted);
    font-size: 9px;
}
.accuracy-track {
    height: 3px;
    margin-top: 12px;
    overflow: hidden;
    border-radius: 999px;
    background: var(--color-line-soft);
}
.accuracy-track span {
    display: block;
    height: 100%;
    border-radius: inherit;
    background: var(--color-brand);
    transition: width 0.3s ease;
}
.wrong-block {
    margin-top: 14px;
    border-top: 1px solid var(--color-line-soft);
    padding-top: 12px;
}
.wrong-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    color: var(--color-ink-muted);
    font-size: 10px;
    font-weight: 600;
}
.wrong-total {
    display: grid;
    min-width: 18px;
    height: 18px;
    place-items: center;
    border-radius: 999px;
    background: var(--color-danger-soft);
    color: var(--color-danger);
    font-size: 9px;
}
.wrong-list {
    display: flex;
    max-height: 184px;
    flex-direction: column;
    gap: 6px;
    margin-top: 8px;
    overflow-y: auto;
    padding-right: 2px;
}
.wrong-item {
    display: block;
    border: 1px solid var(--color-line);
    border-radius: 8px;
    background: var(--color-surface);
    padding: 8px;
    color: inherit;
    text-decoration: none;
    transition: border-color 0.15s, background 0.15s;
}
.wrong-item:hover {
    border-color: color-mix(in srgb, var(--color-brand) 45%, var(--color-line));
    background: var(--color-brand-soft);
}
.wrong-meta {
    display: flex;
    align-items: center;
    gap: 8px;
    color: var(--color-ink-subtle);
    font-size: 9px;
}
.wrong-score {
    color: var(--color-danger);
}
.wrong-stem {
    display: -webkit-box;
    margin-top: 4px;
    overflow: hidden;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
    color: var(--color-ink);
    font-size: 11px;
    line-height: 1.55;
}
.detail-clean,
.detail-empty-copy {
    margin-top: 14px;
    border-radius: 8px;
    background: var(--color-surface);
    padding: 10px;
    color: var(--color-ink-muted);
    font-size: 10px;
    text-align: center;
}
.detail-placeholder {
    display: grid;
    min-height: 220px;
    place-items: center;
    align-content: center;
    gap: 6px;
    color: var(--color-ink-subtle);
    text-align: center;
}
.detail-placeholder p {
    color: var(--color-ink-muted);
    font-size: 12px;
    font-weight: 600;
}
.detail-placeholder span {
    max-width: 180px;
    font-size: 10px;
    line-height: 1.6;
}
.calendar-error {
    margin-top: 14px;
    border-radius: 8px;
    background: var(--color-danger-soft);
    padding: 8px 10px;
    color: var(--color-danger);
    font-size: 11px;
}
@media (min-width: 900px) {
    .calendar-layout {
        grid-template-columns: minmax(0, 1fr) 280px;
        align-items: start;
    }
    .detail-panel {
        min-height: 100%;
    }
}
@media (max-width: 620px) {
    .calendar-card {
        padding: 16px;
    }
    .calendar-header {
        flex-direction: column;
    }
    .month-nav {
        width: 100%;
        justify-content: space-between;
    }
    .month-label {
        min-width: 0;
    }
    .calendar-day {
        height: 42px;
        border-radius: 8px;
    }
    .calendar-blank {
        height: 42px;
    }
    .metrics {
        gap: 4px;
    }
    .metric b {
        font-size: 16px;
    }
}
</style>
