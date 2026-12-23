import { chromium } from 'playwright';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

const BASE = process.env.E2E_BASE || 'http://127.0.0.1:5173';
const ADMIN_USERNAME = process.env.E2E_ADMIN_USERNAME || process.env.ADMIN_USERNAME || 'admin';
const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD;
if (!ADMIN_PASSWORD) {
    throw new Error('缺少 E2E_ADMIN_PASSWORD：请显式提供管理员密码后再运行 E2E。');
}
const OUT = path.resolve('..', 'runtime', '_payload', 'e2e');
fs.mkdirSync(OUT, { recursive: true });

const results = [];
let browser;
let page;

const slug = (name) => name.replace(/[^\w\u4e00-\u9fa5]+/g, '_').slice(0, 40);

async function step(name, fn) {
    try {
        await fn();
        results.push({ name, ok: true });
        console.log(`PASS  ${name}`);
    } catch (error) {
        results.push({ name, ok: false, error: error.message });
        console.log(`FAIL  ${name}\n      ${error.message}`);
        try {
            await page.screenshot({ path: path.join(OUT, `${slug(name)}.png`), fullPage: true });
        } catch {
            /* ignore */
        }
        throw error;
    }
}

async function expectVisible(locator, timeout = 10000) {
    await locator.waitFor({ state: 'visible', timeout });
    return locator;
}

async function loginAsAdmin(target) {
    await target.goto(`${BASE}/#/login`, { waitUntil: 'domcontentloaded' });
    await expectVisible(target.locator('.login-page'));
    await target.locator('#username').fill(ADMIN_USERNAME);
    await target.locator('#password').fill(ADMIN_PASSWORD);
    await target.locator('form').getByRole('button', { name: '登录' }).click();
    await target.waitForURL('**/#/dashboard', { timeout: 15000 });
    await expectVisible(target.getByText('上传课程资料'));
}

