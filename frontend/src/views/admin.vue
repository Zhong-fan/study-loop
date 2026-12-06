<template>
    <div class="space-y-4">
        <section v-if="isAdmin" class="rounded-xl border border-line bg-surface">
            <header class="flex flex-wrap items-center justify-between gap-2 border-b border-line-soft px-4 py-3">
                <h1 class="text-lg font-semibold text-ink-strong">AI 配置</h1>
                <span class="text-xs text-ink-muted">来源：{{ ai.source || '—' }}</span>
            </header>

            <div class="space-y-4 p-4">
                <div class="grid gap-2 sm:grid-cols-[100px_1fr] sm:items-center">
                    <label class="text-xs text-ink-muted">启用 AI</label>
                    <el-switch v-model="ai.enabled" />
                </div>
                <div class="grid gap-2 sm:grid-cols-[100px_1fr] sm:items-center">
                    <label class="text-xs text-ink-muted">Base URL</label>
                    <el-input v-model="ai.baseUrl" placeholder="https://api.deepseek.com/v1" />
                </div>
                <div class="grid gap-2 sm:grid-cols-[100px_1fr] sm:items-center">
                    <label class="text-xs text-ink-muted">模型</label>
                    <el-select v-model="ai.model" filterable allow-create default-first-option placeholder="选择或输入模型名" class="w-full">
                        <el-option v-for="m in modelOptions" :key="m" :label="m" :value="m" />
                    </el-select>
                </div>
                <div class="grid gap-2 sm:grid-cols-[100px_1fr] sm:items-center">
                    <label class="text-xs text-ink-muted">API Key</label>
                    <el-input v-model="ai.apiKey" type="password" show-password :placeholder="ai.keySet ? '已设置，留空表示不修改' : '尚未设置'" />
                </div>
                <div class="flex flex-wrap items-center gap-3 sm:pl-[112px]">
                    <button type="button" class="rounded-md border border-line px-3 py-1.5 text-xs text-ink hover:bg-surface-2 disabled:opacity-40" :disabled="aiTesting" @click="testAi">
                        {{ aiTesting ? '测试中…' : '测试连接' }}
                    </button>
                    <button type="button" class="rounded-md bg-brand px-3 py-1.5 text-xs text-white disabled:opacity-40" :disabled="aiSaving" @click="saveAi">
                        {{ aiSaving ? '保存中…' : '保存' }}
                    </button>
                    <span v-if="aiTest" class="text-xs" :class="aiTest.ok ? 'text-ok' : 'text-danger'">
                        {{ aiTest.ok ? `连接正常，耗时 ${aiTest.latencyMs}ms（${aiTest.model}）` : `失败：${aiTest.message}` }}
                    </span>
                </div>
                <p v-if="ai.updatedAt" class="text-xs text-ink-muted sm:pl-[112px]">最后修改：{{ ai.updatedAt }}（用户 {{ ai.updatedBy }}）</p>
            </div>
        </section>

        <section class="rounded-xl border border-line bg-surface">
            <header class="flex flex-wrap items-center justify-between gap-2 border-b border-line-soft px-4 py-3">
                <h1 class="text-sm font-medium text-ink">用户管理</h1>
                <button type="button" class="rounded-md border border-line px-3 py-1.5 text-xs text-ink hover:bg-surface-2" @click="load">刷新</button>
            </header>

            <div v-if="!isAdmin" class="m-4 rounded-lg border border-warn bg-warn-soft p-4 text-sm text-warn">
                当前账号不是管理员，看不到用户列表。管理员由服务启动配置创建。
            </div>

            <div v-else class="overflow-x-auto">
                <table class="w-full text-left text-sm">
                    <thead class="border-b border-line-soft bg-surface-2 text-xs text-ink-muted">
                        <tr>
                            <th class="px-4 py-2 font-medium">ID</th>
                            <th class="px-3 py-2 font-medium">用户名</th>
                            <th class="px-3 py-2 font-medium">昵称</th>
                            <th class="px-3 py-2 font-medium">角色</th>
                            <th class="px-3 py-2 font-medium">状态</th>
                            <th class="px-3 py-2 font-medium">注册时间</th>
                            <th class="px-3 py-2 font-medium">操作</th>
                        </tr>
                    </thead>
                    <tbody>
                        <tr v-for="row in users" :key="row.id" class="border-t border-line-soft">
                            <td class="px-4 py-3 text-xs text-ink-muted">{{ row.id }}</td>
                            <td class="px-3 py-3 text-ink">{{ row.username }}</td>
                            <td class="px-3 py-3 text-ink-muted">{{ row.nickname || '—' }}</td>
                            <td class="px-3 py-3">
                                <span class="rounded-full px-2 py-0.5 text-xs" :class="row.role === 'ADMIN' ? 'bg-danger-soft text-danger' : 'bg-surface-2 text-ink-muted'">{{ row.role }}</span>
                            </td>
                            <td class="px-3 py-3">
                                <span class="rounded-full px-2 py-0.5 text-xs" :class="row.deleted === 0 ? 'bg-ok-soft text-ok' : 'bg-surface-2 text-ink-muted'">{{ row.deleted === 0 ? '正常' : '已禁用' }}</span>
                            </td>
                            <td class="px-3 py-3 text-xs text-ink-muted">{{ row.createdAt }}</td>
                            <td class="px-3 py-3">
                                <button v-if="row.role !== 'ADMIN' && row.deleted === 0" type="button" class="mr-2 text-xs text-brand hover:underline" @click="enterContent(row)">进入内容空间</button>
                                <button v-if="row.role !== 'ADMIN'" type="button" class="text-xs hover:underline" :class="row.deleted === 0 ? 'text-danger' : 'text-brand'" @click="toggle(row)">
                                    {{ row.deleted === 0 ? '禁用' : '启用' }}
                                </button>
                                <span v-else class="text-xs text-ink-subtle">管理员不可禁用</span>
                            </td>
                        </tr>
                        <tr v-if="users.length === 0">
                            <td colspan="7" class="px-4 py-10 text-center text-sm text-ink-muted">还没有用户。</td>
                        </tr>
                    </tbody>
                </table>
            </div>
        </section>
    </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { getAiConfig, getUsers, saveAiConfig, setUserStatus, testAiConfig } from '@/api';

