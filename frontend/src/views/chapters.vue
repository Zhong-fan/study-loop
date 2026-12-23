<template>
    <div class="chapters-page w-full space-y-4">
        <LoadError v-if="loadError" :message="loadError" @retry="reloadChapters" />
        <header class="flex flex-wrap items-end justify-between gap-3">
            <div>
                <h1 class="text-2xl font-semibold tracking-tight text-ink-strong">章节与资料</h1>
                <p class="mt-1 text-sm text-ink-muted">按章节查看知识点与资料；点知识点查看原文依据和相关题目。</p>
            </div>
            <div class="flex flex-wrap items-center gap-2">
                <el-select :model-value="current?.id" placeholder="选择课程" style="width: 240px" @change="switchCourse">
                    <el-option v-for="c in courses" :key="c.id" :label="c.name" :value="c.id" />
                </el-select>
                <button type="button" class="rounded-md border border-line px-3 py-2 text-sm text-ink hover:bg-surface-2" @click="router.push('/courses')">课程管理</button>
            </div>
        </header>

        <section v-if="current" class="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
            <div class="rounded-xl border border-line bg-surface p-4">
                <p class="text-xs text-ink-muted">当前课程</p>
                <p class="mt-1 truncate text-lg font-semibold text-ink-strong">{{ current.name }}</p>
                <p class="mt-1 line-clamp-2 text-xs text-ink-muted">{{ current.description || '暂无简介' }}</p>
            </div>
            <div class="rounded-xl border border-line bg-surface p-4">
                <p class="text-xs text-ink-muted">章节</p>
                <p class="mt-1 text-2xl font-semibold text-ink-strong">{{ chapters.length }}</p>
                <p class="mt-1 text-xs text-ink-muted">点击下方章节切换内容</p>
            </div>
            <div class="rounded-xl border border-line bg-surface p-4">
                <p class="text-xs text-ink-muted">知识点</p>
                <p class="mt-1 text-2xl font-semibold text-ink-strong">{{ courseKnowledges.length }}</p>
                <p class="mt-1 text-xs text-ink-muted">概念 {{ typeCount('CONCEPT') }} · 技能 {{ typeCount('SKILL') }} · 案例 {{ typeCount('CASE') }}</p>
            </div>
            <div class="rounded-xl border border-line bg-surface p-4">
                <p class="text-xs text-ink-muted">资料</p>
                <p class="mt-1 text-2xl font-semibold text-ink-strong">{{ materials.length }}</p>
                <p class="mt-1 text-xs text-ink-muted">已关联知识点 {{ knowledgeMaterialCount }} 份</p>
            </div>
        </section>

        <div v-if="materials.length" class="rounded-xl border border-line-soft bg-surface px-4 py-3 text-sm">
            <div class="flex flex-wrap items-center gap-x-4 gap-y-1">
                <strong class="text-ink-strong">资料处理进度</strong>
                <span class="text-xs text-ink-muted">
                    解析：{{ statusSummary.parse.success }} 已完成 · {{ statusSummary.parse.pending + statusSummary.parse.running }} 排队/解析中 · {{ statusSummary.parse.failed }} 失败
                </span>
                <span class="text-xs text-ink-muted">
                    知识点：{{ statusSummary.knowledge.success }} 已抽取 · {{ statusSummary.knowledge.pending }} 排队 · {{ statusSummary.knowledge.running }} 抽取中 · {{ statusSummary.knowledge.failed }} 失败 · {{ statusSummary.knowledge.none }} 未开始<template v-if="statusSummary.knowledge.excluded"> · {{ statusSummary.knowledge.excluded }} 不自动抽取</template>
                </span>
                <button type="button" class="text-xs font-medium text-brand hover:underline" @click="refreshStatusNow">刷新状态</button>
            </div>
            <p v-if="statusSummary.knowledge.failed || statusSummary.parse.failed" class="mt-1 text-xs text-danger">
                解析失败的资料在下方列表点「解析」重试；知识点抽取失败的点「抽知识点」或下方「重试全部」，不需要重新上传。
            </p>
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
                        <template v-if="plan.failedChapters">{{ plan.failedChapters }} 章未成功</template>
                        <template v-if="plan.failedChapters && plan.missingChapters">，</template>
                        <template v-if="plan.missingChapters">{{ plan.missingChapters }} 章还没有知识点</template>
                        <template v-if="!plan.failedChapters && !plan.missingChapters">任务尚未完成</template>
                        ；已完成章节可先练习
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
                <button v-if="(plan.failedChapters || 0) + (plan.pendingChapters || 0) > 0 && (plan.status === 'PARTIAL' || plan.status === 'FAILED')" type="button" class="text-xs text-brand hover:underline" @click="resumeCurrentPlan">
                    {{ plan.status === 'FAILED' ? '重新生成题目' : '重试未完成章节' }}
                </button>
            </div>
            <div class="row">
                <el-input v-model="chapterTitle" placeholder="新章节名称" style="width: 220px" />
                <el-button type="primary" @click="addChapter">添加</el-button>
                <el-input v-model="chapterKeyword" placeholder="搜索章节" clearable style="width: 200px; margin-left: auto" />
            </div>
            <el-table
                :data="filteredChapters"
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
                        <el-tag size="small" :type="row.kind === 'CHAIN' ? 'success' : 'info'">{{ chainKindLabel(row.kind) }}</el-tag>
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
            <p v-if="courseKnowledges.length && !knowledges.length" class="mb-2 rounded-lg bg-surface-2 px-3 py-2 text-xs text-ink-muted">
                当前章节暂无知识点{{ activeChapter ? '，' : '' }}本课程其他章节已有知识点；可以在上方章节列表切换到有知识点的章节，或等待后台抽取完成后点「刷新状态」。
            </p>
            <div v-if="knowledges.length" class="knowledge-map">
                <button v-for="k in knowledges" :key="k.id" type="button" class="knowledge-node" :class="'type-' + String(k.type || 'CONCEPT').toLowerCase()" @click="openKnowledgeDetail(k)">
                    <span class="knowledge-node-type">{{ knowledgeTypeLabel(k.type) }}</span>
                    <strong class="knowledge-node-name">{{ k.name }}</strong>
                    <span class="knowledge-node-meta">重要度 {{ k.importance || '—' }}<template v-if="k.pageNo"> · 第 {{ k.pageNo }} 页</template></span>
                </button>
            </div>
            <el-table :data="knowledges" size="small" border style="margin-top: 10px" @row-click="openKnowledgeDetail">
                <el-table-column prop="name" label="知识点" />
                <el-table-column label="类型" width="90">
                    <template #default="{ row }">
                        <el-tag size="small" effect="plain">{{ knowledgeTypeLabel(row.type) }}</el-tag>
                    </template>
                </el-table-column>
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
                <el-upload :show-file-list="false" :http-request="doUpload" multiple :disabled="!uploadSourceScope">
                    <el-button type="primary" :disabled="!uploadSourceScope">上传资料</el-button>
                </el-upload>
                <el-select v-model="uploadSourceScope" placeholder="资料来源（必选）" style="width: 160px" aria-label="资料来源">
                    <el-option label="老师提供" value="TEACHER" />
                    <el-option label="自己找的" value="SELF" />
                </el-select>
                <el-select v-model="uploadSourceType" style="width: 170px" aria-label="资料类型">
                    <el-option label="AI 自动识别类型" value="AUTO" />
                    <el-option label="课件" value="LECTURE" />
                    <el-option label="作业" value="ASSIGNMENT" />
                    <el-option label="实验" value="LAB" />
                    <el-option label="复习提纲" value="REVIEW" />
                    <el-option label="教学大纲" value="SYLLABUS" />
                    <el-option label="教材" value="TEXTBOOK" />
                </el-select>
                <el-select v-model="uploadChapterId" style="width: 190px" aria-label="上传章节">
                    <el-option label="自动识别章节（推荐）" :value="0" />
                    <el-option v-for="c in chapters" :key="c.id" :label="c.title" :value="c.id" />
                </el-select>
                <el-input v-model="materialKeyword" placeholder="搜索资料" clearable style="width: 180px; margin-left: auto" />
            </div>
            <p class="muted mb-2">上传前先选资料来源：老师提供的大纲/作业/实验/PPT 会进入自动学习内容，自己找的资料不自动出题。支持 pdf / ppt / doc / 图片，单个不超过 50MB；不选类型时由 AI 自动识别类型，不指定章节时解析后自动拆章并抽知识点。</p>
            <div v-if="failedMaterialDetails.length" class="mb-2 rounded-md bg-warn-soft px-3 py-2 text-xs text-warn">
                <div class="flex flex-wrap items-center gap-2">
                    <span>有 {{ failedMaterialDetails.length }} 份资料处理失败（解析 {{ parseFailedCount }} · 知识点抽取 {{ failedKnowledgeMaterials.length }}）。</span>
                    <button v-if="failedKnowledgeMaterials.length" type="button" class="font-medium text-brand underline" :disabled="retryingFailedKnowledge" @click="retryAllFailedKnowledge">
                        {{ retryingFailedKnowledge ? '提交中…' : '重试全部失败知识点' }}
                    </button>
                </div>
                <details class="mt-1">
                    <summary class="cursor-pointer">查看失败原因</summary>
                    <ul class="mt-1 max-h-40 space-y-1 overflow-auto">
                        <li v-for="item in failedMaterialDetails" :key="item.key">
                            {{ item.title }}：{{ item.stage }}失败{{ item.error ? ' — ' + item.error : '' }}
                        </li>
                    </ul>
                </details>
            </div>
            <div v-if="materials.length" class="material-cards">
                <button v-for="m in filteredMaterials" :key="m.id" type="button" class="material-card" @click="preview(m)">
                    <span class="material-file-type">{{ String(m.fileType || 'FILE').toUpperCase() }}</span>
                    <span class="material-card-body">
                        <strong>{{ m.title }}</strong>
                        <small>{{ materialSourceTypeLabel(m.sourceType) }} · 知识点：{{ knowledgeLabel(m) }}</small>
                    </span>
                </button>
            </div>
            <el-table :data="filteredMaterials" size="small" border>
                <el-table-column prop="title" label="名称" show-overflow-tooltip />
                <el-table-column prop="fileType" label="格式" width="80" />
                <el-table-column label="资料类型" width="100">
                    <template #default="{ row }">
                        <el-tag size="small" effect="plain">{{ materialSourceTypeLabel(row.sourceType) }}</el-tag>
                    </template>
                </el-table-column>
                <el-table-column label="解析" width="90">
                    <template #default="{ row }">
                        <el-tag size="small" :type="parseTagType(row.id)">{{ parseLabel(row.id) }}</el-tag>
                    </template>
                </el-table-column>
                <el-table-column label="知识点" width="90">
                    <template #default="{ row }">
                        <el-tag size="small" :type="knowledgeTagType(row)">{{ knowledgeLabel(row) }}</el-tag>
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

        <el-drawer v-model="knowledgeDetailVisible" :with-header="false" size="600px">
            <div v-if="knowledgeDetail" class="space-y-4 p-1">
                <header class="flex items-start justify-between gap-3 border-b border-line-soft pb-3">
                    <div>
                        <h2 class="text-lg font-semibold text-ink-strong">{{ knowledgeDetail.name }}</h2>
                        <p class="mt-1 text-xs text-ink-muted">{{ activeChapter?.title || '未归属章节' }} · 重要度 {{ knowledgeDetail.importance || '—' }}<template v-if="knowledgeDetail.pageNo"> · 第 {{ knowledgeDetail.pageNo }} 页</template></p>
                    </div>
                    <button type="button" class="text-sm text-ink-muted" @click="knowledgeDetailVisible = false">关闭</button>
                </header>
                <section>
                    <h3 class="text-sm font-medium text-ink">原文依据</h3>
                    <p v-if="knowledgeDetailLoading" class="mt-2 text-xs text-ink-muted">加载中…</p>
                    <p v-else-if="!knowledgeDetailEvidence.length" class="mt-2 rounded-lg bg-surface-2 px-3 py-2 text-xs text-ink-muted">暂无原文依据，可上传资料并解析/抽取知识点。</p>
                    <div v-else class="mt-2 space-y-2">
                        <article v-for="ev in knowledgeDetailEvidence" :key="ev.knowledgeId + '-' + ev.pageNo + '-' + ev.quote" class="rounded-lg border border-line-soft bg-reader p-3">
                            <p class="text-xs text-ink-muted">{{ materialTitle(ev.materialId) }} · 第 {{ ev.pageNo }} 页</p>
                            <p class="mt-1 text-sm leading-relaxed text-ink">{{ ev.quote }}</p>
                        </article>
                    </div>
                </section>
                <section>
                    <h3 class="text-sm font-medium text-ink">相关题目（{{ knowledgeDetailQuestions.length }}）</h3>
                    <p v-if="!knowledgeDetailQuestions.length" class="mt-2 text-xs text-ink-muted">这个知识点暂时还没有已入库题目。</p>
                    <div v-else class="mt-2 space-y-2">
                        <article v-for="q in knowledgeDetailQuestions" :key="q.id" class="rounded-lg border border-line-soft p-3">
                            <span class="rounded-full bg-brand-soft px-2 py-0.5 text-xs text-ink-blue">{{ questionTypeLabel(q.type) }}</span>
                            <p class="mt-2 text-sm leading-relaxed text-ink">{{ q.stem }}</p>
                        </article>
                    </div>
                    <button v-if="knowledgeDetailQuestions.length" type="button" class="mt-2 text-xs text-brand hover:underline" @click="goKnowledgeQuestions">去题库查看全部相关题目 →</button>
                </section>
            </div>
        </el-drawer>
    </div>
