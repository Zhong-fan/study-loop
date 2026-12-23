<template>
    <div class="study-desk">
        <section class="desk-welcome">
            <div>
                <p>{{ today }}</p>
                <h1>{{ greeting }}，{{ name }}</h1>
                <div class="desk-actions">
                    <RouterLink v-if="loading || courses.length" to="/practice"><ZapIcon />开始练习</RouterLink>
                    <RouterLink v-else to="/courses?create=1"><BookPlusIcon />新建课程</RouterLink>
                    <RouterLink to="/wrong-book"><BookmarkCheckIcon />回顾错题</RouterLink>
                </div>
            </div>
        </section>
        <LoadError v-if="loadError" :message="loadError" @retry="load" />
        <div class="desk-grid">
            <MaterialUploadPanel :courses="courses" :course-id="courseId" :courses-loading="loading" />
            <StudyCalendar :course-id="courseId" />
        </div>
    </div>
</template>

<script setup lang="ts">
import LoadError from '@/components/load-error.vue';
import { onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { getCourses } from '@/api';
import StudyCalendar from '@/components/study-calendar.vue';
import MaterialUploadPanel from '@/components/material-upload-panel.vue';

import { BookPlusIcon, BookmarkCheckIcon, ZapIcon } from '@lucide/vue';

const now = new Date();
const today = now.toLocaleDateString('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' });
const greeting = now.getHours() < 12 ? '上午好' : now.getHours() < 18 ? '下午好' : '晚上好';
defineProps<{ name: string }>();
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

