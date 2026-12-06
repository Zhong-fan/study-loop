<template>
    <section class="calendar-card">
        <header class="calendar-header">
            <div class="min-w-0">
                <h2 class="calendar-title">学习日历</h2>
            </div>
            <div class="month-nav">
                <button type="button" class="icon-button" aria-label="上个月" @click="shiftMonth(-1)">
                    <ChevronLeftIcon class="size-4" />
                </button>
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

        <div v-else class="calendar-month">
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
                            'has-activity': cell.reviewCount > 0
                        }"
                        :aria-label="cell.reviewCount
                            ? `${cell.date}，${cell.reviewCount} 题，正确 ${cell.correctCount}，错误 ${cell.wrongCount}`
                            : `${cell.date}，没有学习记录`"
                        @click="openDay(cell)"
                    >
                        <template v-if="cell.reviewCount">
                            <span class="calendar-face">{{ faceFor(cell.date) }}</span>
                            <span class="calendar-bar" aria-hidden="true">
                                <span class="bar-correct" :style="{ width: `${correctPercent(cell)}%` }"></span>
                                <span class="bar-wrong" :style="{ width: `${100 - correctPercent(cell)}%` }"></span>
                            </span>
                            <span v-if="cell.wrongCount" class="wrong-dot" title="有错题"></span>
                        </template>
                        <span v-else class="day-number">{{ cell.day }}</span>
                    </button>
                </template>
            </div>
            <div class="calendar-foot">
                <span><span class="legend-face">🙂</span>当天练过</span>
                <span><span class="legend-bar"><i class="bar-correct"></i><i class="bar-wrong"></i></span>正确 / 错误</span>
            </div>
        </div>
    </section>

    <Teleport to="body">
        <div v-if="modalOpen" class="day-modal-backdrop" @click.self="closeModal">
            <section class="day-modal" role="dialog" aria-modal="true" aria-label="当天学习记录" @keydown.esc="closeModal">
                <header class="modal-head">
                    <span class="modal-icon-spacer"></span>
                    <p class="modal-date">{{ modalDate }}</p>
                    <button type="button" class="modal-icon" aria-label="关闭" @click="closeModal">
                        <XIcon class="size-4" />
                    </button>
                </header>

                <div v-if="loadingDaily" class="modal-loading">加载中…</div>
                <template v-else-if="daily">
                    <div class="summary-rows">
                        <div class="summary-row">
                            <span class="summary-face is-ok">☺</span>
                            <span class="summary-label">正确</span>
                            <span class="summary-track"><i class="is-ok" :style="{ width: `${correctPercent(daily)}%` }"></i></span>
                            <b>{{ daily.correctCount }}</b>
                        </div>
                        <div class="summary-row">
                            <span class="summary-face is-bad">☹</span>
                            <span class="summary-label">错误</span>
                            <span class="summary-track"><i class="is-bad" :style="{ width: `${100 - correctPercent(daily)}%` }"></i></span>
                            <b>{{ daily.wrongCount }}</b>
                        </div>
                    </div>

                    <div class="summary-meta">
                        <div><b>{{ durationText }}</b><span>时长</span></div>
                        <div><b>{{ accuracyText }}</b><span>正确率</span></div>
                    </div>

                    <button type="button" class="detail-button" @click="goWrongBook">
                        查看详情
                    </button>
                </template>
            </section>
        </div>
    </Teleport>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { ChevronLeftIcon, ChevronRightIcon, XIcon } from '@lucide/vue';
import { getCalendar, getDailyStats } from '@/api';
import type { CalendarDay, DailyStats } from '@/api/types';

const props = defineProps<{ courseId: number | null }>();
const router = useRouter();

const weekdays = ['一', '二', '三', '四', '五', '六', '日'];
const faces = ['😊', '😄', '🙂', '😎', '🤓', '😌', '🫡', '🤔'];
const now = new Date();
const month = ref(`${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`);
const selectedDate = ref('');
const days = ref<Map<string, CalendarDay>>(new Map());
const daily = ref<DailyStats | null>(null);
const error = ref('');
const modalOpen = ref(false);
const loadingDaily = ref(false);