</template>

<script setup lang="ts">
import { BookOpenIcon } from '@lucide/vue';
import LoadError from '@/components/load-error.vue';
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import type { GenerationPlan } from '@/api/types';
import { chainKindLabel, knowledgeTypeLabel, materialSourceTypeLabel, questionTypeLabel } from '@/utils/labels';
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
    getKnowledgeByCourse,
    getKnowledgeEvidence,
    getQuestions,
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
    retryFailedKnowledge,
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
const courseKnowledges = ref<any[]>([]);
const knowledgeDetailVisible = ref(false);
const knowledgeDetail = ref<any>(null);
const knowledgeDetailEvidence = ref<any[]>([]);
const knowledgeDetailQuestions = ref<any[]>([]);
const knowledgeDetailLoading = ref(false);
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
const uploadSourceType = ref('AUTO');
const uploadChapterId = ref<number>(0);
const uploadSourceScope = ref('');
const retryingFailedKnowledge = ref(false);
let parseToken = 0;
const chapterTitle = ref('');
const chapterKeyword = ref('');
const materialKeyword = ref('');
const assessment = ref<any>(null);
const assessmentLoading = ref(false);

const activeChapter = ref<any>(null);
const chapterPinned = ref(false);
const knowledges = ref<any[]>([]);
const chains = ref<any[]>([]);
const chainSummary = ref<any>({});
const chainLoading = ref(false);
const chainCoverage = ref<Record<number, number>>({});
const coveredChainCount = computed(() => Object.values(chainCoverage.value).filter((v) => v > 0).length);
const failedKnowledgeMaterials = computed(() =>
    materials.value.filter((m: any) => knowledgeStatuses.value[m.id]?.status === 'FAILED')
);
const parseFailedCount = computed(() =>
    materials.value.filter((m: any) => parseStatuses.value[m.id]?.status === 'FAILED').length
);
const failedMaterialDetails = computed(() => {
    const details: any[] = [];
    for (const material of materials.value) {
        const parse = parseStatuses.value[material.id];
        const knowledge = knowledgeStatuses.value[material.id];
        if (parse?.status === 'FAILED') {
            details.push({ key: `${material.id}-parse`, title: material.title, stage: '解析', error: parse.error || '' });
        } else if (knowledge?.status === 'FAILED') {
            details.push({ key: `${material.id}-knowledge`, title: material.title, stage: '知识点抽取', error: knowledge.error || '' });
        }
    }
    return details;
});
const supportsKnowledgeExtraction = (sourceType?: string | null) =>
    !['ASSIGNMENT', 'LAB'].includes(String(sourceType || 'LECTURE').toUpperCase());
