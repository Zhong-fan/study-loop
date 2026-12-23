<template>
    <div class="manual-page">
        <button type="button" class="manual-back" @click="router.back()">
            <ArrowLeftIcon class="size-4" />
            返回
        </button>

        <header class="manual-head">
            <p class="eyebrow">GUIDE</p>
            <h1>使用手册</h1>
            <p>从上传资料到做题复盘，按下面的顺序使用即可。</p>
        </header>

        <div class="manual-layout">
            <article class="manual-body">
                <section
                    v-for="section in manualSections"
                    :id="section.id"
                    :key="section.id"
                    :ref="(el) => setSectionRef(section.id, el)"
                    class="manual-section"
                >
                    <h2>{{ section.title }}</h2>
                    <p v-for="(text, i) in section.paragraphs" :key="i">{{ text }}</p>
                    <ul v-if="section.bullets?.length">
                        <li v-for="(item, i) in section.bullets" :key="i">{{ item }}</li>
                    </ul>
                </section>
            </article>

            <aside class="manual-outline" aria-label="本页大纲">
                <p class="outline-title">本页目录</p>
                <button
                    v-for="section in manualSections"
                    :key="section.id"
                    type="button"
                    :class="{ active: activeId === section.id }"
                    @click="scrollTo(section.id)"
                >{{ section.title }}</button>
            </aside>
        </div>
    </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ArrowLeftIcon } from '@lucide/vue';
import { manualSections } from '@/content/manual';

const router = useRouter();
const activeId = ref(manualSections[0]?.id || '');
const sectionEls = new Map<string, HTMLElement>();
let observer: IntersectionObserver | null = null;

const setSectionRef = (id: string, el: unknown) => {
    if (el instanceof HTMLElement) {
        sectionEls.set(id, el);
    }
};

const scrollTo = (id: string) => {
    const el = sectionEls.get(id);
    if (!el) return;
    el.scrollIntoView({ behavior: 'smooth', block: 'start' });
    activeId.value = id;
};

onMounted(async () => {
    await nextTick();
    observer = new IntersectionObserver(
        (entries) => {
            const visible = entries
                .filter((entry) => entry.isIntersecting)
                .sort((a, b) => a.boundingClientRect.top - b.boundingClientRect.top);
            const target = visible[0]?.target as HTMLElement | undefined;
            if (target?.id) activeId.value = target.id;
        },
        { rootMargin: '-90px 0px -65% 0px', threshold: [0, 1] }
    );
    sectionEls.forEach((el) => observer?.observe(el));
});

onBeforeUnmount(() => observer?.disconnect());
</script>

<style scoped>
.manual-page {
    width: min(100%, 1080px);
    margin: 0 auto;
    padding: 10px 4px 48px;
}
.manual-back {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    color: var(--color-ink-muted);
    font-size: 14px;
}
.manual-back:hover {
    color: var(--color-ink);
}
.eyebrow {
    color: var(--color-brand);
    font-size: 11px;
    font-weight: 700;
    letter-spacing: 0.16em;
}
.manual-head h1 {
    margin-top: 8px;
    color: var(--color-ink-strong);
    font-size: clamp(28px, 2.2vw, 40px);
    font-weight: 650;
    letter-spacing: -0.03em;
}
.manual-head p:last-child {
    margin-top: 8px;
    color: var(--color-ink-muted);
    font-size: 14px;
}
.manual-layout {
    display: grid;
    grid-template-columns: minmax(0, 1fr) 190px;
    gap: 42px;
    margin-top: 30px;
}
.manual-body {
    min-width: 0;
}
.manual-section {
    scroll-margin-top: 24px;
    border-bottom: 1px solid var(--color-line-soft);
    padding: 0 0 24px;
    margin-bottom: 26px;
}
.manual-section h2 {
    color: var(--color-ink-strong);
    font-size: 21px;
    font-weight: 650;
    letter-spacing: -0.02em;
}
.manual-section p {
    margin-top: 10px;
    color: var(--color-ink);
    font-size: 15px;
    line-height: 1.85;
}
.manual-section ul {
    margin-top: 10px;
    padding-left: 20px;
    color: var(--color-ink-muted);
    font-size: 14px;
    line-height: 1.9;
    list-style: disc;
}
.manual-outline {
    position: sticky;
    top: 24px;
    align-self: start;
    border-left: 1px solid var(--color-line);
    padding-left: 16px;
}
.outline-title {
    margin-bottom: 9px;
    color: var(--color-ink-subtle);
    font-size: 11px;
    font-weight: 700;
    letter-spacing: 0.12em;
}
.manual-outline button {
    display: block;
    width: 100%;
    border-left: 2px solid transparent;
    padding: 5px 0 5px 9px;
    color: var(--color-ink-muted);
    font-size: 12px;
    text-align: left;
}
.manual-outline button:hover {
    color: var(--color-ink);
}
.manual-outline button.active {
    border-left-color: var(--color-brand);
    color: var(--color-brand);
    font-weight: 600;
}
@media (max-width: 760px) {
    .manual-layout {
        grid-template-columns: 1fr;
        gap: 0;
    }
    .manual-outline {
        display: none;
    }
}
</style>
