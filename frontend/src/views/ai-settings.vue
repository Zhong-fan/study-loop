<template>
    <div class="ai-settings mx-auto max-w-5xl space-y-5">
        <header class="flex flex-wrap items-end justify-between gap-3">
            <div>
                <h1 class="text-xl font-semibold text-ink-strong">AI 配置</h1>
                <p class="mt-1 text-sm text-ink-muted">用你自己的模型解析资料、生成知识点和题目；未配置时使用本机环境变量。</p>
            </div>
            <button type="button" class="rounded-md border border-line px-4 py-2 text-sm text-ink hover:bg-surface-2" @click="newProfile">
                新建方案
            </button>
        </header>

        <section class="model-status rounded-xl border border-line bg-surface p-4">
            <div class="flex flex-wrap items-center justify-between gap-3">
                <div>
                    <div class="text-sm font-medium text-ink">
                        当前使用：{{ status?.source || '读取中' }}
                    </div>
                    <div class="mt-1 text-xs text-ink-muted">
                        {{ status?.model || '未配置模型' }} · {{ status?.baseUrl || '未配置地址' }}
                    </div>
                </div>
                <div class="flex items-center gap-2 text-xs">
                    <span :class="status?.usable ? 'text-success' : 'text-danger'">
                        {{ status?.usable ? '可用' : '不可用' }}
                    </span>
                    <span v-if="status?.keySet" class="text-ink-muted">Key 已设置</span>
                </div>
            </div>
            <p v-if="!profiles.length" class="mt-3 rounded-md bg-surface-2 px-3 py-2 text-xs text-ink-muted">
                你还没有自己的方案。未配置个人方案时，AI 服务只读取本机环境变量。
            </p>
        </section>

        <div class="grid gap-5 lg:grid-cols-[1fr_1.1fr]">
            <section class="rounded-xl border border-line bg-surface p-4">
                <div class="mb-3 flex items-center justify-between">
                    <h2 class="text-sm font-semibold text-ink">我的方案</h2>
                    <span class="text-xs text-ink-muted">{{ profiles.length }} 个</span>
                </div>
                <p v-if="!profiles.length" class="py-8 text-center text-sm text-ink-muted">暂无自有方案</p>
                <div v-for="item in profiles" :key="item.id" class="mb-2 rounded-lg border border-line-soft p-3 last:mb-0">
                    <div class="flex items-center justify-between gap-2">
                        <div class="min-w-0">
                            <div class="truncate text-sm font-medium text-ink">
                                {{ item.name }}
                                <span v-if="item.active" class="ml-1 text-xs text-success">启用中</span>
                            </div>
                            <div class="mt-1 truncate text-xs text-ink-muted">{{ item.model }} · {{ item.baseUrl }}</div>
                        </div>
                        <div class="flex shrink-0 gap-2 text-xs">
                            <button type="button" class="text-brand hover:underline" @click="editProfile(item)">编辑</button>
                            <button v-if="!item.active" type="button" class="text-brand hover:underline" @click="activate(item)">启用</button>
                            <button type="button" class="text-danger hover:underline" @click="remove(item)">删除</button>
                        </div>
                    </div>
                </div>
            </section>

            <section class="rounded-xl border border-line bg-surface p-4">
                <h2 class="text-sm font-semibold text-ink">{{ form.id ? '编辑方案' : '新建方案' }}</h2>
                <el-form label-position="top" class="mt-3">
                    <el-form-item label="名称">
                        <el-input v-model="form.name" placeholder="例如：我的方案" />
                    </el-form-item>
                    <el-form-item label="Base URL">
                        <el-input v-model="form.baseUrl" placeholder="https://.../v1" />
                    </el-form-item>
                    <el-form-item label="模型">
                        <div class="flex w-full gap-2">
                            <el-select v-model="form.model" filterable allow-create class="flex-1" placeholder="选择或输入模型名">
                                <el-option v-for="m in modelOptions" :key="m" :label="m" :value="m" />
                            </el-select>
                            <el-button :loading="loadingModels" @click="pullModels">拉取模型</el-button>
                        </div>
                    </el-form-item>
                    <el-form-item label="API Key">
                        <el-input v-model="form.apiKey" type="password" show-password :placeholder="form.id ? '留空表示不修改' : '粘贴你的 Key'" />
                    </el-form-item>
                    <div class="mb-3 flex items-center gap-2 text-xs text-ink-muted">
                        <el-switch v-model="form.enabled" />
                        启用此方案
                        <span class="ml-2">Key 只会加密保存在你的账号下</span>
                    </div>
                    <div class="flex flex-wrap gap-2">
                        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
                        <el-button :loading="testing" @click="test">测试连接</el-button>
                        <el-button v-if="form.id" @click="newProfile">取消编辑</el-button>
                    </div>
                    <p v-if="testResult" class="mt-3 rounded-md bg-surface-2 px-3 py-2 text-xs" :class="testResult.ok ? 'text-success' : 'text-danger'">
                        {{ testResult.ok ? `连接成功，${testResult.latencyMs} ms` : testResult.message }}
                    </p>
                </el-form>
            </section>
        </div>
    </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import {
    activateAiProfile,
    createAiProfile,
    deleteAiProfile,
    getAiConfig,
    getAiModels,
    getAiProfiles,
    getAiStatus,
    testAiConfig,
    updateAiProfile
} from '@/api';
import type { AiProfile, AiStatus } from '@/api/types';

