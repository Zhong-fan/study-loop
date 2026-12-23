<template>
    <div class="course-library w-full">
        <LoadError v-if="loadError" :message="loadError" @retry="load" />
        <div class="library-tools mb-4 flex flex-wrap items-center gap-2">
            <h1 class="mr-auto text-2xl font-semibold tracking-tight text-ink-strong">课程</h1>
            <input
                v-model="keyword"
                placeholder="搜索课程名称" aria-label="搜索课程名称"
                class="h-9 w-52 rounded-md border border-line bg-reader px-3 text-sm outline-none focus:border-brand"
                @keyup.enter="onPageChange(1)"
            />
            <button type="button" class="rounded-md border border-line px-3 py-2 text-sm hover:bg-surface-2" @click="onPageChange(1)">
                查询
            </button>
            <button type="button" class="rounded-md bg-brand px-3 py-2 text-sm text-white hover:opacity-90" @click="openCreate">
                新建课程
            </button>
        </div>

        <div class="overflow-hidden rounded-xl border border-line bg-surface">
            <div class="overflow-x-auto">
                <table class="library-table w-full text-base">
                    <thead class="bg-surface-2 text-xs text-ink-muted">
                        <tr>
                            <th class="w-52 px-4 py-2.5 text-left font-medium">课程</th>
                            <th class="px-3 py-2.5 text-left font-medium">简介</th>
                            <th class="w-40 px-3 py-2.5 text-left font-medium">创建时间</th>
                            <th class="w-44 px-3 py-2.5 text-right font-medium">操作</th>
                        </tr>
                    </thead>
                    <tbody>
                        <tr v-for="row in courses" :key="row.id" class="border-t border-line-soft">
                            <td class="px-4 py-3">
                                <div class="flex items-center gap-2">
                                    <span class="font-medium text-ink">{{ row.name }}</span>
                                    <SourceTag v-if="isImported(row)" type="PPT" />
                                </div>
                            </td>
                            <td :title="row.description" class="max-w-[320px] truncate px-3 py-3 text-ink-muted">{{ row.description || '—' }}</td>
                            <td class="px-3 py-3 text-xs text-ink-muted">{{ row.createdAt }}</td>
                            <td class="px-3 py-3 text-right">
                                <button type="button" class="mr-2 text-xs text-brand hover:underline" @click="router.push({ path: '/chapters', query: { courseId: String(row.id) } })">
                                    章节与资料
                                </button>
                                <button type="button" class="mr-2 text-xs text-ink-muted hover:underline" @click="openEdit(row)">编辑</button>
                                <button type="button" class="text-xs text-danger hover:underline" @click="remove(row)">删除</button>
                            </td>
                        </tr>
                        <tr v-if="!courses.length && !loading && !loadError">
                            <td colspan="4" class="px-4 py-12 text-center text-sm text-ink-muted">
                                <BookOpenIcon class="empty-book" aria-hidden="true" />
                                <p class="empty-title">{{ keyword ? '没有匹配的课程' : '还没有课程' }}</p>
                                <p class="mt-1 text-xs">{{ keyword ? '试试其他课程名称' : '新建第一门课程，就可以上传讲义和课件。' }}</p>
                                <button type="button" class="mt-3 rounded-md bg-brand px-3 py-1.5 text-xs text-white" @click="openCreate">
                                    新建课程
                                </button>
                            </td>
                        </tr>
                    </tbody>
                </table>
            </div>
            <div class="flex items-center justify-between border-t border-line px-4 py-3 text-xs text-ink-muted">
                <span>共 {{ total }} 门</span>
                <div class="flex items-center gap-2">
                    <button
                        type="button"
                        class="rounded-md border border-line px-2.5 py-1 disabled:opacity-40"
                        :disabled="page <= 1"
                        @click="onPageChange(page - 1)"
                    >
                        上一页
                    </button>
                    <span>{{ page }}</span>
                    <button
                        type="button"
                        class="rounded-md border border-line px-2.5 py-1 disabled:opacity-40"
                        :disabled="page * size >= total"
                        @click="onPageChange(page + 1)"
                    >
                        下一页
                    </button>
                </div>
            </div>
        </div>


        <!-- 新建 / 编辑课程 -->
        <el-dialog v-model="formVisible" :title="form.id ? '编辑课程' : '新建课程'" width="480px">
            <el-form :model="form" label-width="70px">
                <el-form-item label="名称" required>
                    <el-input v-model="form.name" maxlength="50" placeholder="例如：软件质量保证与测试" />
                </el-form-item>
                <el-form-item label="简介">
                    <el-input v-model="form.description" type="textarea" maxlength="200" />
                </el-form-item>
            </el-form>
            <template #footer>
                <el-button @click="formVisible = false">取消</el-button>
                <el-button type="primary" :loading="saving" @click="save">保存</el-button>
            </template>
        </el-dialog>

        <!-- 章节与资料 -->
        <el-drawer v-model="detailVisible" :with-header="false" size="620px" class="course-drawer">
            <div class="drawer-head">
                <h2 class="text-lg font-semibold text-ink-strong">{{ current?.name }}</h2>
                <button type="button" class="text-sm text-ink-muted hover:text-ink" @click="closeDetail">关闭</button>
            </div>
            <div class="assessment">
                <div class="assessment-head">
                    <h4>考核方案</h4>
                    <el-button size="small" :loading="assessmentLoading" @click="runAssessment">从资料抽取</el-button>
                </div>
                <div v-if="assessment" class="assessment-body">
                    <el-tag size="small" :type="assessment.sourceType === 'PPT' ? 'success' : 'info'">
                        {{ assessment.sourceType === 'PPT' ? '来自 PPT' : '默认方案' }}
                    </el-tag>
                    <span class="assessment-final">期末 {{ assessment.finalExamWeight }}%</span>
                    <div class="assessment-components">
                        <span v-for="c in assessment.components || []" :key="c.name">{{ c.name }} {{ c.weight }}%</span>
                    </div>
                    
                </div>
            </div>

            <h4>章节</h4>
            <div v-if="plan" class="plan-banner">
                <div>
                    <strong>自动出题计划：{{ plan.doneChapters }}/{{ plan.totalChapters }} 章完成</strong>
                    <span v-if="plan.status === 'RUNNING' || plan.status === 'PENDING'" class="ml-2 text-xs text-ink-muted">
                        系统后台准备中，已完成的章可以直接练习
                    </span>
                    <span v-else-if="plan.status === 'PARTIAL'" class="ml-2 text-xs text-danger">
                        {{ plan.failedChapters }} 章未成功，已完成章节可先练习
                    </span>
                    <span v-else-if="plan.status === 'FAILED'" class="ml-2 text-xs text-danger">
                        AI 暂未生成成功，可点右侧重试，不需要重新上传
                    </span>
                    <span v-else-if="plan.status === 'SUCCESS'" class="ml-2 text-xs text-ink-muted">全部准备好</span>
                    <p
                        v-if="planFailureMessage && (plan.status === 'PARTIAL' || plan.status === 'FAILED')"
                        class="plan-failure text-xs text-danger"
                        :title="planFailureMessage"
                    >
                        最近失败原因：{{ planFailureMessage }}
                    </p>
                </div>
                <button v-if="plan.status === 'PARTIAL' || plan.status === 'FAILED'" type="button" class="text-xs text-brand hover:underline" @click="resumeCurrentPlan">
                    {{ plan.status === 'FAILED' ? '重新生成题目' : '重试未完成章节' }}
                </button>
            </div>
            <div class="row">
                <el-input v-model="chapterTitle" placeholder="新章节名称" style="width: 220px" />
                <el-button type="primary" @click="addChapter">添加</el-button>
            </div>
            <el-table
                :data="chapters"
                size="small"
                border
                highlight-current-row
                style="margin-top: 10px"
                @row-click="selectChapter"
            >
                <el-table-column prop="title" label="章节" />
                <el-table-column prop="sort" label="排序" width="80" />
                <el-table-column label="操作" width="140">
                    <template #default="{ row }">
                        <el-button link type="primary" @click.stop="renameChapter(row)">重命名</el-button>
                        <el-button link type="danger" @click.stop="removeChapter(row)">删除</el-button>
                    </template>
                </el-table-column>
            </el-table>

            <template v-if="isAdmin">
            <h4 style="margin-top: 24px">知识串</h4>
            <div class="row">
                <span class="muted" style="width: 150px">
                    {{ activeChapter ? activeChapter.title : '先点上面某一行章节' }}
                </span>
                <span class="muted">课程合计：{{ chainSummary.chains || 0 }} 条知识串（已出题 {{ coveredChainCount }} / {{ chainSummary.chains || 0 }}）/ {{ chainSummary.points || 0 }} 个单点知识</span>
                <el-button type="primary" :disabled="!activeChapter" :loading="chainLoading" @click="buildChains">归并当前章知识串</el-button>
            </div>
            <el-table :data="chains" size="small" border style="margin-top: 10px">
                <el-table-column type="expand">
                    <template #default="{ row }">
                        <div v-for="s in row.steps" :key="s.step" class="text-xs" style="padding: 4px 12px">
                            {{ s.step }}. {{ s.action }}：{{ s.description }}
                        </div>
                    </template>
                </el-table-column>
                <el-table-column label="类型" width="80">
                    <template #default="{ row }">
                        <el-tag size="small" :type="row.kind === 'CHAIN' ? 'success' : 'info'">{{ row.kind === 'CHAIN' ? '知识串' : '单点' }}</el-tag>
                    </template>
                </el-table-column>
                <el-table-column prop="name" label="名称" />
                <el-table-column prop="stepCount" label="步骤" width="70" />
                <el-table-column label="综合题" width="80">
                    <template #default="{ row }">{{ row.kind === 'CHAIN' ? (chainCoverage[row.id] || 0) : '—' }}</template>
                </el-table-column>
                <el-table-column prop="coreQuestion" label="核心问题" show-overflow-tooltip />
            </el-table>
            </template>

            <h4 style="margin-top: 24px">知识点（节）</h4>
            <div class="row">
                <span class="muted" style="width: 150px">
                    {{ activeChapter ? activeChapter.title : '先点上面某一行章节' }}
                </span>
                <el-input
                    v-model="knowledgeName"
                    placeholder="新知识点名称"
                    style="width: 200px"
                    :disabled="!activeChapter"
                />
                <el-button type="primary" :disabled="!activeChapter" @click="addKnowledge">添加</el-button>
            </div>
            <el-table :data="knowledges" size="small" border style="margin-top: 10px">
                <el-table-column prop="name" label="知识点" />
                <el-table-column prop="type" label="类型" width="90" />
                <el-table-column prop="importance" label="重要度" width="80" />
                <el-table-column prop="pageNo" label="页码" width="70" />
                <el-table-column label="操作" width="140">
                    <template #default="{ row }">
                        <el-button link type="primary" @click="openEditKnowledge(row)">编辑</el-button>
                        <el-button link type="danger" @click="removeKnowledge(row)">删除</el-button>
                    </template>
                </el-table-column>
            </el-table>

            <div ref="materialSection">
            <h4 style="margin-top: 24px">资料</h4>
            <div class="mb-2 flex flex-wrap items-center gap-2">
                <el-upload :show-file-list="false" :http-request="doUpload" :disabled="!uploadSourceScope">
                    <el-button type="primary" :disabled="!uploadSourceScope">上传资料</el-button>
                </el-upload>
                <el-select v-model="uploadSourceScope" placeholder="资料来源（必选）" style="width: 160px" aria-label="资料来源">
                    <el-option label="老师提供" value="TEACHER" />
                    <el-option label="自己找的" value="SELF" />
                </el-select>
                <span class="muted">支持 pdf / ppt / doc / 图片，单个不超过 50MB。老师提供的资料会进入自动学习内容；自己找的资料不自动出题。</span>
            </div>
            <div v-if="failedKnowledgeMaterials.length" class="mb-2 rounded-md bg-warn-soft px-3 py-2 text-xs text-warn">
                有 {{ failedKnowledgeMaterials.length }} 份资料知识点抽取失败：{{ failedKnowledgeMaterials.map((m) => m.title).join('、') }}。
                点「重试知识点」即可，不需要重新上传。
                <button type="button" class="ml-2 font-medium text-brand underline" :disabled="extractingId === failedKnowledgeMaterials[0].id" @click="extractOne(failedKnowledgeMaterials[0])">重试知识点</button>
            </div>
            <el-table :data="materials" size="small" border>
                <el-table-column prop="title" label="名称" show-overflow-tooltip />
                <el-table-column prop="fileType" label="类型" width="80" />
                <el-table-column label="解析" width="90">
                    <template #default="{ row }">
                        <el-tag size="small" :type="parseTagType(row.id)">{{ parseLabel(row.id) }}</el-tag>
                    </template>
                </el-table-column>
                <el-table-column label="知识点" width="90">
                    <template #default="{ row }">
                        <el-tag size="small" :type="knowledgeTagType(row.id)">{{ knowledgeLabel(row.id) }}</el-tag>
                    </template>
                </el-table-column>
                <el-table-column label="来源" width="110">
                    <template #default="{ row }">
                        <button type="button" class="text-xs hover:underline" :class="row.sourceScope === 'TEACHER' ? 'text-ok' : 'text-ink-muted'" title="点击切换资料范围：老师提供 → 自己找的 → 待确认" @click="cycleSourceScope(row)">
                            {{ sourceScopeLabel(row) }}
                        </button>
                    </template>
                </el-table-column>
                <el-table-column label="操作" width="350">
                    <template #default="{ row }">
                        <el-button link type="primary" @click="preview(row)">预览</el-button>
                        <el-button link type="primary" @click="openPages(row)">文字</el-button>
                        <el-button link type="primary" @click="download(row)">下载</el-button>
                        <el-button v-if="['pdf','pptx','ppt'].includes(String(row.fileType).toLowerCase())" link type="primary" @click="splitToc(row)">
                            拆章
                        </el-button>
                        <el-button v-if="['pdf','png','jpg','jpeg','webp'].includes(String(row.fileType).toLowerCase())" link type="primary" @click="ocrOne(row)">
                            OCR
                        </el-button>
                        <el-button link type="primary" :loading="parsingId === row.id" @click="parseOne(row)">
                            解析
                        </el-button>
                        <el-button link type="primary" :loading="extractingId === row.id" @click="extractOne(row)">
                            抽知识点
                        </el-button>
                        <el-button link type="danger" @click="removeMaterial(row)">删除</el-button>
                    </template>
                </el-table-column>
            </el-table>
            </div>
        </el-drawer>

        <!-- 资料文字：PDF 解析结果，可搜索 -->
        <el-dialog v-model="knowledgeEditVisible" title="编辑知识点" width="480px">
            <el-form label-width="80px">
                <el-form-item label="名称" required>
                    <el-input v-model="knowledgeForm.name" placeholder="知识点名称" />
                </el-form-item>
                <el-form-item label="类型">
                    <el-select v-model="knowledgeForm.type" style="width: 100%">
                        <el-option label="概念" value="CONCEPT" />
                        <el-option label="技能" value="SKILL" />
                        <el-option label="案例" value="CASE" />
                    </el-select>
                </el-form-item>
                <el-form-item label="重要度">
                    <el-input-number v-model="knowledgeForm.importance" :min="1" :max="5" />
                </el-form-item>
            </el-form>
            <template #footer>
                <el-button @click="knowledgeEditVisible = false">取消</el-button>
                <el-button type="primary" :loading="knowledgeSaving" @click="saveKnowledgeEdit">保存</el-button>
            </template>
        </el-dialog>

        <el-dialog v-model="pageVisible" :title="`文字内容 · ${pageMaterial?.title || ''}`" width="760px">
            <div class="row" style="margin-bottom: 12px">
                <el-input
                    v-model="pageKeyword"
                    placeholder="在本文档里搜关键词（至少 2 个字）"
                    style="width: 320px"
                    clearable
                    @keyup.enter="doSearch"
                />
                <el-button type="primary" @click="doSearch">搜索</el-button>
                <el-button @click="clearSearch">看全文</el-button>
            </div>

            <el-empty v-if="!hitMode && pages.length === 0" description="这份文件没有抽到文字，可能是扫描件" />

            <el-table v-if="hitMode" :data="hits" size="small" border max-height="420">
                <el-table-column prop="pageNo" label="页" width="60" />
                <el-table-column prop="snippet" label="命中片段" show-overflow-tooltip />
            </el-table>

            <div v-else class="pages">
                <div v-for="p in pages" :key="p.pageNo" class="page-item" @mouseup="onSelect(p.pageNo)">
                    <div class="page-no">第 {{ p.pageNo }} 页</div>
                    <div class="page-text">{{ p.content }}</div>
                </div>
            </div>

            <div v-if="selectedText" class="select-bar">
                <span>已选 {{ selectedText.length }} 字 · 第 {{ selectedPage }} 页</span>
                <el-button type="primary" size="small" @click="goCreateQuestion">用这段出题</el-button>
            </div>
        </el-dialog>
    </div>