const filteredChapters = computed(() => {
    const keyword = chapterKeyword.value.trim().toLowerCase();
    if (!keyword) return chapters.value;
    return chapters.value.filter((chapter: any) => String(chapter.title || '').toLowerCase().includes(keyword));
});
const filteredMaterials = computed(() => {
    const keyword = materialKeyword.value.trim().toLowerCase();
    if (!keyword) return materials.value;
    return materials.value.filter((material: any) =>
        `${material.title || ''} ${materialSourceTypeLabel(material.sourceType)} ${material.fileType || ''}`
            .toLowerCase().includes(keyword)
    );
});
const statusSummary = computed(() => {
    const parse = { none: 0, pending: 0, running: 0, failed: 0, success: 0 };
    const knowledge = { none: 0, pending: 0, running: 0, failed: 0, success: 0, excluded: 0 };
    for (const material of materials.value) {
        const parseStatus = String(parseStatuses.value[material.id]?.status || 'NONE').toUpperCase();
        const knowledgeStatus = String(knowledgeStatuses.value[material.id]?.status || 'NONE').toUpperCase();
        const parseKey = parseStatus === 'PENDING' ? 'pending'
            : parseStatus === 'RUNNING' ? 'running'
                : parseStatus === 'FAILED' ? 'failed'
                    : parseStatus === 'SUCCESS' ? 'success' : 'none';
        const knowledgeKey = knowledgeStatus === 'PENDING' ? 'pending'
            : knowledgeStatus === 'RUNNING' ? 'running'
                : knowledgeStatus === 'FAILED' ? 'failed'
                    : knowledgeStatus === 'SUCCESS' ? 'success'
                        : supportsKnowledgeExtraction(material.sourceType) ? 'none' : 'excluded';
        parse[parseKey] += 1;
        knowledge[knowledgeKey] += 1;
    }
    return { parse, knowledge };
});
const hasPendingStatus = computed(() =>
    statusSummary.value.parse.pending + statusSummary.value.parse.running
    + statusSummary.value.knowledge.pending + statusSummary.value.knowledge.running > 0
);
const refreshStatusNow = async () => {
    await refreshParseStatuses();
};
const retryAllFailedKnowledge = async () => {
    if (!current.value || retryingFailedKnowledge.value) return;
    retryingFailedKnowledge.value = true;
    try {
        const result: any = await retryFailedKnowledge(current.value.id);
        ElMessage.success(`已重新提交 ${result?.retried ?? 0} 份失败资料${result?.skipped ? `，跳过 ${result.skipped} 份（缺少章节）` : ''}`);
        await refreshParseStatuses();
    } catch (error: any) {
        ElMessage.error(error?.message || '重试失败资料失败');
    } finally {
        retryingFailedKnowledge.value = false;
    }
};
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
const typeCount = (type: string) => courseKnowledges.value.filter((k: any) => String(k.type || '').toUpperCase() === type).length;
const knowledgeMaterialCount = computed(() => new Set(courseKnowledges.value.map((k: any) => k.materialId).filter(Boolean)).size);
const materialTitle = (id?: number | null) => materials.value.find((m: any) => m.id === id)?.title || '资料';

