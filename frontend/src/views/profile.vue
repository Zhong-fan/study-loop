<template>
    <div class="profile-page">
        <button type="button" class="profile-back" @click="router.back()">
            <ArrowLeftIcon class="size-4" />
            返回
        </button>

        <header class="profile-head">
            <div>
                <p class="eyebrow">ACCOUNT</p>
                <h1>个人资料</h1>
                <p class="sub">修改后刷新页面仍生效；用户名不可修改。</p>
            </div>
        </header>

        <LoadError v-if="loadError" :message="loadError" @retry="load" />

        <section v-else class="profile-card">
            <div class="avatar-wrap">
                <div class="avatar">
                    <img v-if="form.avatar" :src="form.avatar" alt="头像" />
                    <span v-else>{{ (form.nickname || form.username || '?').slice(0, 1) }}</span>
                </div>
                <label class="avatar-upload">
                    上传头像
                    <input type="file" accept="image/jpeg,image/png" @change="onAvatar" />
                </label>
            </div>

            <el-form :model="form" label-width="84px" class="profile-form" @submit.prevent>
                <el-form-item label="用户名">
                    <el-input :model-value="form.username" disabled />
                </el-form-item>
                <el-form-item label="昵称">
                    <el-input v-model="form.nickname" maxlength="30" show-word-limit placeholder="1-30 个字符" />
                </el-form-item>
                <el-form-item label="邮箱">
                    <el-input v-model="form.email" placeholder="可选，用于账号联系" />
                </el-form-item>
                <el-form-item>
                    <button type="button" class="primary-button" :disabled="saving" @click="save">
                        {{ saving ? '保存中…' : '保存资料' }}
                    </button>
                </el-form-item>
            </el-form>
        </section>
    </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { ArrowLeftIcon } from '@lucide/vue';
import LoadError from '@/components/load-error.vue';
import { getProfile, updateProfile, uploadAvatar } from '@/api';

const router = useRouter();

const form = reactive<any>({
    userId: null,
    username: '',
    nickname: '',
    email: '',
    avatar: ''
});
const loadError = ref('');
const saving = ref(false);

const load = async () => {
    loadError.value = '';
    try {
        const data = await getProfile();
        Object.assign(form, data, { email: data.email || '', avatar: data.avatar || '' });
    } catch (error: any) {
        loadError.value = error?.message || '个人资料加载失败';
    }
};

const onAvatar = async (event: Event) => {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    try {
        const data = await uploadAvatar(file);
        form.avatar = data.avatar || '';
        const cachedAvatar = JSON.parse(localStorage.getItem('user') || '{}');
        localStorage.setItem('user', JSON.stringify({ ...cachedAvatar, avatar: form.avatar }));
        window.dispatchEvent(new Event('profile-updated'));
        ElMessage.success('头像已更新');
    } catch (error: any) {
        ElMessage.error(error?.message || '头像上传失败');
    } finally {
        input.value = '';
    }
};

const save = async () => {
    if (!form.nickname?.trim()) {
        ElMessage.warning('昵称不能为空');
        return;
    }
    saving.value = true;
    try {
        const data = await updateProfile({
            nickname: form.nickname.trim(),
            email: form.email || ''
        });
        Object.assign(form, data, { email: data.email || '', avatar: data.avatar || '' });
        const cached = JSON.parse(localStorage.getItem('user') || '{}');
        localStorage.setItem('user', JSON.stringify({
            ...cached,
            nickname: data.nickname,
            email: data.email || '',
            avatar: data.avatar || ''
        }));
        window.dispatchEvent(new Event('profile-updated'));
        ElMessage.success('已保存');
    } catch (error: any) {
        ElMessage.error(error?.message || '保存失败');
    } finally {
        saving.value = false;
    }
};

onMounted(load);
</script>

<style scoped>
.profile-page {
    width: min(100%, 760px);
    margin: 0 auto;
    padding: 12px 4px 40px;
}
.profile-back {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    color: var(--color-ink-muted);
    font-size: 14px;
    white-space: nowrap;
}
.profile-back:hover {
    color: var(--color-ink);
}
.eyebrow {
    color: var(--color-brand);
    font-size: 11px;
    font-weight: 700;
    letter-spacing: 0.16em;
}
.profile-head h1 {
    margin-top: 8px;
    color: var(--color-ink-strong);
    font-size: clamp(28px, 2.2vw, 40px);
    font-weight: 650;
    letter-spacing: -0.03em;
}
.sub {
    margin-top: 8px;
    color: var(--color-ink-muted);
    font-size: 14px;
}
.profile-card {
    display: flex;
    gap: 30px;
    margin-top: 28px;
    border: 1px solid var(--color-line);
    border-radius: 16px;
    background: var(--color-surface);
    padding: 28px;
}
.avatar-wrap {
    display: flex;
    width: 120px;
    flex: none;
    flex-direction: column;
    align-items: center;
    gap: 8px;
}
.avatar-upload {
    cursor: pointer;
    color: var(--color-brand);
    font-size: 12px;
    font-weight: 600;
}
.avatar-upload input {
    display: none;
}
.avatar-hint {
    color: var(--color-ink-subtle);
    font-size: 11px;
}
.avatar {
    display: grid;
    width: 82px;
    height: 82px;
    flex: none;
    place-items: center;
    overflow: hidden;
    border-radius: 50%;
    background: var(--color-brand-soft);
    color: var(--color-brand);
    font-size: 30px;
    font-weight: 700;
}
.avatar img {
    width: 100%;
    height: 100%;
    object-fit: cover;
}
.profile-form {
    width: min(100%, 460px);
}
.primary-button {
    height: 40px;
    padding: 0 22px;
    border: 0;
    border-radius: 9px;
    background: var(--color-brand);
    color: #fff;
    font-size: 14px;
    font-weight: 600;
    cursor: pointer;
    transition: opacity 150ms ease;
}
.primary-button:hover:not(:disabled) {
    opacity: 0.9;
}
.primary-button:disabled {
    cursor: not-allowed;
    opacity: 0.42;
}
@media (max-width: 640px) {
    .profile-card {
        flex-direction: column;
        padding: 20px;
    }
}
</style>