const status = ref<AiStatus | null>(null);
const profiles = ref<AiProfile[]>([]);
const modelOptions = ref<string[]>([]);
const loadingModels = ref(false);
const saving = ref(false);
const testing = ref(false);
const testResult = ref<{ ok: boolean; latencyMs?: number; message?: string } | null>(null);
const form = reactive({
    id: null as number | null,
    name: '',
    baseUrl: '',
    model: '',
    apiKey: '',
    enabled: true
});

const load = async () => {
    status.value = await getAiStatus();
    profiles.value = await getAiProfiles();
    if (!form.baseUrl) form.baseUrl = status.value.baseUrl || '';
    if (!form.model) form.model = status.value.model || '';
    if (!modelOptions.value.length && status.value.model) modelOptions.value = [status.value.model];
};

const newProfile = () => {
    form.id = null;
    form.name = '';
    form.baseUrl = status.value?.baseUrl || '';
    form.model = status.value?.model || '';
    form.apiKey = '';
    form.enabled = true;
    testResult.value = null;
};

const editProfile = (item: AiProfile) => {
    form.id = item.id;
    form.name = item.name;
    form.baseUrl = item.baseUrl;
    form.model = item.model;
    form.apiKey = '';
    form.enabled = item.enabled;
    testResult.value = null;
};

const save = async () => {
    if (!form.baseUrl.trim() || !form.model.trim()) {
        ElMessage.warning('先填写 Base URL 和模型');
        return;
    }
    if (!form.id && !form.apiKey.trim()) {
        ElMessage.warning('新方案需要 API Key；未配置时使用本机环境变量');
        return;
    }
    saving.value = true;
    try {
        const payload = {
            name: form.name || '我的方案',
            baseUrl: form.baseUrl.trim(),
            model: form.model.trim(),
            apiKey: form.apiKey.trim() || undefined,
            enabled: form.enabled
        };
        if (form.id) {
            await updateAiProfile(form.id, payload);
        } else {
            const created = await createAiProfile(payload);
            form.id = created.id;
        }
        ElMessage.success('已保存');
        await load();
    } finally {
        saving.value = false;
    }
};

const activate = async (item: AiProfile) => {
    await activateAiProfile(item.id);
    ElMessage.success('已启用');
    await load();
};

const remove = async (item: AiProfile) => {
    await ElMessageBox.confirm(`删除方案「${item.name}」？`, '删除方案', { type: 'warning' });
    await deleteAiProfile(item.id);
    if (form.id === item.id) newProfile();
    ElMessage.success('已删除');
    await load();
};

const test = async () => {
    testing.value = true;
    testResult.value = null;
    try {
        const result = await testAiConfig({
            baseUrl: form.baseUrl.trim(),
            model: form.model.trim(),
            apiKey: form.apiKey.trim() || undefined,
            id: form.id || undefined
        });
        testResult.value = result as any;
        if (!(result as any).ok) ElMessage.error((result as any).message || '连接失败');
    } finally {
        testing.value = false;
    }
};

const pullModels = async () => {
    loadingModels.value = true;
    try {
        const result = await getAiModels({
            baseUrl: form.baseUrl.trim(),
            apiKey: form.apiKey.trim() || undefined,
            id: form.id || undefined
        });
        modelOptions.value = result.models;
        if (!form.model && result.models.length) form.model = result.models[0];
        ElMessage.success(`拉取到 ${result.models.length} 个模型`);
    } finally {
        loadingModels.value = false;
    }
};

onMounted(load);
</script>
