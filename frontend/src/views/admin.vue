<template>
    <div class="space-y-4">
        <section class="rounded-xl border border-line bg-surface">
            <header class="flex flex-wrap items-center justify-between gap-2 border-b border-line-soft px-4 py-3">
                <h1 class="text-sm font-medium text-ink">用户管理</h1>
                <button type="button" class="rounded-md border border-line px-3 py-1.5 text-xs text-ink hover:bg-surface-2" @click="load">刷新</button>
            </header>

            <div v-if="!isAdmin" class="m-4 rounded-lg border border-warn bg-warn-soft p-4 text-sm text-warn">
                当前账号不是管理员，看不到用户列表。管理员由服务启动配置创建。
            </div>

            <div v-else class="overflow-x-auto">
                <p class="border-b border-line-soft px-4 py-2 text-xs text-ink-muted md:hidden">左右滑动查看完整表格与操作</p>
                <table class="min-w-[820px] w-full whitespace-nowrap text-left text-sm">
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
                                <button v-if="row.id !== me.id" type="button" class="mr-2 text-xs text-brand hover:underline" @click="changeRole(row)">
                                    {{ row.role === 'ADMIN' ? '设为学员' : '设为管理员' }}
                                </button>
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
import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { activateAiProfile, createAiProfile, deleteAiProfile, getAiConfig, getAiModels, getAiProfiles, getUsers, setUserRole, setUserStatus, testAiConfig, updateAiProfile } from '@/api';

const router = useRouter();
const users = ref<any[]>([]);
const me = JSON.parse(localStorage.getItem('user') || '{}');

const modelOptions = ref<string[]>([
    'deepseek-v4-1-flash',
    'deepseek-chat',
    'deepseek-reasoner',
    'gpt-4o-mini',
    'qwen-plus'
]);

const profiles = ref<any[]>([]);
const ai = reactive<any>({ id: null, name: '', active: false, enabled: true, baseUrl: '', model: '', apiKey: '', keySet: false, source: '', updatedAt: '', updatedBy: null });
const aiSaving = ref(false);
const aiTesting = ref(false);
const modelsLoading = ref(false);
const aiTest = ref<any>(null);

const activeProfileName = computed(() => {
    const active = profiles.value.find((p) => p.active);
    return active?.name || ai.name || '环境变量';
});

const applyProfile = (data: any) => {
    Object.assign(ai, data, { apiKey: '', source: data.source || '数据库' });
    aiTest.value = null;
};

const refreshProfiles = async () => {
    profiles.value = await getAiProfiles();
};

const loadAi = async () => {
    const [list, current] = await Promise.all([getAiProfiles(), getAiConfig()]);
    profiles.value = list || [];
    if (profiles.value.length) {
        applyProfile(profiles.value.find((p) => p.active) || profiles.value[0]);
    } else {
        Object.assign(ai, current, { id: null, name: '环境变量', active: false, apiKey: '' });
    }
};

const selectProfile = (id: number) => {
    const profile = profiles.value.find((p) => p.id === id);
    if (profile) {
        applyProfile(profile);
    }
};



const newProfile = () => {
    const base = profiles.value.find((p) => p.id === ai.id);
    Object.assign(ai, {
        id: null,
        name: '新方案',
        active: false,
        enabled: true,
        baseUrl: base?.baseUrl || ai.baseUrl || '',
        model: base?.model || ai.model || '',
        apiKey: '',
        keySet: false,
        source: '未保存',
        updatedAt: '',
        updatedBy: null
    });
    aiTest.value = null;
};

const saveAi = async () => {
    aiSaving.value = true;
    try {
        const payload = {
            name: ai.name,
            enabled: ai.enabled,
            baseUrl: ai.baseUrl,
            model: ai.model,
            apiKey: ai.apiKey || undefined
        };
        const data = ai.id ? await updateAiProfile(ai.id, payload) : await createAiProfile(payload);
        await refreshProfiles();
        const selected = profiles.value.find((p) => p.id === data.id) || data;
        applyProfile(selected);
        ElMessage.success('方案已保存');
    } finally {
        aiSaving.value = false;
    }
};

const activateSelected = async () => {
    if (!ai.id) return;
    const data = await activateAiProfile(ai.id);
    await refreshProfiles();
    applyProfile(data);
    ElMessage.success('已启用该方案');
};

const deleteSelected = async () => {
    if (!ai.id) return;
    await ElMessageBox.confirm('删除这套 AI 配置方案？', '提示', { type: 'warning' });
    await deleteAiProfile(ai.id);
    await loadAi();
    ElMessage.success('已删除');
};

const fetchModels = async () => {
    modelsLoading.value = true;
    try {
        const data = await getAiModels({
            id: ai.id || undefined,
            enabled: ai.enabled,
            baseUrl: ai.baseUrl,
            apiKey: ai.apiKey || undefined
        });
        const list = Array.isArray(data?.models) ? data.models : [];
        if (!list.length) {
            ElMessage.warning('接口没有返回模型');
            return;
        }
        modelOptions.value = Array.from(new Set([...modelOptions.value, ...list]));
        ElMessage.success(`已获取 ${list.length} 个模型，可在下拉里选择`);
    } catch (error: any) {
        ElMessage.error(error?.message || '获取模型列表失败');
    } finally {
        modelsLoading.value = false;
    }
};

const testAi = async () => {
    aiTesting.value = true;
    try {
        aiTest.value = await testAiConfig({
            id: ai.id || undefined,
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

const changeRole = async (row: any) => {
    const next = row.role === 'ADMIN' ? 'STUDENT' : 'ADMIN';
    const label = next === 'ADMIN' ? '设为管理员' : '设为学员';
    try {
        await ElMessageBox.confirm(`确定将 ${row.username} ${label}？旧 token 会立即失效。`, '修改角色', { type: 'warning' });
    } catch {
        return;
    }
    await setUserRole(row.id, next);
    ElMessage.success('角色已更新，对方需要重新登录');
    load();
};

const toggle = async (row: any) => {
    await setUserStatus(row.id, row.deleted === 0 ? 1 : 0);
    ElMessage.success('已更新');
    load();
};

onMounted(() => {
    load();
});
</script>

