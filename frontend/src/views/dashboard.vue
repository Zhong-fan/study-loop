<template>
    <div class="flex min-h-[calc(100vh-8rem)] w-full flex-col">
        <LoadError v-if="loadError" :message="loadError" @retry="load" />
        <div class="mb-5">
            <h1 class="text-2xl font-semibold tracking-tight text-ink-strong">首页</h1>
        </div>

        <MaterialUploadPanel :courses="courses" :course-id="courseId" class="mb-4" />
        <StudyCalendar :course-id="courseId" class="mt-4" />

    </div>
</template>

<script setup lang="ts">
import LoadError from '@/components/load-error.vue';
import { computed, onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { getCourses } from '@/api';
import StudyCalendar from '@/components/study-calendar.vue';
import MaterialUploadPanel from '@/components/material-upload-panel.vue';

const route = useRoute();
const loading = ref(true);
const loadError = ref('');
const courses = ref<any[]>([]);
const courseId = ref<number | null>(null);
const courseInitialized = ref(false);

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
        loadError.value = error?.message || '首页数据加载失败';
    } finally {
        loading.value = false;
    }
};

onMounted(load);
</script>