</template>

<script setup lang="ts">
import { BookOpenIcon } from '@lucide/vue';
import LoadError from '@/components/load-error.vue';
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import type { GenerationPlan } from '@/api/types';
import { ElMessage, ElMessageBox } from 'element-plus';
import { downloadFile, openBlob } from '@/utils/request';
import {
    createChapter,
    createCourse,
    createKnowledge,
    deleteChapter,
    updateChapter,
    deleteCourse,
    deleteKnowledge,
    deleteMaterial,
    updateKnowledge,
    getChapters,
    getCourses,
    getKnowledgeByChapter,
    getKnowledgeChains,
    consolidateKnowledgeChains,
    getKnowledgeChainSummary,
    getChainCoverage,
    getAssessment,
    extractAssessment,
    getMaterialPages,
    getMaterials,
    getMaterialParseStatus,
    setMaterialSourceScope,
    requestMaterialOcr,
    getPageParseTask,
    extractMaterialKnowledgeAsync,
    getKnowledgeTask,
    getLatestKnowledgeTask,
    getLatestKnowledgeTasks,
    getLatestPlan,
    resumePlan,
    parseMaterial,
    splitMaterialToc,
    searchMaterial,
    updateCourse,
    uploadMaterial
} from '@/api';

const loading = ref(false);
const loadError = ref('');
const saving = ref(false);
const courses = ref<any[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(10);
const keyword = ref('');

const formVisible = ref(false);
const form = reactive<any>({ id: null, name: '', description: '' });

const detailVisible = ref(false);
const materialSection = ref<HTMLElement | null>(null);
const current = ref<any>(null);
const chapters = ref<any[]>([]);
const materials = ref<any[]>([]);
const parseStatuses = ref<Record<number, any>>({});
const plan = ref<GenerationPlan | null>(null);
const planFailureMessage = computed(() => {
    const failed = (plan.value?.chapters || []).find(
        (chapter) => chapter.status === 'FAILED' && chapter.message
    );
    return String(failed?.message || '').replace(/\s+/g, ' ').trim();
});
const knowledgeStatuses = ref<Record<number, any>>({});
let parseToken = 0;
const chapterTitle = ref('');
const assessment = ref<any>(null);
const assessmentLoading = ref(false);

const activeChapter = ref<any>(null);
const chapterPinned = ref(false);
const uploadSourceScope = ref('');
const knowledges = ref<any[]>([]);
const chains = ref<any[]>([]);
const chainSummary = ref<any>({});
const chainLoading = ref(false);
const chainCoverage = ref<Record<number, number>>({});
const coveredChainCount = computed(() => Object.values(chainCoverage.value).filter((v) => v > 0).length);
const failedKnowledgeMaterials = computed(() =>
    materials.value.filter((m: any) => knowledgeStatuses.value[m.id]?.status === 'FAILED')
);
const knowledgeName = ref('');
const knowledgeEditVisible = ref(false);
const knowledgeSaving = ref(false);
const knowledgeForm = reactive<any>({
    id: null,
    chapterId: null,
    name: '',
    type: 'CONCEPT',
    importance: 3,
    pageNo: null,
    materialId: null
});

/** 点章节行，下面切换成这一章的知识点 */
const loadChains = async () => {
    if (!isAdmin.value || !activeChapter.value || !current.value) return;
    try {
        chains.value = await getKnowledgeChains(current.value.id, activeChapter.value.id);
        chainSummary.value = await getKnowledgeChainSummary(current.value.id);
        const coverage = await getChainCoverage(current.value.id);
        chainCoverage.value = Object.fromEntries((coverage || []).map((x: any) => [x.id, Number(x.questionCount || 0)]));
    } catch {
        // 知识串接口异常不能拖垮课程资料抽屉；保留空状态，用户仍可看知识点
        chains.value = [];
        chainSummary.value = {};
        chainCoverage.value = {};
    }
};

const selectChapter = async (row: any) => {
    activeChapter.value = row;
    chapterPinned.value = true;
    knowledges.value = await getKnowledgeByChapter(row.id);
    await loadChains();
};

const buildChains = async () => {
    if (!activeChapter.value || !current.value) return;
    chainLoading.value = true;
    try {
        const result = await consolidateKnowledgeChains(current.value.id, activeChapter.value.id);
        await loadChains();
        ElMessage.success(`知识串 ${result.chains} 条，单点知识 ${result.points} 个`);
    } catch (error: any) {
        ElMessage.error(error?.message || '知识串归并失败');
    } finally {
        chainLoading.value = false;
    }
};

const addKnowledge = async () => {
    if (!knowledgeName.value.trim()) {
        ElMessage.warning('知识点名称不能为空');
        return;
    }
    await createKnowledge(current.value.id, {
        chapterId: activeChapter.value.id,
        name: knowledgeName.value.trim(),
        type: 'CONCEPT',
        importance: 3
    });
    knowledgeName.value = '';
    knowledges.value = await getKnowledgeByChapter(activeChapter.value.id);
    ElMessage.success('已添加');
};

const openEditKnowledge = (row: any) => {
    Object.assign(knowledgeForm, {
        id: row.id,
        chapterId: row.chapterId || activeChapter.value?.id,
        name: row.name || '',
        type: row.type || 'CONCEPT',
        importance: row.importance || 3,
        pageNo: row.pageNo ?? null,
        materialId: row.materialId ?? null
    });
    knowledgeEditVisible.value = true;
};

const saveKnowledgeEdit = async () => {
    if (!knowledgeForm.name.trim()) {
        ElMessage.warning('知识点名称不能为空');
        return;
    }
    knowledgeSaving.value = true;
    try {
        await updateKnowledge(knowledgeForm.id, {
            chapterId: knowledgeForm.chapterId,
            name: knowledgeForm.name.trim(),
            type: knowledgeForm.type,
            importance: knowledgeForm.importance,
            pageNo: knowledgeForm.pageNo,
            materialId: knowledgeForm.materialId
        });
        knowledgeEditVisible.value = false;
        if (activeChapter.value?.id) {
            knowledges.value = await getKnowledgeByChapter(activeChapter.value.id);
        }
        ElMessage.success('已保存');
    } finally {
        knowledgeSaving.value = false;
    }
};

const removeKnowledge = async (row: any) => {
    await ElMessageBox.confirm('删除后该知识点的掌握记录会成为孤儿，确定吗？', '提示', { type: 'warning' });
    await deleteKnowledge(row.id);
    knowledges.value = await getKnowledgeByChapter(activeChapter.value.id);
};

const pageVisible = ref(false);
const pageMaterial = ref<any>(null);
const pages = ref<any[]>([]);
const hits = ref<any[]>([]);
const hitMode = ref(false);
const pageKeyword = ref('');
const selectedText = ref('');
const selectedPage = ref(0);
const router = useRouter();
const route = useRoute();
const isAdmin = computed(() => {
    try {
        return JSON.parse(localStorage.getItem('user') || '{}').role === 'ADMIN';
    } catch {
        return false;
    }
});

/** 鼠标在页文本上松开时，看看有没有选中文字 */
const onSelect = (pageNo: number) => {
    const text = window.getSelection()?.toString().trim() || '';
    if (text) {
        selectedText.value = text;
        selectedPage.value = pageNo;
    }
};

const goCreateQuestion = () => {
    pageVisible.value = false;
    router.push({
        path: '/questions',
        query: {
            courseId: String(pageMaterial.value.courseId),
            materialId: String(pageMaterial.value.id),
            pageNo: String(selectedPage.value),
            quote: selectedText.value.slice(0, 500)
        }
    });
};

const openPages = async (row: any) => {
    pageMaterial.value = row;
    pageVisible.value = true;
    pages.value = await getMaterialPages(row.id);
    hits.value = [];
    hitMode.value = false;
    pageKeyword.value = '';
};

const doSearch = async () => {
    if (pageKeyword.value.trim().length < 2) {
        ElMessage.warning('关键词至少 2 个字');
        return;
    }
    hits.value = await searchMaterial(pageMaterial.value.id, pageKeyword.value.trim());
    hitMode.value = true;
};

const clearSearch = () => {
    hitMode.value = false;
    hits.value = [];
};

const load = async () => {
    loading.value = true;
    loadError.value = '';
    try {
        const data = await getCourses({ page: page.value, size: size.value, keyword: keyword.value });
        courses.value = data.records;
        total.value = data.total;
    } catch (error: any) {
        loadError.value = error?.message || '课程加载失败';
    } finally {
        loading.value = false;
    }
};

const onPageChange = (p: number) => {
    page.value = p;
    load();
};

const openCreate = () => {
    form.id = null;
    form.name = '';
    form.description = '';
    formVisible.value = true;
};

const openEdit = (row: any) => {
    form.id = row.id;
    form.name = row.name;
    form.description = row.description;
    formVisible.value = true;
};

const save = async () => {
    if (!form.name.trim()) {
        ElMessage.warning('课程名称不能为空');
        return;
    }
    saving.value = true;
    try {
        if (form.id) {
            await updateCourse(form.id, { name: form.name, description: form.description });
        } else {
            await createCourse({ name: form.name, shortName: form.shortName, description: form.description });
        }
        ElMessage.success('已保存');
        formVisible.value = false;
        load();
    } finally {
        saving.value = false;
    }
};

const remove = async (row: any) => {
    await ElMessageBox.confirm(`确定删除《${row.name}》吗？`, '提示', { type: 'warning' });
    await deleteCourse(row.id);
    ElMessage.success('已删除');
    load();
};

const lastRowRect = ref<DOMRect | null>(null);
let closeToken = 0;
const reducedMotion = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches;

const drawerEl = () => document.querySelector('.el-drawer') as HTMLElement | null;

const openDetail = async (row: any, event?: MouseEvent) => {
    current.value = row;
    activeChapter.value = null;
    chapterPinned.value = false;
    knowledges.value = [];
    chains.value = [];
    chainSummary.value = {};
    chainCoverage.value = {};
    knowledgeName.value = '';
    closeToken += 1;
    const target = event?.currentTarget as HTMLElement | undefined;
    lastRowRect.value = target?.getBoundingClientRect() ?? null;
    detailVisible.value = true;
    await loadDetail();
    await nextTick();
    const drawer = drawerEl();
    if (drawer && lastRowRect.value && !reducedMotion()) {
        const box = drawer.getBoundingClientRect();
        const dx = lastRowRect.value.left - box.left;
        const dy = lastRowRect.value.top - box.top;
        drawer.animate(
            [
                { transform: `translate(${dx}px, ${dy}px)`, opacity: 0.4 },
                { transform: 'translate(0, 0)', opacity: 1 }
            ],
            { duration: 340, easing: 'cubic-bezier(0.32, 0.72, 0, 1)' }
        );
    }
};

const closeDetail = async () => {
    const token = ++closeToken;
    const drawer = drawerEl();
    if (drawer && lastRowRect.value && !reducedMotion()) {
        const box = drawer.getBoundingClientRect();
        const dx = lastRowRect.value.left - box.left;
        const dy = lastRowRect.value.top - box.top;
        const anim = drawer.animate(
            [
                { transform: 'translate(0, 0)', opacity: 1 },
                { transform: `translate(${dx}px, ${dy}px)`, opacity: 0 }
            ],
            { duration: 260, easing: 'cubic-bezier(0.32, 0.72, 0, 1)' }
        );
        await anim.finished.catch(() => undefined);
    }
    if (token === closeToken) {
        detailVisible.value = false;
    }
};

const isImported = (row: any) => /PPT|课件/i.test(row.description || '');

const knowledgeLabel = (id: number) => {
    const status = knowledgeStatuses.value[id]?.status;
    if (status === 'SUCCESS') return '已抽取';
    if (status === 'RUNNING') return '抽取中';
    if (status === 'PENDING') return '排队中';
    if (status === 'FAILED') return '失败';
    return '未开始';
};

const knowledgeTagType = (id: number) => {
    const status = knowledgeStatuses.value[id]?.status;
    if (status === 'SUCCESS') return 'success';
    if (status === 'FAILED') return 'danger';
    if (status === 'RUNNING' || status === 'PENDING') return 'warning';
    return 'info';
};

const parseLabel = (id: number) => {
    const status = parseStatuses.value[id]?.status;
    return ({ NONE: '未开始', PENDING: '排队中', RUNNING: '解析中', SUCCESS: '已完成', FAILED: '失败' } as Record<string, string>)[status] || '—';
};

const parseTagType = (id: number) => {
    const status = parseStatuses.value[id]?.status;
    if (status === 'SUCCESS') return 'success';
    if (status === 'FAILED') return 'danger';
    if (status === 'RUNNING' || status === 'PENDING') return 'warning';
    return 'info';
};

const refreshParseStatuses = async () => {
    const candidates = materials.value.filter((m) =>
        ['pdf', 'ppt', 'pptx', 'png', 'jpg', 'jpeg', 'webp', 'doc', 'docx', 'txt', 'md'].includes(String(m.fileType || '').toLowerCase())
    );
    const parseTasks = candidates.map(async (m) => {
        try {
            parseStatuses.value[m.id] = await getMaterialParseStatus(m.id);
        } catch {
            // 状态接口失败不阻断资料列表
        }
    });
    const knowledgeTask = (async () => {
        try {
            const statuses = await getLatestKnowledgeTasks(materials.value.map((m) => m.id));
            knowledgeStatuses.value = statuses || {};
        } catch {
            // 没有任务时保持未开始
        }
    })();
    await Promise.all([...parseTasks, knowledgeTask]);
};

const pollParse = async (materialId: number, chapterId?: number) => {
    const token = ++parseToken;
    for (let i = 0; i < 150; i++) {
        await new Promise((resolve) => setTimeout(resolve, 2000));
        if (token !== parseToken) return;
        try {
            const status = await getMaterialParseStatus(materialId);
            parseStatuses.value[materialId] = status;
            if (status.status === 'SUCCESS') {
                ElMessage.success('资料解析完成，正在自动抽取知识点');
                await loadDetail();
                const targetChapterId = materials.value.find((m) => m.id === materialId)?.chapterId || chapterId;
                if (targetChapterId) {
                    const target = chapters.value.find((c: any) => c.id === targetChapterId);
                    if (target) {
                        activeChapter.value = target;
                        knowledges.value = await getKnowledgeByChapter(targetChapterId);
                    }
                }
                const before = knowledges.value.length;
                let lastError = '知识点仍在后台抽取，可稍后刷新';
                for (let j = 0; j < 60; j++) {
                    await new Promise((resolve) => setTimeout(resolve, 2000));
                    if (token !== parseToken) return;
                    try {
                        const task: any = await getLatestKnowledgeTask(materialId);
                        if (task?.status === 'SUCCESS') {
                            knowledgeStatuses.value[materialId] = task;
                            const list = targetChapterId ? await getKnowledgeByChapter(targetChapterId) : [];
                            if (activeChapter.value?.id === targetChapterId) knowledges.value = list;
                            ElMessage.success(`知识点已自动抽取：新增 ${Math.max(0, list.length - before)} 个`);
                            return;
                        }
                        if (task?.status === 'FAILED') {
                            knowledgeStatuses.value[materialId] = task;
                            lastError = task.error || '知识点抽取失败';
                            ElMessage.error(lastError);
                            ElMessage.info('可在资料行点“抽知识点”重试');
                            return;
                        }
                    } catch {
                        // 任务状态接口失败不覆盖解析成功
                    }
                }
                ElMessage.info(lastError);
                return;
            }
            if (status.status === 'FAILED') {
                ElMessage.error(status.error || '资料解析失败');
                return;
            }
        } catch {
            return;
        }
    }
};

const openUpload = async (row: any) => {
    await openDetail(row);
    await nextTick();
    setTimeout(() => materialSection.value?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 250);
};

const loadPlan = async () => {
    if (!current.value) return;
    try {
        plan.value = await getLatestPlan(current.value.id);
    } catch {
        plan.value = null;
    }
};

const resumeCurrentPlan = async () => {
    if (!plan.value) return;
    await resumePlan(plan.value.id);
    ElMessage.info('已继续准备未完成章节');
    await loadPlan();
};

let planTimer: ReturnType<typeof setInterval> | null = null;
onMounted(() => {
    planTimer = setInterval(() => {
        if (current.value && (!plan.value || ['PENDING', 'RUNNING'].includes(plan.value.status))) {
            loadPlan();
        }
    }, 5000);
});
onBeforeUnmount(() => {
    if (planTimer) clearInterval(planTimer);
});

const loadDetail = async () => {
    chapters.value = await getChapters(current.value.id);
    materials.value = await getMaterials(current.value.id);
    if (chapters.value.length && (!activeChapter.value || !chapters.value.some((c: any) => c.id === activeChapter.value.id))) {
        activeChapter.value = chapters.value[0];
        knowledges.value = await getKnowledgeByChapter(activeChapter.value.id);
        await loadChains();
    }
    await refreshParseStatuses();
    assessment.value = await getAssessment(current.value.id);
    await loadPlan();
};

const runAssessment = async () => {
    if (!materials.value.length) {
        ElMessage.warning('先上传一份资料');
        return;
    }
    assessmentLoading.value = true;
    try {
        assessment.value = await extractAssessment(current.value.id, materials.value[0].id);
        ElMessage.success('考核方案已更新');
    } finally {
        assessmentLoading.value = false;
    }
};

/** 页面解析：把这份资料的文字页逐页交给大模型，产出结构化内容 */
const parsingId = ref<number | null>(null);
let parseAiToken = 0;
const splitToc = async (row: any) => {
    try {
        const chapters = await splitMaterialToc(row.id);
        if (!chapters.length) {
            ElMessage.warning('没有识别到目录/章节标题，或章节不足 2 章');
            return;
        }
        ElMessage.success(`已按目录拆出 ${chapters.length} 章`);
        await loadDetail();
    } catch (error: any) {
        ElMessage.error(error?.message || '目录拆章失败');
    }
};

const parseOne = async (row: any) => {
    const token = ++parseAiToken;
    parsingId.value = row.id;
    try {
        const task = await parseMaterial(row.id);
        ElMessage.info('已开始页面解析，长资料可以继续做别的事');
        for (let i = 0; i < 150; i++) {
            await new Promise((resolve) => setTimeout(resolve, 2000));
            if (token !== parseAiToken) return;
            const status = await getPageParseTask(task.taskId);
            if (status.status === 'SUCCESS') {
                const result = status.result || {};
                ElMessage.success(`解析完成：成功 ${result.parsed ?? 0} 页，待复核 ${result.needsReview ?? 0} 页`);
                return;
            }
            if (status.status === 'FAILED') {
                throw new Error(status.error || '页面解析失败');
            }
        }
        throw new Error('解析超时，请稍后在资料文字里确认结果');
    } catch (error: any) {
        ElMessage.error(error?.message || '页面解析失败');
    } finally {
        if (token === parseAiToken) {
            parsingId.value = null;
        }
    }
};

/** 知识点抽取：需要先选章节，抽完直接入库 */
const extractingId = ref<number | null>(null);
const extractPercent = ref(0);
let extractToken = 0;
const extractOne = async (row: any) => {
    const chapterId = row.chapterId || activeChapter.value?.id || null;
    extractingId.value = row.id;
    extractPercent.value = 0;
    const token = ++extractToken;
    try {
        const taskIds = await extractMaterialKnowledgeAsync(current.value.id, row.id, chapterId);
        if (!taskIds.length) {
            throw new Error('没有可抽取的章节');
        }
        ElMessage.info(taskIds.length > 1
            ? `已开始抽取，涉及 ${taskIds.length} 个章节，长资料可以继续做别的事`
            : '已开始抽取，长资料可以继续做别的事');
        for (let i = 0; i < 450; i++) {
            await new Promise((resolve) => setTimeout(resolve, 2000));
            if (token !== extractToken) {
                return;
            }
            const tasks: any[] = await Promise.all(taskIds.map((taskId) => getKnowledgeTask(taskId)));
            extractPercent.value = Math.round(
                tasks.reduce((sum: number, task: any) => sum + Number(task.progress || 0), 0) / tasks.length
            );
            const failedTask = tasks.find((task: any) => task.status === 'FAILED');
            if (failedTask) {
                throw new Error(failedTask.error || '抽取失败');
            }
            if (tasks.every((task: any) => task.status === 'SUCCESS')) {
                let created = 0;
                let duplicates = 0;
                for (const task of tasks) {
                    created += Number(task.result?.created ?? 0);
                    duplicates += Number(task.result?.duplicates ?? 0);
                }
                ElMessage.success(`新增 ${created} 个知识点，跳过重复 ${duplicates} 个`);
                if (activeChapter.value) {
                    knowledges.value = await getKnowledgeByChapter(activeChapter.value.id);
                }
                return;
            }
        }
        throw new Error('抽取超时，请稍后在知识点列表确认结果');
    } catch (error: any) {
        ElMessage.error(error?.message || '抽取失败');
    } finally {
        extractingId.value = null;
        extractPercent.value = 0;
    }
};

const addChapter = async () => {
    if (!chapterTitle.value.trim()) {
        ElMessage.warning('请输入章节名称');
        return;
    }
    await createChapter(current.value.id, { title: chapterTitle.value });
    chapterTitle.value = '';
    await loadDetail();
};

const renameChapter = async (row: any) => {
    let result: any;
    try {
        result = await ElMessageBox.prompt('章节名称', '重命名章节', {
            inputValue: row.title,
            inputValidator: (value) => (!!value && value.trim().length > 0 ? true : '章节名称不能为空'),
            confirmButtonText: '保存',
            cancelButtonText: '取消'
        });
    } catch {
        return;
    }
    const title = result.value.trim();
    if (title === row.title) {
        return;
    }
    await updateChapter(row.id, { title, sort: row.sort });
    await loadDetail();
    if (activeChapter.value?.id === row.id) {
        activeChapter.value = { ...activeChapter.value, title };
    }
    ElMessage.success('已重命名');
};

const removeChapter = async (row: any) => {
    await deleteChapter(row.id);
    await loadDetail();
};

const doUpload = async (options: any) => {
    if (!uploadSourceScope.value) {
        ElMessage.warning('先选择资料来源：老师提供 / 自己找的');
        return;
    }
    // 只有用户明确点选章节时才归入该章；否则让后端按文件自动建章
    const chapterId = chapterPinned.value ? activeChapter.value?.id : undefined;
    const formData = new FormData();
    formData.append('courseId', String(current.value.id));
    formData.append('sourceScope', uploadSourceScope.value);
    if (chapterId) formData.append('chapterId', String(chapterId));
    formData.append('file', options.file);
    const materialId = await uploadMaterial(formData);
    ElMessage.success('上传成功，正在解析并自动抽取知识点');
    await loadDetail();
    pollParse(materialId, chapterId);
};

const ocrOne = async (row: any) => {
    try {
        const result = await requestMaterialOcr(row.id);
        ElMessage.info(result?.message || result?.status || 'OCR 任务已提交');
    } catch (error: any) {
        ElMessage.error(error?.message || 'OCR 提交失败');
    }
};

const download = async (row: any) => {
    await downloadFile(`/materials/${row.id}/download`, row.fileName);
};

const preview = async (row: any) => {
    await openBlob(`/materials/${row.id}/preview`);
};

const sourceScopeLabel = (row: any) => {
    if (['REVIEW', 'SYLLABUS'].includes(String(row.sourceType || '').toUpperCase())) {
        return '老师提供·大纲';
    }
    if (row.sourceScope === 'TEACHER') return '老师提供';
    if (row.sourceScope === 'SELF') return '自己找的';
    return '来源待确认';
};

const cycleSourceScope = async (row: any) => {
    if (['REVIEW', 'SYLLABUS'].includes(String(row.sourceType || '').toUpperCase())) {
        ElMessage.info('复习大纲/教学大纲固定属于老师内容');
        return;
    }
    const current = row.sourceScope || (row.teacherProvided === 1 ? 'TEACHER' : 'UNCONFIRMED');
    const next = current === 'TEACHER' ? 'SELF' : current === 'SELF' ? 'UNCONFIRMED' : 'TEACHER';
    await setMaterialSourceScope(row.id, next);
    row.sourceScope = next;
    row.teacherProvided = next === 'TEACHER' ? 1 : 0;
    ElMessage.success(next === 'TEACHER' ? '已标为老师提供，正在后台重排计划'
            : next === 'SELF' ? '已标为自己找的，正在后台重排计划'
            : '已标为来源待确认，正在后台重排计划');
    await loadDetail();
};

const removeMaterial = async (row: any) => {
    await deleteMaterial(row.id);
    ElMessage.success('已删除');
    await loadDetail();
};

onMounted(async () => {
    await load();
    const uploadId = Number(route.query.upload || 0);
    if (route.query.create) {
        openCreate();
        return;
    }
    if (uploadId) {
        await router.push({ path: '/chapters', query: { courseId: String(uploadId) } });
    }
});

onBeforeUnmount(() => {
    // 离开页面后停止异步抽取轮询
    extractToken++;
});
</script>

<style scoped>
.course-drawer :deep(.el-drawer) {
    transition: none !important;
}
.drawer-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16px;
    padding: 16px 20px;
    border-bottom: 1px solid var(--sl-border);
}

