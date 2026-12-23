#!/usr/bin/env node
/**
 * 权限矩阵集成冒烟：
 *   PERMISSION_BASE=http://127.0.0.1:10080 ADMIN_PASSWORD=... node scripts/permission-matrix.mjs
 *
 * 依赖网关、user/content/practice/insight 服务已启动。
 * 只创建自己的临时学生/课程/题目，结束后删除课程和题目；不删用户（没有删除接口）。
 */
import http from 'node:http';

const base = (process.env.PERMISSION_BASE || 'http://127.0.0.1:10080').replace(/\/$/, '');
const adminUsername = process.env.ADMIN_USERNAME || 'admin';
const adminPassword = process.env.ADMIN_PASSWORD;
if (!adminPassword) {
    console.error('缺少 ADMIN_PASSWORD：请显式提供管理员密码后再运行权限矩阵。');
    process.exit(1);
}
const password = 'PermTest123';
const suffix = `${Date.now()}_${Math.floor(Math.random() * 1000)}`;
const studentUsername = `perm_${suffix}`.slice(0, 20);
const courseName = `权限矩阵课程_${suffix}`;
const stem = `权限矩阵题目_${suffix}`;

let adminToken = '';
let studentToken = '';
let studentId = 0;
let courseId = 0;
let questionId = 0;
let passed = 0;
let failed = 0;

function check(name, condition, detail = '') {
    if (condition) {
        passed++;
        console.log(`PASS  ${name}`);
    } else {
        failed++;
        console.error(`FAIL  ${name}${detail ? ' :: ' + detail : ''}`);
    }
}

async function api(path, { method = 'GET', token, owner, body } = {}) {
    const headers = { Accept: 'application/json' };
    if (token) headers.Authorization = `Bearer ${token}`;
    if (owner != null) headers['X-Content-Owner-Id'] = String(owner);
    const payload = body === undefined ? undefined : JSON.stringify(body);
    if (payload !== undefined) headers['Content-Type'] = 'application/json';
    return new Promise((resolve, reject) => {
        // 不用 fetch：undici 把 10080 当作 unsafe port，会直接报 bad port
        const req = http.request(new URL(base + path), { method, headers }, (res) => {
            let text = '';
            res.setEncoding('utf8');
            res.on('data', (chunk) => { text += chunk; });
            res.on('end', () => {
                let json = null;
                try {
                    json = text ? JSON.parse(text) : null;
                } catch {
                    // 非 JSON 响应保留原文，便于断言失败时排查
                }
                resolve({ status: res.statusCode, json, text });
            });
        });
        req.on('error', reject);
        if (payload !== undefined) req.write(payload);
        req.end();
    });
}

async function login(username, pwd) {
    const r = await api('/api/auth/login', { method: 'POST', body: { username, password: pwd } });
    if (r.json?.code !== 0 || !r.json?.data?.token) {
        throw new Error(`登录失败 ${username}: ${r.status} ${r.text.slice(0, 200)}`);
    }
    return r.json.data;
}

async function cleanup() {
    if (questionId && adminToken && studentId) {
        await api(`/api/questions/${questionId}`, { method: 'DELETE', token: adminToken, owner: studentId });
    }
    if (courseId && adminToken && studentId) {
        await api(`/api/courses/${courseId}`, { method: 'DELETE', token: adminToken, owner: studentId });
    }
    // 没有删除用户接口，至少禁用临时账号，避免测试账号一直可用
    if (studentId && adminToken) {
        await api(`/api/admin/users/${studentId}/status?deleted=1`, { method: 'PUT', token: adminToken });
    }
}

try {
    const admin = await login(adminUsername, adminPassword);
    adminToken = admin.token;

    const registered = await api('/api/auth/register', {
        method: 'POST',
        body: { username: studentUsername, password, nickname: '权限矩阵测试' }
    });
    check('注册临时学生', registered.json?.code === 0, registered.text);

    const student = await login(studentUsername, password);
    studentToken = student.token;
    studentId = student.userId;

    const created = await api('/api/courses', {
        method: 'POST',
        token: studentToken,
        body: { name: courseName, description: 'permission matrix' }
    });
    courseId = created.json?.data;
    check('学生创建自己的课程', created.json?.code === 0 && !!courseId, created.text);

    const studentCourses = await api('/api/courses?page=1&size=100', { token: studentToken });
    check('学生能读取自己的课程', studentCourses.json?.code === 0
        && studentCourses.json.data.records.some((c) => c.id === courseId));
    const studentTotal = studentCourses.json?.data?.total ?? 0;

    const adminOwn = await api('/api/courses?page=1&size=100', { token: adminToken });
    const adminOwnTotal = adminOwn.json?.data?.total ?? 0;

    const adminTarget = await api('/api/courses?page=1&size=100', {
        token: adminToken,
        owner: studentId
    });
    check('管理员内容模式读取目标课程', adminTarget.json?.code === 0
        && adminTarget.json.data.records.some((c) => c.id === courseId));

    const createdQuestion = await api('/api/questions', {
        method: 'POST',
        token: adminToken,
        owner: studentId,
        body: {
            courseId,
            type: 'SINGLE',
            stem,
            options: ['A', 'B'],
            answer: ['A'],
            difficulty: 2
        }
    });
    questionId = createdQuestion.json?.data;
    check('管理员内容模式代建题目', createdQuestion.json?.code === 0 && !!questionId, createdQuestion.text);

    const studentDetail = await api(`/api/questions/${questionId}`, { token: studentToken });
    check('题目归属目标学生', studentDetail.json?.code === 0 && studentDetail.json.data.id === questionId);

    const spoof = await api('/api/courses?page=1&size=100', {
        token: studentToken,
        owner: admin.userId
    });
    check('学生伪造 owner 头被剥离', spoof.json?.code === 0 && spoof.json.data.total === studentTotal,
        `spoof=${spoof.json?.data?.total} own=${studentTotal} adminOwn=${adminOwnTotal}`);

    const blocked = await api('/api/review/due-questions', {
        token: adminToken,
        owner: studentId
    });
    check('内容模式禁止练习', blocked.json?.code === 2003, blocked.text);

    const missingOwner = await api('/api/courses?page=1&size=100', {
        token: adminToken,
        owner: 999999
    });
    check('内容模式拒绝不存在 owner', missingOwner.json?.code === 2004, missingOwner.text);
} catch (error) {
    failed++;
    console.error(`FAIL  执行异常: ${error.message}`);
} finally {
    await cleanup();
}

console.log(`\n${passed} passed, ${failed} failed`);
process.exit(failed === 0 ? 0 : 1);
