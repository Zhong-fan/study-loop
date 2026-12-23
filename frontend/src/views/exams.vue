<template>
    <div class="w-full">
        <PracticeModeTabs />
        <LoadError v-if="loadError" :message="loadError" @retry="reload" />
        <div class="mb-4 flex flex-wrap items-center gap-2">
            <div class="mr-auto">
                <h1 class="text-2xl font-semibold tracking-tight text-ink-strong">真题与现成题</h1>
                <p class="mt-1 text-xs text-ink-muted">只收录真实来源：老师作业/实验、其他学校期末、竞赛、CET-6、408 等；保留原题，系统不会编造外部题目。</p>
            </div>
            <el-select v-model="courseId" placeholder="选择课程" style="width: 180px" @change="load">
                <el-option v-for="c in courses" :key="c.id" :label="c.name" :value="c.id" />
            </el-select>
            <button
                type="button"
                class="rounded-md bg-brand px-3 py-2 text-sm text-white disabled:opacity-40"
                :disabled="!courseId"
                @click="openCreate"
            >
                新建试卷
            </button>
        </div>

        <div class="overflow-hidden rounded-xl border border-line bg-surface">
            <div class="overflow-x-auto">
                <table class="w-full min-w-[640px] text-sm">
                    <thead class="bg-surface-2 text-xs text-ink-muted">
                        <tr>
                            <th class="px-4 py-2.5 text-left font-medium">试卷</th>
                            <th class="w-32 px-3 py-2.5 text-left font-medium">来源</th>
                            <th class="w-20 px-3 py-2.5 text-left font-medium">年份</th>
                            <th class="w-40 px-3 py-2.5 text-left font-medium">学校</th>
                            <th class="w-20 px-3 py-2.5 text-left font-medium">题目数</th>
                            <th class="w-52 px-3 py-2.5 text-right font-medium">操作</th>
                        </tr>
                    </thead>
                    <tbody>
                        <tr v-for="row in exams" :key="row.id" class="border-t border-line-soft">
                            <td class="px-4 py-3 font-medium text-ink">{{ row.title }}</td>
                            <td class="px-3 py-3 text-xs text-ink-muted">{{ sourceKindLabel(row) }}</td>
                            <td class="px-3 py-3 text-xs text-ink-muted">{{ row.examYear || '—' }}</td>
                            <td class="px-3 py-3 text-xs text-ink-muted">{{ row.school || '—' }}</td>
                            <td class="px-3 py-3 text-xs text-ink-muted">{{ row.itemCount }}</td>
                            <td class="px-3 py-3 text-right">
                                <button type="button" class="mr-2 text-xs text-brand hover:underline" @click="openPaper(row)">整卷</button>
                                <button type="button" class="mr-2 text-xs text-brand hover:underline" @click="openImport(row)">导入题目</button>
                                <button type="button" class="mr-2 text-xs text-ink-muted hover:underline" @click="openDistribution(row)">看分布</button>
                                <button type="button" class="text-xs text-danger hover:underline" @click="remove(row)">删除</button>
                            </td>
                        </tr>
                        <tr v-if="!exams.length">
                            <td colspan="6" class="px-4 py-12 text-center text-sm text-ink-muted">
                                还没有真题，先新建一份试卷
                            </td>
                        </tr>
                    </tbody>
                </table>
            </div>
        </div>


        <!-- 整卷 -->
        <el-drawer v-model="paperVisible" :title="paperTitle + (paperSourceLabel ? `（${paperSourceLabel}）` : '')" size="720px">
            <div class="mb-3 flex items-center justify-between text-xs text-ink-muted">
                <span>共 {{ paperItems.length }} 题</span>
                <button type="button" class="text-brand hover:underline" @click="startExamPaper(paperRow)">生成整卷</button>
                <button type="button" class="text-brand hover:underline" @click="showAnswers = !showAnswers">
                    {{ showAnswers ? '隐藏答案' : '显示答案' }}
                </button>
            </div>
            <div v-if="!paperItems.length" class="py-16 text-center text-sm text-ink-muted">这份试卷还没有题目</div>
            <div v-else class="space-y-5">
                <article v-for="item in paperItems" :key="item.id" class="rounded-lg border border-line p-4">
                    <div class="mb-2 flex flex-wrap items-center gap-2 text-xs text-ink-muted">
                        <span>{{ item.seq }}.</span>
                        <span>{{ item.type }}</span>
                        <span v-if="item.score">{{ item.score }} 分</span>
                        <span v-if="item.pageNo">第 {{ item.pageNo }} 页</span>
                    </div>
                    <p class="whitespace-pre-wrap text-sm leading-relaxed text-ink">{{ item.stem }}</p>
                    <ul v-if="item.options && item.options.length" class="mt-2 space-y-1 text-sm text-ink-muted">
                        <li v-for="(option, index) in item.options" :key="index">
                            {{ String.fromCharCode(65 + index) }}. {{ option }}
                        </li>
                    </ul>
                    <textarea
                        v-model="paperAnswers[item.id]"
                        rows="2"
                        class="mt-2 w-full rounded-md border border-line bg-reader px-3 py-2 text-sm text-ink outline-none focus:border-brand"
                        placeholder="在这里作答"
                    />
                    <p v-if="showAnswers" class="mt-2 rounded-md bg-surface-2 p-2 text-xs text-ink-muted">
                        答案：{{ item.answer || '未提供' }}
                        <span v-if="item.analysis" class="mt-1 block">解析：{{ item.analysis }}</span>
                        <span v-if="item.sourceQuote" class="mt-1 block">原文依据：{{ item.sourceQuote }}</span>
                        <span v-if="item.pageNo" class="mt-1 block">来源第 {{ item.pageNo }} 页</span>
                    </p>
                    <div v-if="showAnswers && ['SHORT','SUBJECTIVE','COMPOSITE'].includes(item.type)" class="mt-2 flex gap-2">
                        <button type="button" class="rounded-md bg-ok-soft px-3 py-1 text-xs text-ok" @click="markSelfReview(item, 2)">答对</button>
                        <button type="button" class="rounded-md bg-danger-soft px-3 py-1 text-xs text-danger" @click="markSelfReview(item, 0)">答错</button>
                        <span v-if="selfReviewed[item.id] !== undefined" class="text-xs text-ink-muted">
                            已记录：{{ selfReviewed[item.id] === 2 ? '答对' : '答错' }}
                        </span>
                    </div>
                </article>
            </div>
        </el-drawer>

        <!-- 新建 -->
        <el-dialog v-model="createVisible" title="新建试卷" width="460">
            <el-form label-width="80px">
                <el-form-item label="名称" required>
                    <el-input v-model="form.title" placeholder="例如：2024 春季期末" />
                </el-form-item>
                <el-form-item label="来源">
                    <el-select v-model="form.sourceKind" style="width: 100%">
                        <el-option v-for="item in sourceKinds" :key="item.value" :label="item.label" :value="item.value" />
                    </el-select>
                </el-form-item>
                <el-form-item label="年份">
                    <el-input-number v-model="form.examYear" :min="2000" :max="2100" />
                </el-form-item>
                <el-form-item label="学校">
                    <el-input v-model="form.school" placeholder="可不填" />
                </el-form-item>
            </el-form>
            <template #footer>
                <el-button @click="createVisible = false">取消</el-button>
                <el-button type="primary" @click="submitCreate">创建</el-button>
            </template>
        </el-dialog>

        <!-- 导入 -->
        <el-dialog v-model="importVisible" title="从资料导入题目" width="520">
            <p class="hint">选择一个已解析的资料，系统会把里面的题目抽出来挂到这张试卷上。</p>
            <el-select v-model="importMaterialId" placeholder="选择资料" style="width: 100%">
                <el-option v-for="m in materials" :key="m.id" :label="m.title" :value="m.id" />
            </el-select>
            <p v-if="importResult" class="hint result">
                导入 {{ importResult.imported }} 题，跳过 {{ importResult.skipped }} 题
            </p>
            <template #footer>
                <el-button @click="importVisible = false">关闭</el-button>
                <el-button type="primary" :loading="importing" :disabled="!importMaterialId" @click="submitImport">
                    开始导入
                </el-button>
            </template>
        </el-dialog>

        <!-- 分布 -->
        <el-dialog v-model="distributionVisible" title="真题知识点分布" width="640">
            <div v-if="distribution" class="summary">
                共 {{ distribution.totalQuestions }} 题，已关联知识点 {{ distribution.linkedQuestions }} 题，总分
                {{ distribution.totalScore }}
            </div>
            <el-table :data="distribution?.items || []" size="small" empty-text="还没有关联到知识点">
                <el-table-column prop="knowledgeName" label="知识点" min-width="200" />
                <el-table-column prop="count" label="出现次数" width="100" />
                <el-table-column prop="score" label="累计分值" width="100" />
            </el-table>
        </el-dialog>
    </div>
