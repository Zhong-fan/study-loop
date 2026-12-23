<template>
    <section class="upload-panel">
        <div class="upload-head">
            <div>
                <h2 class="upload-title">上传课程资料</h2>
                <p class="upload-subtitle">支持课件、讲义、真题和复习提纲；未选分类时由 AI 识别，解析后自动拆章</p>
            </div>
            <span v-if="files.length" class="upload-count">{{ doneCount }} / {{ files.length }} 已完成</span>
        </div>

        <div class="upload-body">
            <div
                class="dropzone"
                :class="{ 'is-dragging': dragging }"
                role="button"
                tabindex="0"
                @click="openPicker"
                @keydown.enter="openPicker"
                @keydown.space.prevent="openPicker"
                @dragover.prevent="dragging = true"
                @dragleave.prevent="dragging = false"
                @drop.prevent="onDrop"
            >
                <div class="dropzone-icon">
                    <UploadCloudIcon class="size-8" />
                </div>
                <p class="dropzone-title">拖放资料到这里</p>
                <p class="dropzone-help">
                    PDF、Office、文本、图片或 ZIP · 单个文件最大 50 MB
                </p>
                <button type="button" class="choose-button" @click.stop="openPicker">选择文件</button>
                <input
                    ref="inputEl"
                    type="file"
                    class="hidden"
                    multiple
                    :accept="accept"
                    @change="onInputChange"
                />

                <div v-if="files.length" class="file-list" @click.stop>
                    <article v-for="item in files" :key="item.id" class="file-row">
                        <div class="file-state" :class="`is-${item.status}`">
                            <FileTextIcon class="size-4" />
                        </div>
                        <div class="min-w-0 flex-1">
                            <p class="file-name">{{ item.file.name }}</p>
                            <p class="file-meta">
                                {{ formatSize(item.file.size) }}
                                <span v-if="item.status === 'uploading'">· 上传中…</span>
                                <span v-else-if="item.status === 'done'">· 已上传，后台解析中</span>
                                <span v-else-if="item.status === 'error'" class="text-danger">· {{ item.message }}</span>
                            </p>
                        </div>
                        <button
                            type="button"
                            class="file-remove"
                            aria-label="移除文件"
                            :disabled="item.status === 'uploading'"
                            @click="removeFile(item.id)"
                        >
                            <XIcon class="size-3.5" />
                        </button>
                    </article>
                </div>
            </div>

            <aside class="upload-options">
                <div class="option-block">
                    <label class="option-label" for="upload-course">归属课程</label>
                    <select
                        id="upload-course"
                        v-model.number="uploadCourseId"
                        class="option-select"
                        :disabled="uploading || !courses.length"
                    >
                        <option :value="null" disabled>选择课程</option>
                        <option v-for="c in courses" :key="c.id" :value="c.id">{{ c.name }}</option>
                    </select>
                    <p v-if="!courses.length && !coursesLoading" class="option-help">
                        还没有课程，请先到
                        <button type="button" class="underline" @click="router.push('/courses?create=1')">课程</button>
                        新建课程。
                    </p>
                </div>

                <div class="option-block">
                    <label class="option-label" for="upload-source-type">资料类型</label>
                    <select id="upload-source-type" v-model="sourceType" class="option-select">
                        <option value="AUTO">AI 自动识别</option>
                        <option value="LECTURE">课件</option>
                        <option value="ASSIGNMENT">作业</option>
                        <option value="LAB">实验</option>
                        <option value="REVIEW">复习提纲</option>
                        <option value="SYLLABUS">教学大纲</option>
                        <option value="TEXTBOOK">教材</option>
                    </select>
                </div>

                <div class="option-block">
                    <label class="option-label" for="upload-source-scope">资料来源</label>
                    <select id="upload-source-scope" v-model="sourceScope" class="option-select">
                        <option value="" disabled>选择资料来源（必选）</option>
                        <option value="TEACHER">老师提供</option>
                        <option value="SELF">自己找的</option>
                    </select>
                    <p class="option-help">老师提供的大纲/作业/实验/PPT 会进入自动学习内容；自己找的资料不自动出题。</p>
                </div>

                <div class="option-block">
                    <label class="option-label" for="upload-chapter">归属章节</label>
                    <select
                        id="upload-chapter"
                        v-model.number="chapterId"
                        class="option-select"
                        :disabled="uploading || !chapters.length"
                    >
                        <option :value="null">自动识别章节（推荐）</option>
                        <option v-for="c in chapters" :key="c.id" :value="c.id">{{ c.title }}</option>
                    </select>
                </div>

                <div class="upload-actions">
                    <button
                        type="button"
                        class="secondary-button"
                        :disabled="uploading || !files.length"
                        @click="clearAll"
                    >
                        清空
                    </button>
                    <button
                        type="button"
                        class="primary-button"
                        :disabled="uploading || !uploadCourseId || !readyCount || !sourceScope"
                        @click="startUpload"
                    >
                        {{ uploading ? '上传中…' : `开始上传${readyCount ? `（${readyCount}）` : ''}` }}
                    </button>
                </div>

                <button
                    v-if="uploadCourseId"
                    type="button"
                    class="manage-link"
                    @click="goManage"
                >
                    去课程详情查看资料
                </button>
            </aside>
        </div>
    </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { FileTextIcon, UploadCloudIcon, XIcon } from '@lucide/vue';
