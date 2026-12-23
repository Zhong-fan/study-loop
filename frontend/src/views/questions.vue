<template>
    <div class="w-full">
        <LoadError v-if="loadError" :message="loadError" @retry="load" />

        <header class="mb-5 flex flex-wrap items-end justify-between gap-4">
            <div>
                <h1 class="text-3xl font-semibold tracking-tight text-ink-strong">题库</h1>
                <p class="mt-2 text-sm text-ink-muted">
                    共 {{ total }} 题 · 当前：{{ activeFilterText }} · 点击题目开始练习
                </p>
            </div>
            <div class="flex flex-wrap items-center gap-2">
                <template v-if="isAdmin">
                    <el-button size="large" @click="openImport">导入</el-button>
                    <el-button size="large" @click="exportAll">导出</el-button>
                    <el-button size="large" type="primary" @click="openCreate()">新建题目</el-button>
                </template>
                <el-button v-if="scope === 'wrong'" size="large" @click="startWrongPractice">重练错题</el-button>
                <el-button v-if="scope === 'wrong'" size="large" @click="exportWrong">导出错题</el-button>
            </div>
        </header>

        <div class="scope-tabs" role="tablist" aria-label="题目范围">
            <button type="button" role="tab" :aria-selected="scope === 'all'" :class="{ active: scope === 'all' }" @click="setScope('all')">
                全部题目
            </button>
            <button type="button" role="tab" :aria-selected="scope === 'wrong'" :class="{ active: scope === 'wrong' }" @click="setScope('wrong')">
                错题
            </button>
        </div>

        <section class="course-filter" :class="{ 'with-knowledge': filter.courseId }" aria-label="题库筛选">
            <aside v-if="filter.courseId" class="knowledge-tree" aria-label="知识点">
                <p class="knowledge-tree-title">知识点</p>
                <button type="button" :class="{ active: selectedKnowledge === null }" @click="selectKnowledge(null)">
                    全部知识点
                </button>
                <button
                    v-for="k in filterKnowledges"
                    :key="k.id"
                    type="button"
                    :class="{ active: selectedKnowledge === k.id }"
                    @click="selectKnowledge(k.id)"
                >{{ k.name }}</button>
                <p v-if="!filterKnowledges.length" class="knowledge-tree-empty">暂无知识点</p>
            </aside>

            <div class="filter-main">
            <div class="course-chips">
                <button type="button" class="filter-chip" :class="{ active: filter.courseId === null }" @click="selectCourse(null)">
                    全部课程
                </button>
                <button
                    v-for="c in courses"
                    :key="c.id"
                    type="button"
                    class="filter-chip"
                    :class="{ active: filter.courseId === c.id }"
                    @click="selectCourse(c.id)"
                >{{ c.name }}</button>
            </div>

            <div class="type-row">
                <span class="type-label">题型</span>
                <button type="button" class="type-chip" :class="{ active: filter.type === null }" @click="selectType(null)">全部</button>
                <button
                    v-for="t in types"
                    :key="t.value"
                    type="button"
                    class="type-chip"
                    :class="{ active: filter.type === t.value }"
                    @click="selectType(t.value)"
                >{{ t.label }}</button>
            </div>

            <div class="type-row">
                <span class="type-label">状态</span>
                <button type="button" class="type-chip" :class="{ active: filter.reviewStatus === null }" @click="selectReview(null)">全部</button>
                <button type="button" class="type-chip" :class="{ active: filter.reviewStatus === 'ACCEPTED' }" @click="selectReview('ACCEPTED')">可用</button>
                <button type="button" class="type-chip" :class="{ active: filter.reviewStatus === 'PENDING' }" @click="selectReview('PENDING')">待审</button>
                <button type="button" class="type-chip" :class="{ active: filter.reviewStatus === 'REJECTED' }" @click="selectReview('REJECTED')">已拒绝</button>
            </div>

            <div v-if="filter.courseId && filterKnowledges.length" class="type-row">
                <span class="type-label">知识点</span>
                <div class="knowledge-chip-list" :class="{ expanded: knowledgeExpanded }">
                    <button type="button" class="type-chip" :class="{ active: selectedKnowledge === null }" @click="selectKnowledge(null)">全部</button>
                    <button
                        v-for="k in visibleKnowledges"
                        :key="k.id"
                        type="button"
                        class="type-chip"
                        :class="{ active: selectedKnowledge === k.id }"
                        @click="selectKnowledge(k.id)"
                    >{{ k.name }}</button>
                </div>
                <button
                    v-if="filterKnowledges.length > KNOWLEDGE_PREVIEW_LIMIT"
                    type="button"
                    class="type-chip knowledge-toggle"
                    :aria-expanded="knowledgeExpanded"
                    @click="knowledgeExpanded = !knowledgeExpanded"
                >{{ knowledgeExpanded ? '收起' : `展开全部（${filterKnowledges.length}）` }}</button>
            </div>
            </div>
        </section>

        <div class="overflow-hidden rounded-2xl border border-line bg-surface">
            <div class="overflow-x-auto">
                <table class="library-table w-full table-fixed text-base">
                    <thead class="bg-surface-2 text-sm text-ink-muted">
                        <tr>
                            <th class="px-6 py-5 text-left align-top font-medium">题目</th>
                            <th class="w-56 px-5 py-5 text-left align-top font-medium">课程</th>
                            <th class="w-56 px-6 py-5 text-right align-top font-medium">操作</th>
                        </tr>
                    </thead>
                    <transition-group name="row-move" tag="tbody">
                        <tr v-if="loading" key="loading">
                            <td colspan="3" class="px-6 py-16 text-center text-base text-ink-muted">题目加载中…</td>
                        </tr>
                        <tr
                            v-for="row in visibleRows"
                            :key="row.id"
                            class="question-row border-t border-line-soft transition-colors hover:bg-surface-2/50"
                            role="link"
                            tabindex="0"
                            title="点击开始练习"
                            @click="startPractice(row)"
                            @keydown.enter="startPractice(row)"
                            @keydown.space.prevent="startPractice(row)"
                        >
                            <td class="px-6 py-6">
                                <p class="question-stem-text" :title="row.stem">{{ shortStem(row.stem) }}</p>
                                <div class="question-meta-line">
                                    <span class="meta-type">{{ typeText(row.type) }}</span>
                                    <span v-if="isAdmin && row.chainName" class="meta-type" style="background: #eef6ff">知识串：{{ row.chainName }}</span>
                                    <span class="review-tag" :class="reviewClass(row.reviewStatus)">{{ reviewText(row.reviewStatus) }}</span>
                                    <span class="mastery-tag" :class="masteryStatus(row).cls">{{ masteryStatus(row).label }}</span>
                                    <span>难度 {{ row.difficulty ?? '—' }}</span>
                                    <span>{{ row.createdAt }}</span>
                                                                        <SourceTag :type="row.sourceExamItemId ? 'EXAM' : row.materialId ? 'PPT' : 'MANUAL'" />
                                </div>
                            </td>
                            <td class="px-5 py-6 align-top text-base text-ink">{{ courseName(row.courseId) }}</td>
                            <td class="px-6 py-6 text-right align-top">
                                <div class="flex flex-wrap justify-end gap-2">
                                    <template v-if="isAdmin">
                                        <button v-if="row.reviewStatus !== 'ACCEPTED'" type="button" class="action-button" @click.stop="setReview(row, 'ACCEPTED')">通过</button>
                                        <button v-if="row.reviewStatus !== 'REJECTED'" type="button" class="action-button" @click.stop="setReview(row, 'REJECTED')">拒绝</button>
                                        <button type="button" class="action-button" @click.stop="openEdit(row)">编辑</button>
                                        <button type="button" class="action-button action-delete" @click.stop="remove(row)">删除</button>
                                    </template>
                                </div>
                            </td>
                        </tr>
                        <tr v-if="!loading && !visibleRows.length" key="empty">
                            <td colspan="3" class="px-4 py-20 text-center text-base text-ink-muted">
                                <p>题目还是空的</p>
                                <div class="mt-4 flex justify-center gap-3">
                                    <button v-if="isAdmin" type="button" class="rounded-md bg-brand px-4 py-2 text-sm text-white" @click="openCreate()">新建题目</button>
                                    <button type="button" class="rounded-md border border-line px-4 py-2 text-sm text-ink" @click="router.push('/ai')">用 AI 出题</button>
                                </div>
                            </td>
                        </tr>
                    </transition-group>
                </table>
            </div>
            <div class="flex items-center justify-between border-t border-line px-5 py-4 text-sm text-ink-muted">
                <span>共 {{ total }} 题</span>
                <div class="flex items-center gap-2">
                    <button
                        type="button"
                        class="rounded-md border border-line px-4 py-2 disabled:opacity-40"
                        :disabled="page <= 1"
                        @click="onPageChange(page - 1)"
                    >
                        上一页
                    </button>
                    <span>{{ page }}</span>
                    <button
                        type="button"
                        class="rounded-md border border-line px-4 py-2 disabled:opacity-40"
                        :disabled="page * size >= total"
                        @click="onPageChange(page + 1)"
                    >
                        下一页
                    </button>
                </div>
            </div>
        </div>


        <el-dialog v-model="formVisible" :title="form.id ? '编辑题目' : '新建题目'" width="760px">
            <el-form :model="form" label-width="80px">
                <el-form-item label="课程" required>
                    <el-select
                        v-model="form.courseId"
                        placeholder="选择课程"
                        style="width: 100%"
                        :disabled="!!form.id"
                        @change="onCourseChange"
                    >
                        <el-option v-for="c in courses" :key="c.id" :label="c.name" :value="c.id" />
                    </el-select>
                    <div v-if="form.id" class="hint">题目已生成复习卡，不允许换课程</div>
                </el-form-item>

                <el-form-item label="章节">
                    <el-select v-model="form.chapterId" placeholder="可不选" clearable style="width: 100%" @change="loadKnowledges">
                        <el-option v-for="ch in chapters" :key="ch.id" :label="ch.title" :value="ch.id" />
                    </el-select>
                </el-form-item>

                <el-form-item label="知识点">
                    <el-select
                        v-model="form.knowledgeId"
                        placeholder="先选章节"
                        clearable
                        :disabled="!form.chapterId"
                        style="width: 100%"
                    >
                        <el-option v-for="k in knowledges" :key="k.id" :label="k.name" :value="k.id" />
                    </el-select>
                </el-form-item>

                <el-form-item label="题型" required>
                    <el-select v-model="form.type" style="width: 100%">
                        <el-option v-for="t in types" :key="t.value" :label="t.label" :value="t.value" />
                    </el-select>
                </el-form-item>

                <el-form-item label="题干" required>
                    <el-input v-model="form.stem" type="textarea" :rows="3" />
                </el-form-item>

                <el-alert
                    v-if="form.materialId"
                    class="source-tip"
                    type="info"
                    :closable="false"
                    :title="`来源：资料第 ${form.pageNo} 页`"
                >
                    <div class="quote">{{ form.quote }}</div>
                </el-alert>

                <template v-if="form.type === 'SINGLE' || form.type === 'MULTIPLE'">
                    <el-form-item label="选项">
                        <el-input
                            v-model="form.optionsText"
                            type="textarea"
                            :rows="4"
                            placeholder="每行一个选项，不需要写 A. B. 前缀"
                        />
                    </el-form-item>
                </template>

                <el-form-item label="答案" required>
                    <el-input
                        v-model="form.answerText"
                        :placeholder="answerPlaceholder"
                    />
                    <div class="hint">{{ answerHint }}</div>
                </el-form-item>

                <el-form-item label="解析">
                    <el-input v-model="form.analysis" type="textarea" :rows="2" />
                </el-form-item>

                <el-form-item label="难度">
                    <el-rate v-model="form.difficulty" :max="5" />
                </el-form-item>
            </el-form>

            <template #footer>
                <el-button @click="formVisible = false">取消</el-button>
                <el-button type="primary" :loading="saving" @click="save">保存</el-button>
            </template>
        </el-dialog>

        <el-dialog v-model="importVisible" title="导入题目" width="620px">
            <el-form label-width="90px">
                <el-form-item label="课程">
                    <el-select v-model="importCourseId" placeholder="选择课程" style="width: 100%">
                        <el-option v-for="c in courses" :key="c.id" :label="c.name" :value="c.id" />
                    </el-select>
                </el-form-item>
                <el-form-item label="Excel">
                    <input class="import-file" type="file" accept=".xlsx,.xls" @change="onImportFile" />
                    <div class="hint">支持 .xlsx / .xls，单次最多 2000 行</div>
                </el-form-item>
                <el-form-item label="错误处理">
                    <div class="error-mode">
                        <el-checkbox v-model="skipInvalid">跳过错误行，只导入正确的行</el-checkbox>
                        <div class="hint">默认整批导入：任何一行有错，整批都不写入</div>
                    </div>
                </el-form-item>
            </el-form>

            <el-alert
                v-if="importResult"
                :type="importResult.aborted ? 'error' : importResult.failed ? 'warning' : 'success'"
                :closable="false"
                :title="importSummary"
            />
            <el-table
                v-if="importResult?.errors?.length"
                :data="importResult.errors"
                size="small"
                max-height="240"
                class="import-errors"
            >
                <el-table-column prop="row" label="行" width="60" />
                <el-table-column prop="stem" label="题干" show-overflow-tooltip />
                <el-table-column prop="message" label="原因" width="220" show-overflow-tooltip />
            </el-table>

            <template #footer>
                <el-button @click="downloadTemplate">下载模板</el-button>
                <el-button @click="importVisible = false">关闭</el-button>
                <el-button type="primary" :loading="importing" :disabled="!importFile" @click="doImport">
                    开始导入
                </el-button>
            </template>
        </el-dialog>
    </div>