</template>

<script setup lang="ts">
import PracticeModeTabs from '@/components/practice-mode-tabs.vue';
import LoadError from '@/components/load-error.vue';
import { onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { useRouter } from 'vue-router';
import { createQuizFromExam, selfReviewExam } from '@/api';
import {
    createExam,
    deleteExam,
    getCourses,
    getExamDistribution,
    getExamItems,
    getExams,
    getMaterials,
    importExam
} from '@/api';

const router = useRouter();
const courses = ref<any[]>([]);
const courseId = ref<number | null>(null);
const exams = ref<any[]>([]);
const loading = ref(false);
const loadError = ref('');

const createVisible = ref(false);
const importVisible = ref(false);
const distributionVisible = ref(false);
const importing = ref(false);
const importResult = ref<any>(null);
const importMaterialId = ref<number | null>(null);
const materials = ref<any[]>([]);
const currentExam = ref<any>(null);
const distribution = ref<any>(null);

const sourceKinds = [
    { value: 'OTHER_SCHOOL_FINAL', label: '其他学校期末' },
    { value: 'COMPETITION', label: '竞赛题' },
    { value: 'CET6', label: 'CET-6' },
    { value: 'POSTGRAD_408', label: '408 / 研究生统考' },
    { value: 'OTHER_EXAM', label: '其他真实考试' }
];
const SOURCE_KIND_LABELS: Record<string, string> = {
    TEACHER_ASSIGNMENT: '老师作业',
    TEACHER_LAB: '老师实验',
    OTHER_SCHOOL_FINAL: '其他学校期末',
    COMPETITION: '竞赛题',
    CET6: 'CET-6',
    POSTGRAD_408: '408 / 研究生统考',
    OTHER_EXAM: '其他真实考试'
};
const form = reactive({ title: '', examYear: new Date().getFullYear(), school: '', sourceKind: 'OTHER_SCHOOL_FINAL' });

const load = async () => {
    if (!courseId.value) {
        exams.value = [];
        return;
    }
    loading.value = true;
    loadError.value = '';
    try {
        exams.value = await getExams(courseId.value);
    } catch (error: any) {
        loadError.value = error?.message || '真题加载失败';
    } finally {
        loading.value = false;
    }
};

const openCreate = () => {
    form.title = '';
    form.examYear = new Date().getFullYear();
    form.school = '';
    form.sourceKind = 'OTHER_SCHOOL_FINAL';
    createVisible.value = true;
};

const submitCreate = async () => {
    if (!form.title.trim()) {
        ElMessage.warning('试卷名称不能为空');
        return;
    }
    await createExam({ courseId: courseId.value, ...form });
    createVisible.value = false;
    ElMessage.success('已创建');
    await load();
};

const openImport = async (row: any) => {
    currentExam.value = row;
    importResult.value = null;
    importMaterialId.value = null;
    materials.value = await getMaterials(courseId.value as number);
    importVisible.value = true;
};

const submitImport = async () => {
    if (!currentExam.value || !importMaterialId.value) {
        return;
    }
    importing.value = true;
    try {
        importResult.value = await importExam(currentExam.value.id, importMaterialId.value);
        ElMessage.success(`导入 ${importResult.value.imported} 题`);
        await load();
    } finally {
        importing.value = false;
    }
};

const sourceKindLabel = (row: any) => {
    if (row?.sourceKind && SOURCE_KIND_LABELS[row.sourceKind]) {
        return SOURCE_KIND_LABELS[row.sourceKind];
    }
    if (/习题|课后|练习|复习题/.test(row?.title || '')) {
        return '课后习题/作业';
    }
    return '其他真实考试';
};

const paperVisible = ref(false);
const paperItems = ref<any[]>([]);
const paperAnswers = reactive<Record<number, string>>({});
const paperTitle = ref('');
const paperRow = ref<any>(null);
const selfReviewed = ref<Record<number, number>>({});
const paperSourceLabel = ref('');
const showAnswers = ref(false);
const markSelfReview = async (item: any, rating: number) => {
    try {
        await selfReviewExam(paperRow.value.id, paperRow.value.courseId || courseId.value, { [item.id]: rating });
        selfReviewed.value[item.id] = rating;
        ElMessage.success(rating === 2 ? '已记为答对' : '已记为答错，进入错题本');
    } catch (error: any) {
        ElMessage.error(error?.message || '自评记录失败');
    }
};

const startExamPaper = async (row: any) => {
    try {
        const result = await createQuizFromExam(row.id, row.courseId || courseId.value, `${row.title}·整卷`);
        if (result.mode === 'QUIZ' && result.quizId) {
            router.push({ path: '/quiz', query: { id: result.quizId } });
        } else {
            router.push({ path: `/exam-self-review/${row.id}`, query: { courseId: row.courseId || courseId.value, title: row.title } });
        }
    } catch (error: any) {
        ElMessage.error(error?.message || '这份真题没有可自动判分的客观题');
    }
};

const openPaper = async (row: any) => {
    paperRow.value = row;
    paperTitle.value = row.title;
    paperSourceLabel.value = sourceKindLabel(row);
    paperItems.value = await getExamItems(row.id);
    for (const key of Object.keys(paperAnswers)) delete paperAnswers[Number(key)];
    showAnswers.value = false;
    selfReviewed.value = {};
    paperVisible.value = true;
};

const openDistribution = async (row: any) => {
    distribution.value = await getExamDistribution(row.id);
    distributionVisible.value = true;
};

const remove = async (row: any) => {
    await ElMessageBox.confirm(`确定删除「${row.title}」？题目也会一起删掉。`, '删除试卷', { type: 'warning' });
    await deleteExam(row.id);
    ElMessage.success('已删除');
    await load();
};

const reload = async () => {
    loadError.value = '';
    try {
        const data = await getCourses({ page: 1, size: 50 });
        courses.value = data.records || [];
        courseId.value = courses.value[0]?.id ?? null;
        await load();
    } catch (error: any) {
        loadError.value = error?.message || '课程或真题加载失败';
    }
};

onMounted(reload);
</script>

<style scoped>
.block {
    margin-bottom: var(--sl-s4);
}
.card-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: var(--sl-s3);
}
.card-header .hint {
    margin-left: var(--sl-s2);
    color: var(--sl-muted);
    font-size: var(--sl-fs-xs);
}
.actions {
    display: flex;
    gap: var(--sl-s2);
}
.hint {
    color: var(--sl-muted);
    font-size: var(--sl-fs-sm);
    line-height: 1.7;
}
.result {
    color: var(--sl-success);
    margin-top: var(--sl-s2);
}
.summary {
    margin-bottom: var(--sl-s3);
    color: var(--sl-text);
}
</style>