async function main() {
    if (process.env.E2E_USE_BUNDLED === '1') {
        // CI 用 `npx playwright install chromium` 装好的浏览器，不依赖 Edge
        browser = await chromium.launch({ headless: true });
    } else {
        try {
            browser = await chromium.launch({ channel: 'msedge', headless: true });
        } catch {
            browser = await chromium.launch({
                executablePath: 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
                headless: true
            });
        }
    }

    const guest = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    page = await guest.newPage();
    const pageErrors = [];
    page.on('pageerror', (error) => pageErrors.push(error.message));

    await step('访客从根地址直达登录页', async () => {
        await page.goto(BASE, { waitUntil: 'domcontentloaded' });
        await page.waitForURL('**/#/login');
        await expectVisible(page.locator('.login-page'));
        await expectVisible(page.locator('#username'));
        await expectVisible(page.locator('#password'));
    });

    await step('过期会话刷新首页时无需等待后端', async () => {
        await page.evaluate(() => {
            localStorage.setItem('token', 'header.' + btoa(JSON.stringify({ exp: 1 })) + '.signature');
            localStorage.setItem('user', '{}');
        });
        await page.goto('about:blank');
        const requests = [];
        const recordApi = request => {
            if (new URL(request.url()).pathname.startsWith('/api/')) requests.push(request.url());
        };
        page.on('request', recordApi);
        await page.goto(`${BASE}/#/dashboard`);
        await page.waitForURL('**/#/login');
        await expectVisible(page.locator('.login-page'));
        page.off('request', recordApi);
        assert.deepEqual(requests, []);
        assert.equal(await page.evaluate(() => localStorage.getItem('token')), null);
    });

    await step('登录页必填校验', async () => {
        await page.locator('form').getByRole('button', { name: '登录' }).click();
        await expectVisible(page.getByText('请输入用户名和密码'));
    });

    await step('切换到注册页', async () => {
        await page.getByRole('button', { name: '注册', exact: true }).click();
        await page.waitForURL('**/#/register');
        await expectVisible(page.locator('#nickname'));
        await expectVisible(page.locator('#confirm'));
    });

    await step('注册页校验（空提交 + 密码不一致）', async () => {
        await page.locator('form').getByRole('button', { name: '注册' }).click();
        await expectVisible(page.getByText('请输入用户名和密码'));

        await page.locator('#username').fill('e2e_user');
        await page.locator('#password').fill(ADMIN_PASSWORD);
        await page.locator('#confirm').fill('654321');
        await page.locator('form').getByRole('button', { name: '注册' }).click();
        await expectVisible(page.getByText('两次输入的密码不一致'));
    });

    await step('注册页返回登录', async () => {
        await page.getByRole('button', { name: '登录', exact: true }).first().click();
        await page.waitForURL('**/#/login');
        await expectVisible(page.locator('.login-page'));
    });

    await guest.close();

    const admin = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    page = await admin.newPage();
    page.on('pageerror', (error) => pageErrors.push(error.message));

    await step('管理员登录', async () => {
        await loginAsAdmin(page);
        await expectVisible(page.getByText('学习日历'));
    });

    await step('站点 favicon 可访问', async () => {
        const response = await page.request.get(`${BASE}/favicon.svg`);
        assert.equal(response.status(), 200, 'favicon.svg 应返回 200');
        assert.match(response.headers()['content-type'] || '', /svg/, 'favicon 应为 SVG');
    });

    await step('侧栏导航', async () => {
        const items = await page.locator('.app-ui aside nav a').allInnerTexts();
        assert.deepEqual(items.map((text) => text.trim()), ['首页', '课程', '章节与资料', '做题', '题库', 'AI 出题', '统计', '复习日历', '设置']);
    });

    await step('首次切换侧栏页面不触发整页重载', async () => {
        const documents = [];
        const recordDocument = request => {
            if (request.resourceType() === 'document' && request.frame() === page.mainFrame()) {
                documents.push(request.url());
            }
        };
        page.on('request', recordDocument);
        for (const path of ['courses', 'practice', 'questions', 'ai', 'stats', 'ai-settings', 'dashboard']) {
            await page.locator(`aside .nav-link[href="#/${path}"]`).click();
            await page.waitForURL(`**/#/${path}`);
        }
        page.off('request', recordDocument);
        assert.deepEqual(documents, []);
    });

    await step('侧栏折叠与恢复', async () => {
        const aside = page.locator('.app-ui aside').first();
        const expanded = (await aside.boundingBox())?.width || 0;
        await page.locator('.collapse-button').click();
        await page.waitForTimeout(350);
        const collapsed = (await aside.boundingBox())?.width || 999;
        assert.ok(collapsed < 100, `侧栏收起后宽度异常：${collapsed}`);
        await page.locator('.collapse-button').click();
        await page.waitForTimeout(350);
        assert.ok(((await aside.boundingBox())?.width || 0) >= expanded - 2, '侧栏未能恢复');
    });

    await step('打开 AI 设置', async () => {
        await page.goto(`${BASE}/#/ai-settings`, { waitUntil: 'domcontentloaded' });
        await page.getByRole('heading', { name: 'AI 配置' }).waitFor();
        assert.ok(await page.getByText('当前使用：').count());
        await page.locator('aside nav a', { hasText: '首页' }).click();
    });

    await step('头像菜单与使用手册', async () => {
        await page.locator('.header-user').click();
        await page.getByRole('menuitem', { name: '使用手册' }).click();
        await page.waitForURL('**/#/manual');
        await expectVisible(page.getByRole('heading', { name: '使用手册' }));
        assert.ok((await page.locator('.manual-outline button').count()) >= 5, '使用手册大纲为空');
        await page.locator('.manual-outline button').first().click();
        await page.getByRole('button', { name: '返回' }).click();
        await page.waitForURL('**/#/dashboard');
    });

    await step('个人资料刷新恢复', async () => {
        await page.goto(`${BASE}/#/profile`, { waitUntil: 'domcontentloaded' });
        await page.reload();
        await page.waitForTimeout(900);
        await expectVisible(page.getByRole('heading', { name: '个人资料' }));
        const values = await page.locator('.profile-form input').evaluateAll((inputs) => inputs.map((input) => input.value));
        assert.ok(values[0] && values[1], `个人资料刷新后为空：${JSON.stringify(values)}`);
        await page.locator('aside nav a', { hasText: '首页' }).click();
        await page.waitForURL('**/#/dashboard');
    });

    await step('首页数据面板', async () => {
        await expectVisible(page.getByText('上传课程资料'));
        await expectVisible(page.locator('.dropzone'));
        assert.ok((await page.locator('.calendar-day').count()) >= 28, '首页应显示学习日历');
    });

    await step('首页回顾错题进入错题本', async () => {
        await page.getByRole('link', { name: /回顾错题/ }).click();
        await page.waitForURL('**/#/wrong-book');
        await expectVisible(page.getByRole('heading', { name: '错题本' }));
        await page.locator('aside nav a', { hasText: '首页' }).click();
        await page.waitForURL('**/#/dashboard');
        await expectVisible(page.getByText('上传课程资料'));
    });

    await step('课程新建编辑删除', async () => {
        await page.locator('aside nav a', { hasText: '课程' }).click();
        await page.waitForTimeout(800);
        const name = `E2E临时课程-${Date.now()}`;
        await page.getByRole('button', { name: '新建课程' }).first().click();
        await page.waitForTimeout(300);
        await page.locator('.el-dialog input').first().fill(name);
        await page.locator('.el-dialog').getByRole('button', { name: '保存' }).click();
        await page.waitForTimeout(800);
        const row = page.locator('tr').filter({ hasText: name }).first();
        await expectVisible(row);
        await row.getByRole('button', { name: '编辑' }).click();
        await page.waitForTimeout(300);
        await page.locator('.el-dialog input').first().fill(name + '改');
        await page.locator('.el-dialog').getByRole('button', { name: '保存' }).click();
        await page.waitForTimeout(800);
        const renamed = page.locator('tr').filter({ hasText: name + '改' }).first();
        await expectVisible(renamed);
        await renamed.getByRole('button', { name: '删除' }).click();
        await page.waitForTimeout(400);
        await page.locator('.el-message-box__btns').getByRole('button', { name: '确定' }).click();
        await page.waitForTimeout(800);
        assert.equal(await page.locator('tr').filter({ hasText: name + '改' }).count(), 0);
    });

    await step('资料 OCR 真点击', async () => {
        const detailButton = page.locator('tr').getByRole('button', { name: '章节与资料' }).first();
        if (!(await detailButton.count())) {
            console.log('      skip: 空库没有资料可打开');
            return;
        }
        await detailButton.click();
        await page.waitForTimeout(800);
        const ocr = page.getByRole('button', { name: 'OCR', exact: true }).first();
        if (await ocr.count()) {
            await ocr.click();
            await page.waitForTimeout(800);
            assert.ok(await page.locator('.el-message').count(), 'OCR 点击后没有反馈');
        }
        await page.locator('.el-drawer__close-btn').click().catch(() => {});
    });

    await step('个人资料保存', async () => {
        await page.goto(`${BASE}/#/profile`, { waitUntil: 'domcontentloaded' });
        await page.waitForTimeout(800);
        await page.getByRole('button', { name: '保存资料' }).click();
        await page.waitForTimeout(800);
        assert.ok(await page.getByText('已保存').count(), '个人资料保存没有成功反馈');
    });

    await step('AI 设置保存', async () => {
        await page.goto(`${BASE}/#/ai-settings`, { waitUntil: 'domcontentloaded' });
        await page.waitForTimeout(900);
        const inputs = page.locator('.el-form input');
        const name = `E2E临时AI-${Date.now()}`;
        await inputs.nth(0).fill(name);
        await inputs.nth(1).fill('https://e2e.invalid/v1');
        await inputs.nth(2).fill('e2e-test-model');
        await inputs.nth(3).fill('sk-e2e-test');
        await page.getByRole('button', { name: '保存', exact: true }).click();
        await page.waitForTimeout(1000);
        assert.ok(await page.getByText('已保存').count(), 'AI 设置保存没有反馈');
        const token = await page.evaluate(() => localStorage.getItem('token'));
        const list = await page.request.get(`${BASE}/api/ai/config/profiles`, { headers: { Authorization: `Bearer ${token}` } });
        const body = await list.json();
        const created = (body.data || []).find((x) => x.name === name);
        if (created) {
            await page.request.delete(`${BASE}/api/ai/config/profiles/${created.id}`, { headers: { Authorization: `Bearer ${token}` } });
        }
    });

    await step('上传资料闭环', async () => {
        await page.locator('aside nav a', { hasText: '课程' }).click();
        await page.waitForTimeout(800);
        const name = `E2E上传课程-${Date.now()}`;
        await page.getByRole('button', { name: '新建课程' }).first().click();
        await page.waitForTimeout(300);
        await page.locator('.el-dialog input').first().fill(name);
        await page.locator('.el-dialog').getByRole('button', { name: '保存' }).click();
        await page.waitForTimeout(800);
        const row = page.locator('tr').filter({ hasText: name }).first();
        await expectVisible(row);
        await row.getByRole('button', { name: '章节与资料' }).click();
        await page.waitForURL('**/#/chapters?courseId=*');
        await page.waitForTimeout(900);
        const file = path.join(OUT, 'e2e-upload.txt');
        fs.writeFileSync(file, '第一章 软件质量概述。软件质量是软件满足规定和隐含需求的能力。', 'utf8');
        await page.locator('.chapters-page input[type=file]').setInputFiles(file);
        await page.waitForTimeout(2200);
        assert.ok(await page.locator('.chapters-page').getByText('e2e-upload', { exact: false }).count(), '上传后资料列表没有出现文件');
        const token = await page.evaluate(() => localStorage.getItem('token'));
        const list = await page.request.get(`${BASE}/api/courses?page=1&size=100`, { headers: { Authorization: `Bearer ${token}` } });
        const body = await list.json();
        const course = (body.data?.records || []).find((x) => x.name === name);
        if (course) {
            await page.request.delete(`${BASE}/api/courses/${course.id}`, { headers: { Authorization: `Bearer ${token}` } });
        }
    });

    await step('导航到做题页', async () => {
        await page.locator('aside nav a', { hasText: '做题' }).click();
        await page.waitForURL('**/#/practice');
        // 装饰性标题已删除，先直接看到课程卡片或空态。
        await page.locator('.course-card, .empty-panel').first().waitFor({ state: 'visible', timeout: 10000 });
        if ((await page.locator('.course-card').count()) === 0) {
            await expectVisible(page.getByText('还没有课程'));
            console.log('      skip: 当前没有课程');
            return;
        }
        await page.locator('.course-card').first().click();
        await expectVisible(page.locator('.autonomous-card'));
        await expectVisible(page.getByText('按章节练习'));
        await expectVisible(page.locator('.practice-page').getByRole('button', { name: '全部课程' }));
    });

    await step('返回首页', async () => {
        await page.locator('aside nav a', { hasText: '首页' }).click();
        await page.waitForURL('**/#/dashboard');
        await expectVisible(page.getByText('上传课程资料'));
    });

    await step('打开题库', async () => {
        const questionsLoaded = page.waitForResponse(
            (response) => response.url().includes('/api/questions') && response.status() === 200,
            { timeout: 15000 }
        );
        await page.locator('aside nav a', { hasText: '题库' }).click();
        await page.waitForURL('**/#/questions');
        await expectVisible(page.getByRole('heading', { name: '题库' }));
        await expectVisible(page.getByRole('button', { name: '导入' }));
        await questionsLoaded;
        await page.waitForTimeout(500);
        if ((await page.locator('.question-row').count()) === 0) {
            await expectVisible(page.getByText('题目还是空的'));
            console.log('      skip: 当前题库为空');
            return;
        }
        await page.locator('.question-row').first().click();
        await page.waitForURL('**/#/practice?questionId=*');
        assert.ok(page.url().includes('from=bank'), '题库进入答题应带 from=bank');
        await expectVisible(page.locator('.question-card'));
        await expectVisible(page.locator('.practice-page').getByRole('button', { name: '返回题库' }));
        await page.locator('.practice-page .header-back-button').click();
        await page.waitForURL('**/#/questions');
    });

    await step('打开错题视图', async () => {
        await page.locator('aside nav a', { hasText: '题库' }).click();
        await page.locator('.scope-tabs button', { hasText: '错题' }).click();
        await expectVisible(page.getByRole('heading', { name: '题库' }));
    });

    await step('错题重练', async () => {
        // 空库不应该因为“没有错题”让整条 E2E 红；有数据时才走重练
        if ((await page.locator('.question-row').count()) === 0) {
            console.log('      skip: 当前没有错题');
            return;
        }
        await page.locator('.question-row').first().click();
        await page.waitForURL('**/#/practice?questionId=*');
        await expectVisible(page.locator('.practice'));
        await expectVisible(page.locator('.practice h1'));
    });

    await step('侧栏进入统计', async () => {
        await page.locator('aside nav a', { hasText: '统计' }).click();
        await page.waitForURL('**/#/stats');
        await expectVisible(page.getByText('知识点覆盖率'));
        await expectVisible(page.getByText('最近 14 天趋势'));
        await expectVisible(page.getByText('可用题目'));
        await expectVisible(page.getByText('今天已复习'));
        assert.equal(await page.locator('.calendar-day').count(), 0, '日历已移到概览，不应在统计页重复');
        await page.waitForFunction(() => {
            const section = Array.from(document.querySelectorAll('section'))
                .find((node) => node.textContent?.includes('知识点覆盖率'));
            if (!section) return false;
            return !!section.querySelector('canvas')
                || Array.from(section.querySelectorAll('.chart-empty'))
                    .some((node) => node.textContent?.includes('还没有知识点') && node.offsetParent !== null);
        }, null, { timeout: 10000 });
        const coverageState = await page.locator('section', { hasText: '知识点覆盖率' }).first().evaluate((section) => ({
            canvas: section.querySelectorAll('canvas').length,
            emptyVisible: Array.from(section.querySelectorAll('.chart-empty'))
                .some((node) => node.textContent?.includes('还没有知识点') && node.offsetParent !== null)
        }));
        assert.ok(coverageState.canvas > 0 || coverageState.emptyVisible, '覆盖率应显示图表或空态');
        assert.ok(!(coverageState.canvas > 0 && coverageState.emptyVisible), '覆盖率图表和空态不能同时显示');
    });

    await step('切换页面时标题同步，做题模式可切换且没有历史页签', async () => {
        const title = page.locator('.study-header .page-title');
        await page.locator('aside .nav-link[href="#/practice"]').click();
        await page.waitForURL('**/#/practice');
        await expectVisible(title);
        assert.equal(await title.innerText(), '做题');
        await page.getByRole('navigation', { name: '做题模式' }).getByText('真题').click();
        await page.waitForURL('**/#/exams');
        assert.equal(await title.innerText(), '真题');
        await page.locator('aside .nav-link[href="#/stats"]').click();
        await page.waitForURL('**/#/stats');
        assert.equal(await title.innerText(), '统计');
        assert.equal(await page.getByRole('tablist', { name: '已打开页面' }).count(), 0);
    });

    await step('题库导出文件', async () => {
        await page.locator('aside nav a', { hasText: '题库' }).click();
        await page.waitForTimeout(800);
        const downloadPromise = page.waitForEvent('download', { timeout: 15000 });
        await page.getByRole('button', { name: '导出', exact: true }).click();
        const download = await downloadPromise;
        assert.ok(download.suggestedFilename().endsWith('.xlsx'), '导出文件不是 xlsx');
    });

    await step('自测组卷交卷', async () => {
        await page.goto(`${BASE}/#/quiz`, { waitUntil: 'domcontentloaded' });
        await page.waitForTimeout(1000);
        const select = page.locator('.el-select').first();
        if (!(await select.count())) {
            console.log('      skip: 没有课程');
            return;
        }
        await select.click();
        await page.waitForTimeout(300);
        const options = page.locator('.el-select-dropdown__item');
        if (!(await options.count())) {
            console.log('      skip: 没有课程选项');
            return;
        }
        const seeded = options.filter({ hasText: '软件质量保证与测试' }).first();
        if (await seeded.count()) await seeded.click(); else await options.first().click();
        await page.getByRole('button', { name: '生成试卷' }).click();
        await page.waitForTimeout(1800);
        if (await page.locator('.el-message--error').count()) {
            console.log('      skip: 当前课程没有可组卷题目');
            return;
        }
        const submit = page.getByRole('button', { name: '交卷' });
        if (!(await submit.count())) {
            console.log('      skip: 没有生成试卷');
            return;
        }
        const firstOption = page.locator('.option, .quiz-option, button').filter({ hasText: /^[A-F][.、]/ }).first();
        if (await firstOption.count()) await firstOption.click();
        await submit.click();
        await page.waitForTimeout(1200);
        assert.ok(await page.locator('section[role="status"]').count(), '交卷后没有结果区');
    });

    await step('真题新建删除', async () => {
        await page.goto(`${BASE}/#/exams`, { waitUntil: 'domcontentloaded' });
        await page.waitForTimeout(900);
        const createButton = page.getByRole('button', { name: '新建试卷' });
        if (!(await createButton.count()) || await createButton.isDisabled()) {
            console.log('      skip: 没有课程');
            return;
        }
        const title = `E2E临时真题-${Date.now()}`;
        await createButton.click();
        await page.waitForTimeout(300);
        await page.locator('.el-dialog input').first().fill(title);
        await page.locator('.el-dialog').getByRole('button', { name: '创建' }).click();
        await page.waitForTimeout(800);
        const row = page.locator('tr').filter({ hasText: title }).first();
        await expectVisible(row);
        await row.getByRole('button', { name: '删除' }).click();
        await page.waitForTimeout(400);
        await page.locator('.el-message-box__btns').getByRole('button', { name: '确定' }).click();
        await page.waitForTimeout(700);
        assert.equal(await page.locator('tr').filter({ hasText: title }).count(), 0);
    });

    await step('预测卷生成', async () => {
        await page.goto(`${BASE}/#/predict`, { waitUntil: 'domcontentloaded' });
        await page.waitForTimeout(1200);
        const predictButton = page.getByRole('button', { name: /生成一套预测卷|生成中/ });
        if (!(await predictButton.count()) || await predictButton.isDisabled()) {
            console.log('      skip: 没有课程');
            return;
        }
        const beforeCards = await page.locator('.predict-paper-card').count();
        await predictButton.click().catch(() => {});
        await page.waitForTimeout(2200);
        const afterCards = await page.locator('.predict-paper-card').count();
        const toast = await page.locator('.el-message').count();
        assert.ok(afterCards > beforeCards || toast, '预测卷生成后没有生成套卷也没有提示');
        if (afterCards > 0) {
            await page.locator('.predict-paper-card').first().click();
            await page.waitForURL('**/#/practice?mode=predict**');
            await expectVisible(page.locator('.session-progress-text'));
            assert.match(await page.locator('.session-progress-text').innerText(), /1 \/ \d+ 题/);
            await page.locator('.header-back-button').click();
            await page.waitForURL('**/#/predict**');
        }
    });

    await step('侧栏进入用户管理', async () => {
        await page.locator('aside nav a', { hasText: '设置' }).click();
        await page.waitForTimeout(300);
        await page.locator('aside nav a', { hasText: '用户管理' }).click();
        await page.waitForURL('**/#/admin');
        await expectVisible(page.getByRole('heading', { name: '用户管理' }));
        assert.equal(await page.getByText('AI 配置').count(), 0, '用户管理页不应再包含平台 AI 配置');

    });

    await step('DUE 会话完成与重练（mock 回归）', async () => {
        await page.route('**/api/review/due-questions**', (route) => route.fulfill({
            status: 200,
            contentType: 'application/json',
            body: JSON.stringify({
                code: 0,
                message: 'ok',
                data: {
                    questions: [
                        {
                            questionId: 990001,
                            knowledgeId: 990001,
                            type: 'SINGLE',
                            stem: 'DUE mock 题 1',
                            options: ['A', 'B'],
                            difficulty: 1
                        },
                        {
                            questionId: 990002,
                            knowledgeId: 990002,
                            type: 'SINGLE',
                            stem: 'DUE mock 题 2',
                            options: ['A', 'B'],
                            difficulty: 1
                        }
                    ],
                    pendingKnowledgeIds: [990003, 990004]
                }
            })
        }));
        await page.route(/\/api\/review\/questions\/99000\d\/answer/, (route) => route.fulfill({
            status: 200,
            contentType: 'application/json',
            body: JSON.stringify({
                code: 0,
                message: 'ok',
                data: {
                    score: 1,
                    rating: 2,
                    nextDueDate: '2026-12-18',
                    masterySynced: true,
                    correctAnswer: ['A'],
                    analysis: 'mock analysis'
                }
            })
        }));
        try {
            await page.goto(`${BASE}/#/practice?mode=due`, { waitUntil: 'domcontentloaded' });
            await expectVisible(page.locator('.session-crumb'));
            const crumb = (await page.locator('.session-crumb').innerText()).replace(/\s+/g, ' ');
            assert.match(crumb, /全部课程/);
            assert.match(crumb, /今日待复习/);
            await expectVisible(page.getByText('还有 2 个到期知识点暂时没有题目'));
            assert.match(await page.locator('.session-progress-text').innerText(), /1 \/ 2/);
            const snapshot = await page.evaluate(() => JSON.parse(localStorage.getItem('cmmr-practice-session-v1') || '{}'));
            assert.equal(snapshot.duePendingCount, 2, 'DUE 快照应保存 pending 数量');
            const originalIds = (snapshot.questions || []).map((item) => item.questionId);

            for (const label of ['下一题', '查看结果']) {
                await page.locator('.option-button').first().click();
                await page.getByRole('button', { name: '提交作答' }).click();
                await expectVisible(page.getByRole('button', { name: label }));
                await page.getByRole('button', { name: label }).click();
                await page.waitForTimeout(350);
            }
            await expectVisible(page.locator('.finished-card'));
            await expectVisible(page.getByText('还有 2 个到期知识点暂时没有题目'));
            await page.getByRole('button', { name: '再练一组' }).click();
            await page.waitForTimeout(450);
            assert.match(await page.locator('.session-progress-text').innerText(), /1 \/ 2/);
            await expectVisible(page.getByText('还有 2 个到期知识点暂时没有题目'));
            const restarted = await page.evaluate(() => JSON.parse(localStorage.getItem('cmmr-practice-session-v1') || '{}'));
            assert.deepEqual((restarted.questions || []).map((item) => item.questionId), originalIds, 'DUE 再练一组应保持原顺序');
        } finally {
            await page.unroute('**/api/review/due-questions**');
            await page.unroute(/\/api\/review\/questions\/99000\d\/answer/);
        }
    });

    await step('浏览器无脚本异常', async () => {
        assert.deepEqual(pageErrors, []);
    });

    await page.screenshot({ path: path.join(OUT, 'final-admin.png'), fullPage: true });
    await admin.close();
    await browser.close();

    const passed = results.filter((item) => item.ok).length;
    console.log(`\n${passed}/${results.length} passed`);
    console.log(`screenshots: ${OUT}`);
    process.exit(passed === results.length ? 0 : 1);
}

main().catch(async (error) => {
    console.error('\nE2E ABORTED:', error.message);
    try {
        await browser?.close();
    } catch {
        /* ignore */
    }
    const passed = results.filter((item) => item.ok).length;
    console.log(`${passed}/${results.length} passed before abort`);
    process.exit(1);
});