const reloadChapters = async () => {
    loadError.value = '';
    try {
        const data: any = await getCourses({ page: 1, size: 100 });
        courses.value = data.records || [];
        const wanted = Number(route.query.courseId || 0);
        const row = courses.value.find((c: any) => c.id === wanted) || courses.value[0];
        if (row) await openDetail(row);
    } catch (error: any) {
        loadError.value = error?.message || '课程加载失败';
    }
};

const switchCourse = async (id: number) => {
    const row = courses.value.find((c: any) => c.id === id);
    if (!row) return;
    router.replace({ path: '/chapters', query: { courseId: String(id) } });
    await openDetail(row);
};

const openKnowledgeDetail = async (row: any) => {
    knowledgeDetail.value = row;
    knowledgeDetailEvidence.value = [];
    knowledgeDetailQuestions.value = [];
    knowledgeDetailVisible.value = true;
    knowledgeDetailLoading.value = true;
    try {
        const [evidence, page] = await Promise.all([
            getKnowledgeEvidence(current.value.id).catch(() => []),
            getQuestions({ page: 1, size: 20, courseId: current.value.id, knowledgeId: row.id }).catch(() => ({ records: [] }))
        ]);
        knowledgeDetailEvidence.value = (evidence || []).filter((ev: any) => Number(ev.knowledgeId) === Number(row.id));
        knowledgeDetailQuestions.value = page?.records || [];
    } finally {
        knowledgeDetailLoading.value = false;
    }
};