const router = useRouter();
const users = ref<any[]>([]);

const modelOptions = [
    'deepseek-v4-1-flash',
    'deepseek-chat',
    'deepseek-reasoner',
    'gpt-4o-mini',
    'qwen-plus'
];

const ai = reactive<any>({ enabled: true, baseUrl: '', model: '', apiKey: '', keySet: false, source: '', updatedAt: '', updatedBy: null });
const aiSaving = ref(false);
const aiTesting = ref(false);
const aiTest = ref<any>(null);

const loadAi = async () => {
    const data = await getAiConfig();
    Object.assign(ai, data, { apiKey: '' });
};

const saveAi = async () => {
    aiSaving.value = true;
    try {
        const data = await saveAiConfig({
            enabled: ai.enabled,
            baseUrl: ai.baseUrl,
            model: ai.model,
            apiKey: ai.apiKey || undefined
        });
        Object.assign(ai, data, { apiKey: '' });
        aiTest.value = null;
        ElMessage.success('已保存，立即生效');
    } finally {
        aiSaving.value = false;
    }
};

const testAi = async () => {
    aiTesting.value = true;
    try {
        aiTest.value = await testAiConfig({
            enabled: ai.enabled,
            baseUrl: ai.baseUrl,
            model: ai.model,
            apiKey: ai.apiKey || undefined
        });
    } finally {
        aiTesting.value = false;
    }
};

const stored = JSON.parse(localStorage.getItem('user') || '{}');
const isAdmin = stored.role === 'ADMIN';

const load = async () => {
    if (!isAdmin) {
        return;
    }
    users.value = await getUsers();
};

const enterContent = (row: any) => {
    localStorage.setItem('contentOwnerId', String(row.id));
    localStorage.setItem('contentOwnerName', row.nickname || row.username);
    router.push('/courses');
};

const toggle = async (row: any) => {
    await setUserStatus(row.id, row.deleted === 0 ? 1 : 0);
    ElMessage.success('已更新');
    load();
};

onMounted(() => {
    load();
    if (isAdmin) {
        loadAi();
    }
});
</script>