import { getChapters, uploadMaterial } from '@/api';
import type { Chapter, Course } from '@/api/types';

const props = defineProps<{
    courses: Course[];
    courseId: number | null;
    coursesLoading?: boolean;
}>();

const emit = defineEmits<{ uploaded: [materialId: number] }>();
const router = useRouter();
const inputEl = ref<HTMLInputElement | null>(null);
const uploadCourseId = ref<number | null>(props.courseId);
const sourceType = ref('AUTO');
const sourceScope = ref('');
const chapterId = ref<number | null>(null);
const chapters = ref<Chapter[]>([]);
const files = ref<UploadFile[]>([]);
const dragging = ref(false);
const uploading = ref(false);

const allowedExtensions = ['pdf', 'ppt', 'pptx', 'doc', 'docx', 'xls', 'xlsx', 'txt', 'md', 'png', 'jpg', 'jpeg', 'zip'];
const accept = allowedExtensions.map((ext) => `.${ext}`).join(',');
const maxSize = 50 * 1024 * 1024;
const maxFiles = 20;

type UploadStatus = 'ready' | 'uploading' | 'done' | 'error';
interface UploadFile {
    id: string;
    file: File;
    status: UploadStatus;
    message?: string;
    materialId?: number;
}

const readyCount = computed(() => files.value.filter((item) => item.status === 'ready' || item.status === 'error').length);
const doneCount = computed(() => files.value.filter((item) => item.status === 'done').length);

const openPicker = () => {
    if (!uploading.value) {
        inputEl.value?.click();
    }
};

const onInputChange = (event: Event) => {
    const input = event.target as HTMLInputElement;
    addFiles(input.files);
    input.value = '';
};

const onDrop = (event: DragEvent) => {
    dragging.value = false;
    addFiles(event.dataTransfer?.files || null);
};

const addFiles = (list: FileList | null) => {
    if (!list) {
        return;
    }
    for (const file of Array.from(list)) {
        if (files.value.length >= maxFiles) {
            ElMessage.warning(`一次最多选择 ${maxFiles} 个文件`);
            break;
        }
        const extension = file.name.split('.').pop()?.toLowerCase() || '';
        if (!allowedExtensions.includes(extension)) {
            ElMessage.error(`${file.name}：不支持的文件类型`);
            continue;
        }
        if (file.size > maxSize) {
            ElMessage.error(`${file.name}：超过 50MB`);
            continue;
        }
        if (files.value.some((item) => item.file.name === file.name && item.file.size === file.size)) {
            continue;
        }
        files.value.push({
            id: `${Date.now()}-${Math.random().toString(36).slice(2)}`,
            file,
            status: 'ready'
        });
    }
};