const goKnowledgeQuestions = () => {
    if (!current.value || !knowledgeDetail.value) return;
    router.push({ path: '/questions', query: { courseId: String(current.value.id), knowledgeId: String(knowledgeDetail.value.id) } });
};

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
    uploadChapterId.value = 0;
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

const knowledgeLabel = (material: any) => {
    const id = material?.id;
    const status = knowledgeStatuses.value[id]?.status;
    if (status === 'SUCCESS') return '已抽取';
    if (status === 'RUNNING') return '抽取中';
    if (status === 'PENDING') return '排队中';
    if (status === 'FAILED') return '失败';
    return supportsKnowledgeExtraction(material?.sourceType) ? '未开始' : '不自动抽取';
};

const knowledgeTagType = (material: any) => {
    const status = knowledgeStatuses.value[material?.id]?.status;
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
                await loadDetail();
                const uploaded = materials.value.find((m) => m.id === materialId);
                const targetChapterId = uploaded?.chapterId || chapterId;
                const recognized = `已自动识别为${materialSourceTypeLabel(uploaded?.sourceType)}`;
                if (!uploaded || !supportsKnowledgeExtraction(uploaded.sourceType) || !targetChapterId) {
                    ElMessage.success(`资料解析完成，${recognized}，不自动抽取知识点`);
                    return;
                }
                ElMessage.success(`资料解析完成，${recognized}，正在自动抽取知识点`);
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
        if (current.value && hasPendingStatus.value) {
            refreshParseStatuses();
        }
        if (current.value && (!plan.value || ['PENDING', 'RUNNING'].includes(plan.value.status))) {
            loadPlan();
        }
    }, 5000);
});
onBeforeUnmount(() => {
    if (planTimer) clearInterval(planTimer);
});