</template>

<script setup lang="ts">
import LoadError from '@/components/load-error.vue';
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { downloadFile } from '@/utils/request';
import { createQuestion, deleteQuestion, downloadQuestionTemplate, exportQuestions, exportWrongQuestions, getChapters, getCourses, getKnowledgeByChapter, getKnowledgeByCourse, getMastery, getExams, getPredict, getQuestion, getQuestions, getWrongBookPage, generateQuestions, importQuestions, reviewQuestion, updateQuestion } from '@/api';

const route = useRoute();
const router = useRouter();

const types = [
    { value: 'SINGLE', label: '单选' },
    { value: 'MULTIPLE', label: '多选' },
    { value: 'JUDGE', label: '判断' },
    { value: 'BLANK', label: '填空' },
    { value: 'SUBJECTIVE', label: '主观' },
    { value: 'CODE', label: '代码' },
    { value: 'COMPOSITE', label: '综合' },
    { value: 'IMAGE', label: '图片' }
];

const loading = ref(false);
const loadError = ref('');
const generating = ref(false);
const saving = ref(false);
const rows = ref<any[]>([]);
const mastery = ref<any[]>([]);
const courses = ref<any[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(10);

const initialCourseId = Number(route.query.courseId || 0) || null;
const initialKnowledgeId = Number(route.query.knowledgeId || 0) || null;
const initialType = route.query.type ? String(route.query.type) : null;
const initialReviewStatus = route.query.reviewStatus ? String(route.query.reviewStatus) : null;
const filter = reactive<any>({ courseId: initialCourseId, type: initialType, reviewStatus: initialReviewStatus });
const scope = ref<'all' | 'wrong'>(route.query.scope === 'wrong' ? 'wrong' : 'all');
const filterKnowledges = ref<any[]>([]);
const selectedKnowledge = ref<number | null>(initialKnowledgeId);
const KNOWLEDGE_PREVIEW_LIMIT = 8;
const knowledgeExpanded = ref(false);
const visibleKnowledges = computed(() => {
    const all = filterKnowledges.value;
    if (knowledgeExpanded.value || all.length <= KNOWLEDGE_PREVIEW_LIMIT) return all;
    const preview = all.slice(0, KNOWLEDGE_PREVIEW_LIMIT);
    if (selectedKnowledge.value && !preview.some((k: any) => k.id === selectedKnowledge.value)) {
        const current = all.find((k: any) => k.id === selectedKnowledge.value);
        if (current) preview.push(current);
    }
    return preview;
});
const isAdmin = computed(() => {
    try {
        return JSON.parse(localStorage.getItem('user') || '{}').role === 'ADMIN';
    } catch {
        return false;
    }
});

const masteryMap = computed(() => new Map(mastery.value.map((item: any) => [item.knowledgeId, item])));

const masteryStatus = (row: any) => {
    const record = masteryMap.value.get(row.knowledgeId);
    if (!record || !record.totalCount) {
        return { label: '没做', cls: 'is-new' };
    }
    if (record.totalCount >= 2 && (record.accuracy || 0) >= 0.8) {
        return { label: '熟悉', cls: 'is-known' };
    }
    return { label: '生疏', cls: 'is-shaky' };
};

const activeFilterText = computed(() => {
    const course = courses.value.find((c: any) => c.id === filter.courseId)?.name;
    const type = types.find((t: any) => t.value === filter.type)?.label;
    const knowledge = selectedKnowledge.value
        ? (filterKnowledges.value.find((k: any) => k.id === selectedKnowledge.value)?.name || `知识点 #${selectedKnowledge.value}`)
        : null;
    return [scope.value === 'wrong' ? '错题' : '', course, knowledge, type].filter(Boolean).join(' · ') || '全部题目';
});

// 两个范围都由后端按 knowledgeId 过滤，避免只过滤当前页或漏掉链题的次级知识点
const visibleRows = computed(() => rows.value);

const courseName = (id: number) => {
    const course = courses.value.find((c: any) => c.id === id);
    return course?.shortName || course?.name || `课程 #${id}`;
};

const shortStem = (stem: string) => {
    const text = String(stem || '').replace(/\s+/g, ' ').trim();
    return text.length > 90 ? `${text.slice(0, 90)}…` : text;
};

const syncQuestionQuery = async () => {
    const query: Record<string, any> = { ...route.query };
    for (const key of ['scope', 'courseId', 'knowledgeId', 'type', 'reviewStatus']) {
        delete query[key];
    }
    if (scope.value === 'wrong') query.scope = 'wrong';
    if (filter.courseId) query.courseId = String(filter.courseId);
    if (selectedKnowledge.value) query.knowledgeId = String(selectedKnowledge.value);
    if (filter.type) query.type = filter.type;
    if (filter.reviewStatus) query.reviewStatus = filter.reviewStatus;
    await router.replace({ query });
};

const setScope = async (next: 'all' | 'wrong') => {
    scope.value = next;
    page.value = 1;
    await syncQuestionQuery();
    await load();
};

const selectCourse = async (courseId: number | null) => {
    filter.courseId = courseId;
    selectedKnowledge.value = null;
    knowledgeExpanded.value = false;
    filterKnowledges.value = courseId ? await getKnowledgeByCourse(courseId).catch(() => []) : [];
    page.value = 1;
    await syncQuestionQuery();
    await load();
};

const selectType = async (type: string | null) => {
    filter.type = type;
    page.value = 1;
    await syncQuestionQuery();
    await load();
};

const selectKnowledge = async (id: number | null) => {
    selectedKnowledge.value = id;
    page.value = 1;
    await syncQuestionQuery();
    await load();
};

const startWrongPractice = () => {
    const query: Record<string, string> = { mode: 'wrong' };
    if (filter.courseId) query.courseId = String(filter.courseId);
    if (filter.type) query.type = String(filter.type);
    if (selectedKnowledge.value) query.knowledgeId = String(selectedKnowledge.value);
    router.push({ path: '/practice', query });
};

const selectReview = async (status: string | null) => {
    filter.reviewStatus = status;
    page.value = 1;
    await syncQuestionQuery();
    await load();
};

const reviewText = (status: string | undefined) => {
    if (status === 'REJECTED') return '已拒绝';
    if (status === 'PENDING') return '待审';
    return '可用';
};

const reviewClass = (status: string | undefined) => {
    if (status === 'REJECTED') return 'is-rejected';
    if (status === 'PENDING') return 'is-pending';
    return 'is-accepted';
};

const setReview = async (row: any, status: 'ACCEPTED' | 'REJECTED') => {
    await reviewQuestion(row.id, status);
    ElMessage.success(status === 'ACCEPTED' ? '已通过' : '已拒绝');
    await load();
};

const importVisible = ref(false);
const importCourseId = ref<number | null>(null);
const importFile = ref<File | null>(null);
const importing = ref(false);
const skipInvalid = ref(false);
const importResult = ref<any>(null);

const importSummary = computed(() => {
    if (!importResult.value) return '';
    const r = importResult.value;
    if (r.aborted) return `共 ${r.total} 行，${r.failed} 行有错误，整批未写入`;
    return `共 ${r.total} 行，成功 ${r.success} 行，失败 ${r.failed} 行`;
});

const openImport = () => {
    importResult.value = null;
    importFile.value = null;
    importCourseId.value = filter.courseId || courses.value[0]?.id || null;
    importVisible.value = true;
};

const onImportFile = (event: Event) => {
    const input = event.target as HTMLInputElement;
    importFile.value = input.files?.[0] || null;
};

const doImport = async () => {
    if (!importCourseId.value || !importFile.value) {
        ElMessage.warning('请选择课程和文件');
        return;
    }
    importing.value = true;
    try {
        const form = new FormData();
        form.append('courseId', String(importCourseId.value));
        form.append('skipInvalid', String(skipInvalid.value));
        form.append('file', importFile.value);
        importResult.value = await importQuestions(form);
        if (!importResult.value.aborted) {
            await load();
        }
    } finally {
        importing.value = false;
    }
};

const downloadTemplate = () => downloadQuestionTemplate();

const exportAll = () => exportQuestions({ courseId: filter.courseId, type: filter.type });
const exportWrong = () => exportWrongQuestions({ courseId: filter.courseId || null });
const formVisible = ref(false);
const chapters = ref<any[]>([]);
const knowledges = ref<any[]>([]);
const form = reactive<any>({
    id: null,
    courseId: null,
    chapterId: null,
    type: 'SINGLE',
    stem: '',
    optionsText: '',
    answerText: '',
    analysis: '',
    difficulty: 3,
    materialId: null,
    pageNo: null,
    quote: ''
});

const typeMap: Record<string, string> = {
    SINGLE: '单选',
    MULTIPLE: '多选',
    JUDGE: '判断',
    BLANK: '填空',
    SUBJECTIVE: '主观', CODE: '代码', COMPOSITE: '综合',
    IMAGE: '图片'
};
const typeText = (t: string) => typeMap[t] || t;

const answerPlaceholder = computed(() => {
    if (form.type === 'SINGLE') return '例如：A';
    if (form.type === 'MULTIPLE') return '例如：A,C';
    if (form.type === 'JUDGE') return '正确 或 错误';
    return '可填多个可接受答案，用逗号分隔';
});

const answerHint = computed(() =>
    ['SINGLE', 'MULTIPLE'].includes(form.type) ? '填选项字母，多选用英文逗号分隔' : ''
);

const startPractice = (row: any) => {
    router.push({ path: '/practice', query: { questionId: row.id, from: 'bank' } });
};

const load = async () => {
    loading.value = true;
    loadError.value = '';
    try {
        const masteryRequest = getMastery(filter.courseId || null).catch(() => []);
        if (scope.value === 'wrong') {
            const wrong: any = await getWrongBookPage({
                page: page.value,
                size: size.value,
                courseId: filter.courseId || null,
                knowledgeId: selectedKnowledge.value,
                type: filter.type || null
            });
            rows.value = wrong?.records ?? [];
            total.value = wrong?.total ?? rows.value.length;
        } else {
            const data: any = await getQuestions({
                page: page.value,
                size: size.value,
                courseId: filter.courseId || undefined,
                type: filter.type || undefined,
                reviewStatus: filter.reviewStatus || undefined,
                knowledgeId: selectedKnowledge.value || undefined
            });
            rows.value = data?.records ?? (Array.isArray(data) ? data : []);
            total.value = data?.total ?? rows.value.length;
        }
        mastery.value = await masteryRequest;
    } catch (error: any) {
        loadError.value = error?.message || '题目加载失败';
    } finally {
        loading.value = false;
    }
};

;

const onPageChange = (p: number) => {
    page.value = p;
    load();
};

const loadKnowledges = async () => {
    form.knowledgeId = null;
    knowledges.value = form.chapterId ? await getKnowledgeByChapter(form.chapterId) : [];
};

const openCreate = (courseId?: number) => {
    form.id = null;
    form.courseId = courseId ?? courses.value[0]?.id ?? null;
    form.chapterId = null;
    form.knowledgeId = null;
    knowledges.value = [];
    form.type = 'SINGLE';
    form.stem = '';
    form.optionsText = '';
    form.answerText = '';
    form.analysis = '';
    form.difficulty = 3;
    form.materialId = null;
    form.pageNo = null;
    form.quote = '';
    formVisible.value = true;
    loadChapters();
};

/** 编辑：先拉详情，把选项和答案还原成文本框里的写法 */
const grading = ref(false);

const openEdit = async (row: any) => {
    const detail = await getQuestion(row.id);

    form.id = detail.id;
    form.courseId = detail.courseId;
    form.chapterId = detail.chapterId || null;
    form.knowledgeId = detail.knowledgeId || null;
    form.type = detail.type;
    form.stem = detail.stem;
    form.optionsText = (detail.options || []).join('\n');
    form.answerText = (detail.answer || []).join(',');
    form.analysis = detail.analysis || '';
    form.difficulty = detail.difficulty || 3;
    form.materialId = detail.materialId || null;
    form.pageNo = detail.pageNo || null;
    form.quote = detail.quote || '';

    formVisible.value = true;
    await loadChapters();
};

const loadChapters = async () => {
    if (!form.courseId) {
        chapters.value = [];
        return;
    }
    chapters.value = await getChapters(form.courseId);
};

const onCourseChange = () => {
    form.chapterId = null;
    loadChapters();
};

const save = async () => {
    if (!form.courseId) {
        ElMessage.warning('请选择课程');
        return;
    }
    if (!form.stem.trim()) {
        ElMessage.warning('题干不能为空');
        return;
    }

    // 选项按行拆，答案按逗号拆
    const options = form.optionsText
        .split('\n')
        .map((s: string) => s.trim())
        .filter((s: string) => s);

    let answer = form.answerText
        .split(/[,，\s]+/)
        .map((s: string) => s.trim())
        .filter((s: string) => s);

    if (['SINGLE', 'MULTIPLE'].includes(form.type)) {
        answer = answer.map((a: string) => a.toUpperCase());
    }
    if (answer.length === 0) {
        ElMessage.warning('答案不能为空');
        return;
    }

    saving.value = true;
    try {
        const payload = {
            chapterId: form.chapterId,
        knowledgeId: form.knowledgeId,
            type: form.type,
            stem: form.stem,
            options: ['SINGLE', 'MULTIPLE'].includes(form.type) ? options : [],
            answer,
            analysis: form.analysis,
            difficulty: form.difficulty
        };

        if (form.id) {
            await updateQuestion(form.id, payload);
            ElMessage.success('已保存');
        } else {
            await createQuestion({
                ...payload,
                courseId: form.courseId,
                materialId: form.materialId,
                pageNo: form.pageNo,
                quote: form.quote
            });
            ElMessage.success('已保存，已自动生成复习卡');
        }

        formVisible.value = false;
        load();
    } finally {
        saving.value = false;
    }
};

const remove = async (row: any) => {
    await ElMessageBox.confirm('删除后对应的复习卡也会失效，确定吗？', '提示', { type: 'warning' });
    await deleteQuestion(row.id);
    ElMessage.success('已删除');
    load();
};

const applyRouteQuery = async () => {
    const nextScope = route.query.scope === 'wrong' ? 'wrong' : 'all';
    const nextCourse = Number(route.query.courseId || 0) || null;
    const nextKnowledge = Number(route.query.knowledgeId || 0) || null;
    const nextType = route.query.type ? String(route.query.type) : null;
    const nextReviewStatus = route.query.reviewStatus ? String(route.query.reviewStatus) : null;
    const unchanged = scope.value === nextScope && filter.courseId === nextCourse
        && selectedKnowledge.value === nextKnowledge && filter.type === nextType
        && filter.reviewStatus === nextReviewStatus;
    if (unchanged) return;
    scope.value = nextScope;
    filter.courseId = nextCourse;
    selectedKnowledge.value = nextKnowledge;
    filter.type = nextType;
    filter.reviewStatus = nextReviewStatus;
    filterKnowledges.value = nextCourse ? await getKnowledgeByCourse(nextCourse).catch(() => []) : [];
    knowledgeExpanded.value = false;
    page.value = 1;
    await load();
};

watch(
    () => [route.query.scope, route.query.courseId, route.query.knowledgeId, route.query.type, route.query.reviewStatus],
    () => {
        applyRouteQuery();
    }
);

onMounted(async () => {
    const data: any = await getCourses({ page: 1, size: 100 });
    courses.value = data?.records ?? (Array.isArray(data) ? data : []);
    if (filter.courseId) {
        filterKnowledges.value = await getKnowledgeByCourse(filter.courseId).catch(() => []);
    }

    // 从"划词出题"跳过来时，带着资料、页码和原文
    if (route.query.quote) {
        openCreate(route.query.courseId ? Number(route.query.courseId) : undefined);
        form.stem = String(route.query.quote);
        form.materialId = route.query.materialId ? Number(route.query.materialId) : null;
        form.pageNo = route.query.pageNo ? Number(route.query.pageNo) : null;
        form.quote = String(route.query.quote);
    }

    await load();
});
</script>

<style scoped>
.scope-tabs {
    display: flex;
    gap: 6px;
    margin-bottom: 14px;
}
.scope-tabs button {
    border: 1px solid var(--color-line);
    border-radius: 999px;
    padding: 7px 14px;
    color: var(--color-ink-muted);
    font-size: 13px;
    transition: color 150ms, border-color 150ms, background 150ms;
}
.scope-tabs button.active {
    border-color: var(--color-brand);
    background: var(--color-brand-soft);
    color: var(--color-brand);
    font-weight: 650;
}
.course-filter {
    display: grid;
    grid-template-columns: minmax(0, 1fr);
    gap: 22px;
    margin-bottom: 18px;
    border: 1px solid var(--color-line);
    border-radius: 16px;
    background: var(--color-surface);
    padding: 20px 22px;
}
@media (min-width: 980px) {
    .course-filter.with-knowledge { grid-template-columns: 210px minmax(0, 1fr); }
}
.knowledge-tree {
    max-height: 300px;
    overflow: auto;
    border-right: 1px solid var(--color-line-soft);
    padding-right: 14px;
}
.knowledge-tree-title {
    margin-bottom: 8px;
    color: var(--color-ink-subtle);
    font-size: 11px;
    font-weight: 700;
    letter-spacing: 0.12em;
}
.knowledge-tree button {
    display: block;
    width: 100%;
    overflow: hidden;
    border-radius: 7px;
    padding: 6px 8px;
    color: var(--color-ink-muted);
    font-size: 12px;
    text-align: left;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.knowledge-tree button:hover {
    background: var(--color-surface-2);
    color: var(--color-ink);
}
.knowledge-tree button.active {
    background: var(--color-brand-soft);
    color: var(--color-brand);
    font-weight: 650;
}
.knowledge-tree-empty {
    color: var(--color-ink-subtle);
    font-size: 12px;
}
.filter-main {
    min-width: 0;
}
@media (max-width: 979px) {
    .course-filter {
        grid-template-columns: 1fr;
    }
    .knowledge-tree {
        display: none;
    }
}
.course-chips {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
}
.filter-chip {
    height: 40px;
    border: 1px solid var(--color-line);
    border-radius: 999px;
    background: var(--color-surface);
    padding: 0 16px;
    color: var(--color-ink-muted);
    font-size: 14px;
    font-weight: 500;
    transition: border-color 140ms, background 140ms, color 140ms;
}
.filter-chip:hover {
    border-color: color-mix(in srgb, var(--color-brand) 40%, var(--color-line));
    color: var(--color-ink);
}
.filter-chip.active {
    border-color: var(--color-brand);
    background: var(--color-brand);
    color: #fff;
}
.type-row {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 7px;
    margin-top: 14px;
    border-top: 1px solid var(--color-line-soft);
    padding-top: 14px;
}
.type-label {
    margin-right: 4px;
    color: var(--color-ink-subtle);
    font-size: 12px;
    font-weight: 600;
}
.type-chip {
    height: 30px;
    border-radius: 999px;
    padding: 0 12px;
    color: var(--color-ink-muted);
    font-size: 12px;
}
.type-chip:hover {
    background: var(--color-surface-2);
    color: var(--color-ink);
}
.type-chip.active {
    background: var(--color-brand-soft);
    color: var(--color-ink-blue);
    font-weight: 600;
}
.knowledge-chip-list {
    display: flex;
    flex: 1;
    min-width: 0;
    flex-wrap: wrap;
    align-items: center;
    gap: 7px;
}
.knowledge-chip-list.expanded {
    max-height: 210px;
    overflow-y: auto;
    align-content: flex-start;
    padding-right: 4px;
}
.knowledge-toggle {
    border: 1px dashed var(--color-line);
    background: transparent;
    color: var(--color-brand);
}
.question-row {
    cursor: pointer;
}
.question-row:focus-visible {
    outline: 2px solid var(--color-brand);
    outline-offset: -2px;
}
.question-stem-text {
    display: -webkit-box;
    max-width: 1080px;
    overflow: hidden;
    overflow-wrap: anywhere;
    color: var(--color-ink-strong);
    font-size: 18px;
    font-weight: 500;
    line-height: 1.75;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 3;
}
.question-meta-line {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 10px;
    margin-top: 12px;
    color: var(--color-ink-muted);
    font-size: 14px;
}
.question-meta-line > span {
    white-space: nowrap;
}
.review-tag {
    border-radius: 4px;
    padding: 1px 6px;
    font-size: 11px;
    font-weight: 600;
}
.review-tag.is-accepted {
    background: var(--color-success-soft);
    color: var(--color-success);
}
.review-tag.is-pending {
    background: var(--color-warn-soft);
    color: var(--color-warn);
}
.review-tag.is-rejected {
    background: var(--color-danger-soft);
    color: var(--color-danger);
}
.mastery-tag {
    border-radius: 999px;
    padding: 3px 10px;
    font-size: 13px;
    font-weight: 600;
}
.mastery-tag.is-new {
    background: var(--color-surface-2);
    color: var(--color-ink-muted);
}
.mastery-tag.is-known {
    background: #e8f5f0;
    color: #2e7d68;
}
.mastery-tag.is-shaky {
    background: #fdf3e3;
    color: #9a6700;
}
.meta-type {
    border-radius: 999px;
    background: var(--color-brand-soft);
    padding: 3px 10px;
    color: var(--color-ink-blue);
    font-size: 13px;
    font-weight: 600;
}
.action-button {
    height: 40px;
    white-space: nowrap;
    border: 1px solid var(--color-line);
    border-radius: 9px;
    padding: 0 17px;
    color: var(--color-ink);
    font-size: 14px;
    font-weight: 500;
}
.action-button:hover {
    border-color: var(--color-brand);
    color: var(--color-brand);
}
.action-button.action-delete {
    color: var(--color-danger);
}
.action-button.action-delete:hover {
    border-color: var(--color-danger);
    background: var(--color-danger-soft);
}
.import-file {
    display: block;
    width: 100%;
    padding: 8px 0;
    font-size: 13px;
}
.import-errors {
    margin-top: 12px;
}
.error-mode {
    display: flex;
    flex-direction: column;
    gap: 4px;
}

</style>