.assessment {
    margin-bottom: 18px;
    padding: 12px;
    border: 1px solid var(--sl-border);
    border-radius: 8px;
}
.assessment-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
}
.assessment-head h4 {
    margin: 0;
}
.assessment-body {
    margin-top: 8px;
    font-size: 13px;
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
    align-items: center;
}
.assessment-final {
    font-weight: 600;
}
.assessment-components {
    display: flex;
    gap: 10px;
    color: var(--sl-text-secondary);
}
.assessment-quote {
    flex-basis: 100%;
    margin: 4px 0 0;
    font-size: 12px;
    color: var(--sl-muted);
}

.page {
    padding: 20px;
}
.card-header {
    display: flex;
    justify-content: space-between;
    align-items: center;
}
.pager {
    margin-top: 14px;
    justify-content: flex-end;
}
.row {
    display: flex;
    gap: 8px;
}
.muted {
    color: #909399;
    font-size: 12px;
}
.pages {
    max-height: 420px;
    overflow-y: auto;
}
.page-item {
    padding: 8px 0;
    border-bottom: 1px dashed #ebeef5;
}
.page-no {
    font-weight: 600;
    color: #409eff;
    margin-bottom: 4px;
}
.page-text {
    white-space: pre-wrap;
    line-height: 1.7;
    font-size: 13px;
    color: #303133;
}
.select-bar {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-top: 12px;
    padding: 8px 12px;
    background: #ecf5ff;
    border-radius: 4px;
    font-size: 13px;
}
.plan-banner {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    margin: 8px 0 10px;
    border: 1px solid var(--color-line);
    border-radius: 8px;
    background: var(--color-surface-2);
    padding: 8px 10px;
    font-size: 13px;
}
.plan-failure {
    margin-top: 4px;
    display: -webkit-box;
    overflow: hidden;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    word-break: break-word;
}
</style>