const loadDetail = async () => {
    const [chapterRows, materialRows, knowledgeRows] = await Promise.all([
        getChapters(current.value.id),
        getMaterials(current.value.id),
        getKnowledgeByCourse(current.value.id).catch(() => [])
    ]);
    chapters.value = chapterRows;
    materials.value = materialRows;
    courseKnowledges.value = knowledgeRows || [];
    if (chapters.value.length) {
        const chapterHasKnowledge = (chapterId?: number) =>
            !!chapterId && courseKnowledges.value.some((k: any) => k.chapterId === chapterId);
        const currentExists = !!activeChapter.value && chapters.value.some((c: any) => c.id === activeChapter.value.id);
        const knowledgeChapter = chapters.value.find((c: any) => chapterHasKnowledge(c.id));
        const currentEmpty = !currentExists || !chapterHasKnowledge(activeChapter.value?.id);
        const shouldSwitch = !currentExists || (!chapterPinned.value && currentEmpty && knowledgeChapter);
        if (shouldSwitch) {
            activeChapter.value = (!chapterPinned.value && knowledgeChapter) || chapters.value[0];
            knowledges.value = await getKnowledgeByChapter(activeChapter.value.id);
            await loadChains();
        }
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
    // 未指定章节时由解析任务自动识别并拆章；学生无须先熟悉章节。
    const chapterId = uploadChapterId.value || undefined;
    const formData = new FormData();
    formData.append('courseId', String(current.value.id));
    formData.append('sourceScope', uploadSourceScope.value);
    if (chapterId) formData.append('chapterId', String(chapterId));
    if (uploadSourceType.value && uploadSourceType.value !== 'AUTO') formData.append('sourceType', uploadSourceType.value);
    formData.append('file', options.file);
    const materialId = await uploadMaterial(formData);
    ElMessage.success('上传成功，正在解析并自动识别资料类型与章节');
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
    await loadPlan();
};

const removeMaterial = async (row: any) => {
    await deleteMaterial(row.id);
    ElMessage.success('已删除');
    await loadDetail();
};

onMounted(async () => {
    await reloadChapters();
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

.chapters-page {
    min-width: 0;
}
.knowledge-map {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
    gap: 8px;
    margin-top: 10px;
}
.knowledge-node {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    gap: 4px;
    border: 1px solid var(--sl-border);
    border-radius: 10px;
    padding: 10px 12px;
    text-align: left;
    background: var(--sl-surface);
    cursor: pointer;
    transition: border-color 150ms, box-shadow 150ms, transform 150ms;
}
.knowledge-node:hover {
    border-color: var(--sl-brand);
    box-shadow: 0 4px 14px rgba(18, 99, 78, 0.10);
    transform: translateY(-1px);
}
.knowledge-node-type {
    border-radius: 999px;
    padding: 1px 7px;
    font-size: 11px;
    color: var(--sl-brand);
    background: var(--sl-brand-soft);
}
.knowledge-node.type-case .knowledge-node-type { color: #9a5b13; background: #fff4df; }
.knowledge-node.type-skill .knowledge-node-type { color: #315d9a; background: #edf4ff; }
.knowledge-node-name {
    color: var(--sl-ink);
    font-size: 13px;
    font-weight: 600;
    line-height: 1.45;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
}
.knowledge-node-meta { color: var(--sl-ink-muted); font-size: 11px; }
.material-cards {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(230px, 1fr));
    gap: 8px;
    margin: 10px 0;
}
.material-card {
    display: flex;
    align-items: center;
    gap: 10px;
    border: 1px solid var(--sl-border);
    border-radius: 10px;
    padding: 10px;
    text-align: left;
    background: var(--sl-surface);
    cursor: pointer;
}
.material-card:hover { border-color: var(--sl-brand); }
.material-file-type {
    display: grid;
    place-items: center;
    min-width: 44px;
    height: 32px;
    border-radius: 7px;
    background: var(--sl-surface-2);
    color: var(--sl-brand);
    font-size: 10px;
    font-weight: 700;
}
.material-card-body { display: flex; min-width: 0; flex: 1; flex-direction: column; gap: 3px; }
.material-card-body strong { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; color: var(--sl-ink); }
.material-card-body small { color: var(--sl-ink-muted); font-size: 11px; }
</style>
