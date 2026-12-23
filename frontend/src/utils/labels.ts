/** 知识点/知识串类型的统一中文展示。 */
export const KNOWLEDGE_TYPE_LABELS: Record<string, string> = {
    CONCEPT: '概念',
    SKILL: '技能',
    CASE: '案例',
    POINT: '单点',
    CHAIN: '知识串'
};

export const knowledgeTypeLabel = (type?: string | null) =>
    (type && KNOWLEDGE_TYPE_LABELS[String(type).toUpperCase()]) || (type ? String(type) : '未分类');

export const chainKindLabel = (kind?: string | null) =>
    kind === 'CHAIN' ? '知识串' : '单点';

export const MATERIAL_SOURCE_TYPE_LABELS: Record<string, string> = {
    AUTO: '识别中',
    LECTURE: '课件',
    REVIEW: '复习提纲',
    ASSIGNMENT: '作业',
    LAB: '实验',
    SYLLABUS: '教学大纲',
    TEXTBOOK: '教材'
};

export const materialSourceTypeLabel = (type?: string | null) =>
    (type && MATERIAL_SOURCE_TYPE_LABELS[String(type).toUpperCase()]) || '未分类';

export const questionTypeLabel = (type?: string | null) =>
    ({
        SINGLE: '单选',
        MULTIPLE: '多选',
        JUDGE: '判断',
        BLANK: '填空',
        SUBJECTIVE: '简答',
        CODE: '代码',
        COMPOSITE: '综合题'
    } as Record<string, string>)[String(type || '')] || String(type || '');
