<template>
    <div class="w-full">
        <LoadError v-if="loadError" :message="loadError" @retry="load" />
        <div class="mb-4 flex flex-wrap items-center gap-2">
            <h1 class="mr-auto text-2xl font-semibold tracking-tight text-ink-strong">课程与资料</h1>
            <input
                v-model="keyword"
                placeholder="按名称搜索"
                class="h-9 w-52 rounded-md border border-line bg-reader px-3 text-sm outline-none focus:border-brand"
                @keyup.enter="load"
            />
            <button type="button" class="rounded-md border border-line px-3 py-2 text-sm hover:bg-surface-2" @click="load">
                查询
            </button>
            <button type="button" class="rounded-md bg-brand px-3 py-2 text-sm text-white hover:opacity-90" @click="openCreate">
                新建课程
            </button>
        </div>

        <div class="overflow-hidden rounded-xl border border-line bg-surface">
            <div class="overflow-x-auto">
                <table class="w-full min-w-[760px] text-base">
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
                            <td class="max-w-[320px] truncate px-3 py-3 text-ink-muted">{{ row.description || '—' }}</td>
                            <td class="px-3 py-3 text-xs text-ink-muted">{{ row.createdAt }}</td>
                            <td class="px-3 py-3 text-right">
                                <button type="button" class="mr-2 text-xs text-brand hover:underline" @click="openDetail(row, $event)">
                                    章节与资料
                                </button>
                                <button type="button" class="mr-2 text-xs text-brand hover:underline" @click="openUpload(row)">
                                    上传
                                </button>
                                <button type="button" class="mr-2 text-xs text-ink-muted hover:underline" @click="openEdit(row)">编辑</button>
                                <button type="button" class="text-xs text-danger hover:underline" @click="remove(row)">删除</button>
                            </td>
                        </tr>
                        <tr v-if="!courses.length">
                            <td colspan="4" class="px-4 py-12 text-center text-sm text-ink-muted">
                                <p>还没有课程</p>
                                <p class="mt-1 text-xs">先建一门，再上传资料</p>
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
                    <el-input v-model="form.name" maxlength="50" />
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
                    <el-button size="small" :loading="assessmentLoading" @click="runAssessment">从课件抽取</el-button>
                </div>
                <div v-if="assessment" class="assessment-body">
                    <el-tag size="small" :type="assessment.sourceType === 'PPT' ? 'success' : 'info'">
                        {{ assessment.sourceType === 'PPT' ? '来自课件' : '默认方案' }}
                    </el-tag>
                    <span class="assessment-final">期末 {{ assessment.finalExamWeight }}%</span>
                    <div class="assessment-components">
                        <span v-for="c in assessment.components || []" :key="c.name">{{ c.name }} {{ c.weight }}%</span>
                    </div>
                    
                </div>
            </div>

            <h4>章节</h4>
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
            <el-upload :show-file-list="false" :http-request="doUpload" style="margin-bottom: 10px">
                <el-button type="primary">上传课件</el-button>
                <template #tip>
                    <span class="muted">支持 pdf / ppt / doc / 图片，单个不超过 50MB</span>
                </template>
            </el-upload>
            <el-table :data="materials" size="small" border>
                <el-table-column prop="title" label="名称" show-overflow-tooltip />
                <el-table-column prop="fileType" label="类型" width="80" />
                <el-table-column label="解析" width="90">
                    <template #default="{ row }">
                        <el-tag size="small" :type="parseTagType(row.id)">{{ parseLabel(row.id) }}</el-tag>
                    </template>
                </el-table-column>
                <el-table-column label="操作" width="350">
                    <template #default="{ row }">
                        <el-button link type="primary" @click="preview(row)">预览</el-button>
                        <el-button link type="primary" @click="openPages(row)">文字</el-button>
                        <el-button link type="primary" @click="download(row)">下载</el-button>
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
import LoadError from '@/components/load-error.vue';
import { nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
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
    getAssessment,
    extractAssessment,
    getMaterialPages,
    getMaterials,
    getMaterialParseStatus,
    getPageParseTask,
    extractKnowledgeAsync,
    getKnowledgeTask,
    parseMaterial,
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
let parseToken = 0;
const chapterTitle = ref('');
const assessment = ref<any>(null);
const assessmentLoading = ref(false);

const activeChapter = ref<any>(null);
const knowledges = ref<any[]>([]);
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
const selectChapter = async (row: any) => {
    activeChapter.value = row;
    knowledges.value = await getKnowledgeByChapter(row.id);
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
            await createCourse({ name: form.name, description: form.description });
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
    knowledges.value = [];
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
    const tasks = materials.value
        .filter((m) => ['pdf', 'ppt', 'pptx'].includes(String(m.fileType || '').toLowerCase()))
        .map(async (m) => {
            try {
                const status = await getMaterialParseStatus(m.id);
                parseStatuses.value[m.id] = status;
            } catch {
                // 状态接口失败不阻断资料列表
            }
        });
    await Promise.all(tasks);
};

const pollParse = async (materialId: number) => {
    const token = ++parseToken;
    for (let i = 0; i < 150; i++) {
        await new Promise((resolve) => setTimeout(resolve, 2000));
        if (token !== parseToken) return;
        try {
            const status = await getMaterialParseStatus(materialId);
            parseStatuses.value[materialId] = status;
            if (status.status === 'SUCCESS') {
                ElMessage.success('资料解析完成');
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

const loadDetail = async () => {
    chapters.value = await getChapters(current.value.id);
    materials.value = await getMaterials(current.value.id);
    await refreshParseStatuses();
    assessment.value = await getAssessment(current.value.id);
};

const runAssessment = async () => {
    if (!materials.value.length) {
        ElMessage.warning('先上传一份课件');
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
const parseOne = async (row: any) => {
    const token = ++parseAiToken;
    parsingId.value = row.id;
    try {
        const task = await parseMaterial(row.id);
        ElMessage.info('已开始页面解析，长课件可以继续做别的事');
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
    const chapterId = row.chapterId || activeChapter.value?.id;
    if (!chapterId) {
        ElMessage.warning('先在左边选一个章节，抽出的知识点要归到章下');
        return;
    }
    extractingId.value = row.id;
    extractPercent.value = 0;
    const token = ++extractToken;
    try {
        const taskId = await extractKnowledgeAsync(current.value.id, chapterId, row.id);
        ElMessage.info('已开始抽取，长课件可以继续做别的事');
        for (let i = 0; i < 450; i++) {
            await new Promise((resolve) => setTimeout(resolve, 2000));
            if (token !== extractToken) {
                return;
            }
            const task = await getKnowledgeTask(taskId);
            extractPercent.value = task.progress || 0;
            if (task.status === 'SUCCESS') {
                const result = task.result || {};
                ElMessage.success(`新增 ${result.created ?? 0} 个知识点，跳过重复 ${result.duplicates ?? 0} 个`);
                if (activeChapter.value && activeChapter.value.id === chapterId) {
                    knowledges.value = await getKnowledgeByChapter(chapterId);
                }
                return;
            }
            if (task.status === 'FAILED') {
                throw new Error(task.error || '抽取失败');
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
    const formData = new FormData();
    formData.append('courseId', String(current.value.id));
    formData.append('file', options.file);
    const materialId = await uploadMaterial(formData);
    ElMessage.success('上传成功，正在后台解析');
    await loadDetail();
    pollParse(materialId);
};

const download = async (row: any) => {
    await downloadFile(`/materials/${row.id}/download`, row.fileName);
};

const preview = async (row: any) => {
    await openBlob(`/materials/${row.id}/preview`);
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
        const row = courses.value.find((item: any) => item.id === uploadId);
        if (row) {
            await openUpload(row);
        }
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
</style>