const monthLabel = computed(() => {
    const [y, m] = month.value.split('-').map(Number);
    return `${y} 年 ${m} 月`;
});

const modalDate = computed(() => {
    if (!selectedDate.value) {
        return '';
    }
    const date = new Date(`${selectedDate.value}T00:00:00`);
    return `${date.getFullYear()}年${date.getMonth() + 1}月${date.getDate()}日`;
});

const accuracyText = computed(() => {
    if (!daily.value || !daily.value.reviewCount) {
        return '—';
    }
    return `${Math.round(daily.value.accuracy * 100)}%`;
});

const durationText = computed(() => {
    const seconds = Math.max(0, Math.round((daily.value?.totalCostMs || 0) / 1000));
    if (seconds < 60) {
        return `${seconds} 秒`;
    }
    const minutes = Math.floor(seconds / 60);
    const rest = seconds % 60;
    return rest ? `${minutes} 分 ${rest} 秒` : `${minutes} 分钟`;
});

const todayKey = () => {
    const d = new Date();
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

interface CalendarCell {
    date: string;
    day: number;
    reviewCount: number;
    correctCount: number;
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
        result.push({ date: '', day: 0, reviewCount: 0, correctCount: 0, wrongCount: 0, isToday: false });
    }
    for (let d = 1; d <= total; d++) {
        const key = `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
        const item = days.value.get(key);
        result.push({
            date: key,
            day: d,
            reviewCount: item?.reviewCount || 0,
            correctCount: item?.correctCount || 0,
            wrongCount: item?.wrongCount || 0,
            isToday: key === today
        });
    }
    while (result.length % 7 !== 0) {
        result.push({ date: '', day: 0, reviewCount: 0, correctCount: 0, wrongCount: 0, isToday: false });
    }
    return result;
});

/** 同一天总是同一个表情，避免每次渲染乱跳 */
const faceFor = (date: string) => {
    let hash = 0;
    for (const ch of date) {
        hash = (hash * 31 + ch.charCodeAt(0)) >>> 0;
    }
    return faces[hash % faces.length];
};

const correctPercent = (item: { reviewCount: number; correctCount: number }) =>
    item.reviewCount ? Math.round((item.correctCount / item.reviewCount) * 100) : 0;

const loadMonth = async () => {
    error.value = '';
    try {
        const list = await getCalendar(month.value, props.courseId);
        days.value = new Map((list || []).map((item) => [item.date, item]));
    } catch (e: any) {
        error.value = e?.message || '日历加载失败';
    }
};

const openDay = async (cell: CalendarCell) => {
    if (!cell.reviewCount) {
        return;
    }
    selectedDate.value = cell.date;
    modalOpen.value = true;
    loadingDaily.value = true;
    error.value = '';
    try {
        daily.value = await getDailyStats(cell.date, props.courseId);
    } catch (e: any) {
        error.value = e?.message || '当天记录加载失败';
        modalOpen.value = false;
    } finally {
        loadingDaily.value = false;
    }
};

const closeModal = () => {
    modalOpen.value = false;
};

const goWrongBook = () => {
    if (!selectedDate.value) {
        return;
    }
    const query: Record<string, string> = { date: selectedDate.value };
    if (props.courseId) {
        query.courseId = String(props.courseId);
    }
    closeModal();
    router.push({ path: '/wrong-book', query });
};

const shiftMonth = async (delta: number) => {
    const [y, m] = month.value.split('-').map(Number);
    const next = new Date(y, m - 1 + delta, 1);
    month.value = `${next.getFullYear()}-${String(next.getMonth() + 1).padStart(2, '0')}`;
    selectedDate.value = '';
    daily.value = null;
    closeModal();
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
    closeModal();
    await loadMonth();
});

onMounted(loadMonth);
</script>

<style scoped>
.calendar-card {
    display: flex;
    flex-direction: column;
    min-height: calc(100vh - 11rem);
    border: 1px solid var(--color-line);
    border-radius: 16px;
    background: var(--color-surface);
    padding: 24px 28px;
}
.calendar-header {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 16px;
    padding-bottom: 16px;
    border-bottom: 1px solid var(--color-line-soft);
}
.calendar-title {
    color: var(--color-ink-strong);
    font-size: clamp(20px, 1.5vw, 28px);
    font-weight: 650;
    letter-spacing: -0.02em;
}
.month-nav {
    display: flex;
    align-items: center;
    gap: 4px;
    flex: none;
}
.icon-button {
    display: grid;
    width: 36px;
    height: 36px;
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
.icon-button svg {
    width: 19px;
    height: 19px;
}
.month-label {
    min-width: 122px;
    color: var(--color-ink);
    font-size: clamp(13px, 1vw, 16px);
    font-weight: 650;
    text-align: center;
}
.calendar-month {
    display: flex;
    flex: 1;
    flex-direction: column;
    padding-top: 16px;
}
.weekdays,
.days {
    display: grid;
    flex: 1;
    grid-auto-rows: minmax(64px, 1fr);
    grid-template-columns: repeat(7, minmax(0, 1fr));
    gap: 6px;
}
.weekdays {
    margin-bottom: 8px;
    color: var(--color-ink-muted);
    font-size: clamp(11px, 0.9vw, 15px);
    font-weight: 600;
    letter-spacing: 0.08em;
    text-align: center;
}
.calendar-blank {
    min-height: clamp(78px, 9vh, 118px);
}
.calendar-day {
    position: relative;
    display: flex;
    min-height: clamp(78px, 9vh, 118px);
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 3px;
    border: 1px solid transparent;
    border-radius: 10px;
    background: transparent;
    color: var(--color-ink);
    transition: background 0.15s, border-color 0.15s;
}
.calendar-day:hover {
    background: var(--color-surface-2);
}
.calendar-day.is-today {
    border-color: color-mix(in srgb, var(--color-brand) 40%, transparent);
}
.calendar-day.is-selected {
    border-color: var(--color-brand);
}
.day-number {
    color: var(--color-ink-muted);
    font-size: clamp(16px, 1.25vw, 23px);
    font-weight: 500;
    line-height: 1;
}
.calendar-day.is-today .day-number {
    color: var(--color-brand);
    font-weight: 700;
}
.calendar-face {
    font-size: clamp(34px, 2.8vw, 54px);
    line-height: 1;
}
.calendar-bar {
    display: flex;
    width: 62%;
    height: 6px;
    overflow: hidden;
    border-radius: 999px;
    background: var(--color-line-soft);
}
.bar-correct {
    display: block;
    height: 100%;
    background: #7fc8b2;
}
.bar-wrong {
    display: block;
    height: 100%;
    background: #df7b61;
}
.wrong-dot {
    position: absolute;
    top: 8px;
    right: 10px;
    width: 7px;
    height: 7px;
    border-radius: 999px;
    background: #df7b61;
}
.calendar-foot {
    display: flex;
    align-items: center;
    gap: 16px;
    margin-top: 14px;
    color: var(--color-ink-muted);
    font-size: clamp(11px, 0.9vw, 14px);
}
.calendar-foot > span {
    display: inline-flex;
    align-items: center;
    gap: 4px;
}
.legend-face {
    font-size: 16px;
}
.legend-bar {
    display: inline-flex;
    width: 24px;
    height: 5px;
    overflow: hidden;
    border-radius: 999px;
}
.legend-bar .bar-correct {
    width: 50%;
}
.legend-bar .bar-wrong {
    width: 50%;
}
.calendar-error {
    margin-top: 14px;
    border-radius: 8px;
    background: var(--color-danger-soft);
    padding: 8px 10px;
    color: var(--color-danger);
    font-size: 11px;
}

/* modal */
.day-modal-backdrop,
.day-modal {
    font-family: var(--font-sans, system-ui, -apple-system, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif);
}
/* Teleport 到 body 后，全局 p/h3 的衬线规则会覆盖继承；统一收口到系统 sans */
.day-modal * {
    font-family: var(--font-sans, system-ui, -apple-system, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif);
}
.day-modal-backdrop {
    position: fixed;
    inset: 0;
    z-index: 80;
    display: grid;
    place-items: center;
    background: rgb(15 23 42 / 0.32);
    padding: 16px;
    backdrop-filter: blur(2px);
}
.day-modal {
    width: 100%;
    max-width: 420px;
    max-height: min(720px, 88vh);
    overflow-y: auto;
    border: 1px solid var(--color-line);
    border-radius: 16px;
    background: var(--color-surface);
    box-shadow: 0 24px 70px rgb(15 23 42 / 0.22);
    padding: 18px;
}
.modal-head {
    display: grid;
    grid-template-columns: 30px minmax(0, 1fr) 30px;
    align-items: center;
    gap: 8px;
    padding-bottom: 4px;
}
.modal-date {
    color: var(--color-ink-strong);
    font-family: var(--font-sans, system-ui, sans-serif);
    font-size: 14px;
    font-weight: 600;
    text-align: center;
    letter-spacing: 0.01em;
}
.modal-icon-spacer {
    width: 30px;
    height: 30px;
}
.modal-icon {
    display: grid;
    width: 30px;
    height: 30px;
    flex: none;
    place-items: center;
    border-radius: 8px;
    color: var(--color-ink-muted);
}
.modal-icon:hover {
    background: var(--color-surface-2);
    color: var(--color-ink);
}
.modal-loading {
    padding: 40px 0;
    color: var(--color-ink-muted);
    font-size: 12px;
    text-align: center;
}
.summary-rows {
    display: flex;
    flex-direction: column;
    gap: 18px;
    padding: 26px 4px 20px;
}
.summary-row {
    display: grid;
    grid-template-columns: 22px 36px minmax(0, 1fr) 34px;
    align-items: center;
    gap: 8px;
    color: var(--color-ink-muted);
    font-size: 11px;
}
.summary-row b {
    color: var(--color-ink-strong);
    font-size: 14px;
    text-align: right;
}
.summary-face {
    display: grid;
    width: 20px;
    height: 20px;
    place-items: center;
    border: 1px solid currentColor;
    border-radius: 50%;
    font-size: 12px;
}
.summary-face.is-ok {
    color: #55a894;
}
.summary-face.is-bad {
    color: #cf6a51;
}
.summary-track {
    display: block;
    height: 10px;
    overflow: hidden;
    border-radius: 999px;
    background: var(--color-surface-2);
}
.summary-track i {
    display: block;
    height: 100%;
    border-radius: inherit;
}
.summary-track i.is-ok {
    background: #7fc8b2;
}
.summary-track i.is-bad {
    background: #df7b61;
}
.summary-meta {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    padding: 16px 0 4px;
}
.summary-meta > div {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 2px;
}
.summary-meta b {
    color: var(--color-ink-strong);
    font-size: 17px;
    font-weight: 600;
}
.summary-meta span {
    color: var(--color-ink-muted);
    font-size: 9px;
}
.detail-button {
    width: 100%;
    height: 42px;
    margin-top: 16px;
    border-radius: 9px;
    background: #55a894;
    color: #fff;
    font-size: 13px;
    font-weight: 600;
    transition: opacity 0.15s;
}
.detail-button:hover {
    opacity: 0.9;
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
    .calendar-card {
        min-height: 0;
    }
    .calendar-day {
        min-height: 52px;
    }
    .calendar-blank {
        min-height: 52px;
    }
    .calendar-face {
        font-size: 26px;
    }
    .calendar-title {
        font-size: 18px;
    }
    .month-label {
        min-width: 0;
    }
    .weekdays {
        font-size: 10px;
    }
    .day-number {
        font-size: 15px;
    }
    .day-modal {
        max-height: 92vh;
        padding: 14px;
    }
}
</style>