const removeFile = (id: string) => {
    files.value = files.value.filter((item) => item.id !== id);
};

const clearAll = () => {
    if (uploading.value) {
        return;
    }
    files.value = [];
};

const startUpload = async () => {
    if (!uploadCourseId.value || uploading.value) {
        return;
    }
    if (!sourceScope.value) {
        ElMessage.warning('先选择资料来源：老师提供 / 自己找的');
        return;
    }
    const pending = files.value.filter((item) => item.status === 'ready' || item.status === 'error');
    if (!pending.length) {
        ElMessage.warning('请先选择文件');
        return;
    }
    uploading.value = true;
    for (const item of pending) {
        item.status = 'uploading';
        item.message = '';
        try {
            const form = new FormData();
            form.append('courseId', String(uploadCourseId.value));
            form.append('sourceScope', sourceScope.value);
            if (chapterId.value) {
                form.append('chapterId', String(chapterId.value));
            }
            if (sourceType.value && sourceType.value !== 'AUTO') {
                form.append('sourceType', sourceType.value);
            }
            form.append('file', item.file);
            const materialId = await uploadMaterial(form);
            item.materialId = materialId;
            item.status = 'done';
            emit('uploaded', materialId);
        } catch (error: any) {
            item.status = 'error';
            item.message = error?.message || '上传失败';
            ElMessage.error(`${item.file.name}：${item.message}`);
        }
    }
    uploading.value = false;
    const failed = files.value.filter((item) => item.status === 'error').length;
    if (!failed) {
        ElMessage.success('上传完成，正在后台解析并自动识别类型与章节');
    }
};

const loadChapters = async () => {
    chapterId.value = null;
    chapters.value = [];
    if (!uploadCourseId.value) {
        return;
    }
    try {
        chapters.value = await getChapters(uploadCourseId.value);
    } catch {
        chapters.value = [];
    }
};

const goManage = () => {
    if (!uploadCourseId.value) {
        return;
    }
    router.push({ path: '/chapters', query: { courseId: String(uploadCourseId.value) } });
};

const formatSize = (size: number) => {
    if (size < 1024 * 1024) {
        return `${Math.max(1, Math.round(size / 1024))} KB`;
    }
    return `${(size / 1024 / 1024).toFixed(1)} MB`;
};

watch(() => props.courseId, (value) => {
    if (!uploading.value) {
        uploadCourseId.value = value;
    }
}, { immediate: true });

watch(() => props.courses, (list) => {
    if (!uploadCourseId.value && list.length) {
        uploadCourseId.value = list[0].id;
    }
}, { immediate: true });

watch(uploadCourseId, loadChapters, { immediate: true });
</script>

