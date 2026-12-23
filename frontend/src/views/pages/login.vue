<template>
    <main class="login-page">
        <div class="login-art" aria-hidden="true"></div>
        <section class="login-card">
            <div class="login-inner">
                <div class="wordmark"><BookOpenIcon aria-hidden="true" />CMMR</div>
                <h1>{{ registerMode ? '创建学习账号' : '欢迎回来' }}</h1>
                <div class="account-switch">
                    <button type="button" :aria-pressed="!registerMode" @click="switchMode(false)">登录</button>
                    <button type="button" :aria-pressed="registerMode" @click="switchMode(true)">注册</button>
                </div>
                <form class="flex flex-col gap-4" novalidate @submit.prevent="submit">
                    <div class="flex flex-col gap-1.5">
                        <Label for="username" class="text-xs text-ink-muted">用户名</Label>
                        <div class="relative">
                            <Input
                                id="username"
                                v-model.trim="form.username"
                                autocomplete="username"
                                placeholder="输入用户名"
                                class="bg-reader pr-10"
                            />
                            <button
                                v-if="remembered.length"
                                type="button"
                                class="account-menu-button"
                                aria-label="选择已记住的账号"
                                :aria-expanded="accountMenuOpen"
                                @click="accountMenuOpen = !accountMenuOpen"
                            >⌄</button>
                            <div v-if="accountMenuOpen" class="account-menu">
                                <button
                                    v-for="item in remembered"
                                    :key="item.username"
                                    type="button"
                                    class="account-menu-item"
                                    @click="pickAccount(item)"
                                >
                                    <span>{{ item.nickname || item.username }}</span>
                                    <small>{{ item.username }}{{ item.password ? ' · 已记住密码' : '' }}</small>
                                </button>
                            </div>
                        </div>
                    </div>

                    <div v-if="registerMode" class="flex flex-col gap-1.5">
                        <Label for="nickname" class="text-xs text-ink-muted">昵称（可留空）</Label>
                        <Input id="nickname" v-model.trim="form.nickname" placeholder="昵称" class="bg-reader" />
                    </div>

                    <div class="flex flex-col gap-1.5">
                        <Label for="password" class="text-xs text-ink-muted">密码</Label>
                        <Input
                            id="password"
                            v-model="form.password"
                            :type="showPassword ? 'text' : 'password'"
                            :autocomplete="registerMode ? 'new-password' : 'current-password'"
                            :placeholder="registerMode ? '至少 6 位，支持数字/字母/符号' : '输入密码'"
                            class="bg-reader"
                        />
                        <p v-if="registerMode" class="text-xs text-ink-subtle">
                            6–32 位，支持数字、英文字母及常用符号（如 ! @ # $ % ^ &amp; *）
                        </p>
                    </div>

                    <div v-if="registerMode" class="flex flex-col gap-1.5">
                        <Label for="confirm" class="text-xs text-ink-muted">确认密码</Label>
                        <Input
                            id="confirm"
                            v-model="form.confirm"
                            :type="showPassword ? 'text' : 'password'"
                            autocomplete="new-password"
                            placeholder="再输入一次"
                            class="bg-reader"
                        />
                    </div>

                    <div class="login-tools">
                        <label class="flex items-center gap-2 text-xs text-ink-muted">
                            <input v-model="rememberPassword" type="checkbox" class="size-3.5 accent-[var(--color-brand)]" />
                            在本机记住密码
                        </label>

                        <button
                            type="button"
                            class="text-xs text-ink-muted outline-none hover:text-ink"
                            @click="showPassword = !showPassword"
                        >
                            {{ showPassword ? '隐藏密码' : '显示密码' }}
                        </button>

                    </div>
                    <p v-if="errorMsg" class="rounded-md bg-danger-soft px-3 py-2 text-sm text-danger" role="alert">
                        {{ errorMsg }}
                    </p>

                    <Button type="submit" class="w-full" :disabled="loading">
                        {{ loading ? '处理中…' : registerMode ? '注册' : '登录' }}
                    </Button>
                </form>
            </div>
        </section>
    </main>
</template>

