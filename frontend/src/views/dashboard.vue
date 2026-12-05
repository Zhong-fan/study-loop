<template>
    <div class="mx-auto max-w-5xl">
        <LoadError v-if="loadError" :message="loadError" @retry="load" />
        <div class="mb-5 flex items-end justify-between gap-4">
            <div>
                <p class="text-xs text-ink-muted">{{ today }}</p>
                <h1 class="mt-1 text-2xl font-semibold tracking-tight text-ink-strong">概览</h1>
            </div>
            <div class="flex items-center gap-3">
                <select
                    v-model.number="courseId"
                    aria-label="选择课程"
                    class="h-8 rounded-md border border-line bg-surface px-2 text-xs text-ink outline-none focus:border-brand"
                    @change="load"
                >
                    <option :value="null">全部课程</option>
                    <option v-for="c in courses" :key="c.id" :value="c.id">{{ c.name }}</option>
                </select>
                <button
                    type="button"
                    class="rounded-md border border-line bg-surface px-3 py-1.5 text-xs text-ink hover:bg-surface-2"
                    @click="router.push({ path: '/courses', query: { create: '1' } })"
                >
                    新建课程
                </button>
                <button
                    type="button"
                    class="rounded-md bg-brand px-3 py-1.5 text-xs text-white hover:opacity-90"
                    @click="goUpload"
                >
                    上传资料
                </button>
            </div>
        </div>

        <StudyCalendar :course-id="courseId" class="mb-4" />

    </div>
</template>

<script setup lang="ts">
import LoadError from '@/components/load-error.vue';
import { computed, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { getCourses } from '@/api';
import StudyCalendar from '@/components/study-calendar.vue';

const router = useRouter();
const route = useRoute();
const loading = ref(true);
const loadError = ref('');
const courses = ref<any[]>([]);
const courseId = ref<number | null>(null);
const courseInitialized = ref(false);

const uploadCourseId = computed(() => courseId.value || courses.value[0]?.id || null);

const goUpload = () => {
    if (!uploadCourseId.value) {
        router.push({ path: '/courses', query: { create: '1' } });
        return;
    }
    router.push({ path: '/courses', query: { upload: uploadCourseId.value } });
};

const today = new Date().toLocaleDateString('zh-CN', {
    month: 'long',
    day: 'numeric',
    weekday: 'long'
});

const load = async () => {
    loading.value = true;
    loadError.value = '';
    try {
        const data = await getCourses({ page: 1, size: 100 });
        courses.value = data.records || [];
        if (!courseInitialized.value) {
            const queryCourse = Number(route.query.courseId || 0);
            courseId.value = courses.value.some((c: any) => c.id === queryCourse)
                ? queryCourse
                : (courses.value[0]?.id ?? null);
            courseInitialized.value = true;
        }
    } catch (error: any) {
        loadError.value = error?.message || '概览数据加载失败';
    } finally {
        loading.value = false;
    }
};

onMounted(load);
</script>