<style scoped>
.upload-panel {
    display: flex;
    min-width: 0;
    flex-direction: column;
    border: 1px solid var(--color-line);
    border-radius: 14px;
    background: var(--color-surface);
    padding: 20px;
}
.upload-head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 16px;
    padding-bottom: 14px;
    border-bottom: 1px solid var(--color-line-soft);
}
.upload-title {
    color: var(--color-ink-strong);
    font-size: 16px;
    font-weight: 600;
    letter-spacing: -0.01em;
}
.upload-subtitle {
    margin-top: 3px;
    color: var(--color-ink-muted);
    font-size: 11px;
}
.upload-count {
    color: var(--color-ink-muted);
    font-size: 11px;
}
.upload-body {
    display: grid;
    flex: 1;
    gap: 22px;
    padding-top: 18px;
}
.dropzone {
    position: relative;
    display: flex;
    min-width: 0;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    border: 1.5px dashed color-mix(in srgb, var(--color-brand) 34%, var(--color-line));
    border-radius: 14px;
    background: color-mix(in srgb, var(--color-brand) 4%, var(--color-surface));
    padding: 24px;
    outline: none;
    transition: background 0.15s, border-color 0.15s;
}
.dropzone:hover,
.dropzone:focus-visible,
.dropzone.is-dragging {
    border-color: var(--color-brand);
    background: color-mix(in srgb, var(--color-brand) 8%, var(--color-surface));
}
.dropzone-icon {
    display: grid;
    width: 58px;
    height: 58px;
    place-items: center;
    border-radius: 16px;
    background: var(--color-surface);
    color: var(--color-brand);
    box-shadow: var(--paper-shadow);
}
.dropzone-title {
    margin-top: 14px;
    color: var(--color-ink-strong);
    font-size: 15px;
    font-weight: 600;
}
.dropzone-help {
    max-width: 420px;
    margin-top: 5px;
    color: var(--color-ink-muted);
    font-size: 11px;
    line-height: 1.7;
    text-align: center;
}
.choose-button {
    margin-top: 14px;
    height: 32px;
    padding: 0 14px;
    border: 1px solid color-mix(in srgb, var(--color-brand) 40%, var(--color-line));
    border-radius: 7px;
    background: var(--color-surface);
    color: var(--color-brand);
    font-size: 11px;
    font-weight: 600;
}
.choose-button:hover {
    background: var(--color-brand-soft);
}
.file-list {
    width: 100%;
    max-height: 184px;
    margin-top: 18px;
    overflow-y: auto;
    border-top: 1px solid var(--color-line-soft);
    padding-top: 10px;
}
.file-row {
    display: flex;
    align-items: center;
    gap: 9px;
    border-radius: 7px;
    padding: 7px 8px;
}
.file-row:hover {
    background: rgb(255 255 255 / 0.7);
}
.file-state {
    display: grid;
    width: 28px;
    height: 28px;
    flex: none;
    place-items: center;
    border-radius: 7px;
    background: var(--color-surface-2);
    color: var(--color-ink-muted);
}
.file-state.is-done {
    background: #e8f5f0;
    color: #3f9a83;
}
.file-state.is-error {
    background: var(--color-danger-soft);
    color: var(--color-danger);
}
.file-name {
    overflow: hidden;
    color: var(--color-ink);
    font-size: 11px;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.file-meta {
    margin-top: 1px;
    color: var(--color-ink-subtle);
    font-size: 12px;
}
.file-remove {
    display: grid;
    width: 24px;
    height: 24px;
    flex: none;
    place-items: center;
    border-radius: 5px;
    color: var(--color-ink-subtle);
}
.file-remove:hover {
    background: var(--color-danger-soft);
    color: var(--color-danger);
}
.file-remove:disabled {
    opacity: 0.35;
}
.upload-options {
    display: grid;
    gap: 14px;
}
.option-block {
    display: flex;
    flex-direction: column;
    gap: 6px;
}
.option-label {
    color: var(--color-ink-muted);
    font-size: 10px;
    font-weight: 600;
    letter-spacing: 0.02em;
}
.option-select {
    width: 100%;
    height: 36px;
    border: 1px solid var(--color-line);
    border-radius: 7px;
    background: var(--color-surface);
    padding: 0 10px;
    color: var(--color-ink);
    font-size: 12px;
    outline: none;
}
.option-select:focus {
    border-color: var(--color-brand);
}
.option-help {
    font-size: 10px;
    line-height: 1.5;
}
.upload-actions {
    display: flex;
    gap: 8px;
    margin-top: auto;
}
.secondary-button,
.primary-button {
    height: 38px;
    border-radius: 8px;
    font-size: 12px;
    font-weight: 600;
}
.secondary-button {
    flex: 0 0 84px;
    border: 1px solid var(--color-line);
    color: var(--color-ink-muted);
}
.secondary-button:hover {
    background: var(--color-surface-2);
}
.primary-button {
    flex: 1;
    background: var(--color-brand);
    color: #fff;
}
.primary-button:hover {
    opacity: 0.9;
}
.secondary-button:disabled,
.primary-button:disabled {
    cursor: not-allowed;
    opacity: 0.45;
}
.manage-link {
    align-self: center;
    color: var(--color-ink-muted);
    font-size: 10px;
    text-decoration: underline;
    text-underline-offset: 2px;
}
.manage-link:hover {
    color: var(--color-brand);
}
</style>