<script setup lang="ts">
import { BookOpenIcon } from '@lucide/vue';
import { onMounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { login, register } from '@/api';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

const router = useRouter();
const route = useRoute();
const loading = ref(false);
const showPassword = ref(false);
const errorMsg = ref('');
const remembered = ref<any[]>([]);
const selectedAccount = ref('');
const accountMenuOpen = ref(false);
const rememberPassword = ref(true);
const registerMode = ref(route.path === '/register');


const form = reactive({
    username: '',
    password: '',
    nickname: '',
    confirm: ''
});

watch(
    () => route.path,
    path => {
        registerMode.value = path === '/register';
        errorMsg.value = '';
        form.password = '';
        form.confirm = '';
    }
);

const ACCOUNT_KEY = 'remembered_accounts';

const encodePassword = (value: string) => btoa(encodeURIComponent(value));
const decodePassword = (value: string) => {
    try {
        return decodeURIComponent(atob(value));
    } catch {
        return '';
    }
};

const loadRemembered = () => {
    try {
        remembered.value = JSON.parse(localStorage.getItem(ACCOUNT_KEY) || '[]');
    } catch {
        remembered.value = [];
    }
    const last = remembered.value[0];
    if (last) {
        selectedAccount.value = last.username;
        form.username = last.username;
        form.password = last.password ? decodePassword(last.password) : '';
    }
};

const saveAccount = (data: any, password: string) => {
    const item = {
        username: data.username,
        nickname: data.nickname || data.username,
        password: rememberPassword.value && password ? encodePassword(password) : '',
        lastLogin: Date.now()
    };
    const rest = remembered.value.filter((a) => a.username !== item.username);
    remembered.value = [item, ...rest].slice(0, 8);
    localStorage.setItem(ACCOUNT_KEY, JSON.stringify(remembered.value));
};

const pickAccount = (account: any) => {
    if (!account) return;
    selectedAccount.value = account.username;
    form.username = account.username;
    form.password = account.password ? decodePassword(account.password) : '';
    accountMenuOpen.value = false;
    errorMsg.value = '';
};

const clearAccounts = () => {
    localStorage.removeItem(ACCOUNT_KEY);
    remembered.value = [];
    selectedAccount.value = '';
};

onMounted(loadRemembered);

const switchMode = (registering: boolean) => {
    router.push(registering ? '/register' : '/login');
};

const rememberUser = (data: any) => {
    localStorage.setItem('token', data.token);
    localStorage.setItem(
        'user',
        JSON.stringify({
            userId: data.userId,
            username: data.username,
            nickname: data.nickname,
            role: data.role || 'STUDENT'
        })
    );
};

const submit = async () => {
    errorMsg.value = '';
    if (!form.username || !form.password) {
        errorMsg.value = '请输入用户名和密码';
        return;
    }
    if (registerMode.value && form.password.length < 6) {
        errorMsg.value = '密码至少 6 位';
        return;
    }
    if (registerMode.value && form.password !== form.confirm) {
        errorMsg.value = '两次输入的密码不一致';
        return;
    }

    loading.value = true;
    try {
        if (registerMode.value) {
            await register({
                username: form.username,
                password: form.password,
                nickname: form.nickname || form.username
            });
            const data = await login({ username: form.username, password: form.password });
            rememberUser(data);
            saveAccount(data, form.password);
        } else {
            const data = await login({ username: form.username, password: form.password });
            rememberUser(data);
            saveAccount(data, form.password);
        }
        (document.activeElement as HTMLElement)?.blur();
        router.push('/dashboard');
    } catch (e: any) {
        errorMsg.value = e?.response?.data?.message || e?.message || '登录失败';
        if (selectedAccount.value && form.password) {
            const account = remembered.value.find((a) => a.username === selectedAccount.value);
            if (account?.password) {
                account.password = '';
                localStorage.setItem(ACCOUNT_KEY, JSON.stringify(remembered.value));
            }
        }
    } finally {
        loading.value = false;
    }
};

</script>

<style scoped>
.account-menu-button {
    position: absolute;
    top: 50%;
    right: 8px;
    transform: translateY(-50%);
    border-radius: 4px;
    padding: 2px 6px;
    color: var(--color-ink-muted);
    font-size: 16px;
    line-height: 1;
}
.account-menu-button:hover { background: var(--color-surface-2); color: var(--color-ink); }
.account-menu {
    position: absolute;
    z-index: 20;
    top: calc(100% + 4px);
    left: 0;
    right: 0;
    overflow: hidden;
    border: 1px solid var(--color-line);
    border-radius: 8px;
    background: var(--color-surface);
    box-shadow: 0 10px 30px rgb(28 50 90 / 0.14);
}
.account-menu-item {
    display: flex;
    width: 100%;
    flex-direction: column;
    gap: 2px;
    padding: 8px 10px;
    text-align: left;
    font-size: 13px;
}
.account-menu-item:hover { background: var(--color-surface-2); }
.account-menu-item small { color: var(--color-ink-muted); font-size: 11px; }
</style>
