/** 后端通用分页结构 */
export interface PageResult<T> {
    records: T[];
    total: number;
    page: number;
    size: number;
}

export type Role = 'STUDENT' | 'ADMIN';

export interface LoginResult {
    token: string;
    userId: number;
    username: string;
    nickname: string;
    role: Role;
}

export interface Course {
    id: number;
    name: string;
    shortName?: string | null;
    description?: string | null;
    color?: string | null;
    createdAt?: string;
}

export interface Chapter {
    id: number;
    courseId: number;
    title: string;
    sort?: number;
}

export interface Material {
    id: number;
    courseId: number;
    chapterId?: number | null;
    title: string;
    fileName: string;
    fileType: string;
    sourceType?: string;
    sourcePriority?: number;
    teacherProvided?: number;
    sourceScope?: 'TEACHER' | 'SELF' | 'UNCONFIRMED';
    fileSize?: number;
    createdAt?: string;
}

export interface ParseStatus {
    id?: number;
    status: 'NONE' | 'PENDING' | 'RUNNING' | 'SUCCESS' | 'FAILED';
    progress?: number;
    error?: string | null;
    result?: Record<string, unknown>;
}

export interface MaterialPage {
    id: number;
    materialId: number;
    pageNo: number;
    docType?: string;
    content?: string | null;
    parseStatus?: string;
}

export interface PageSearchHit {
    pageNo: number;
    quote: string;
}

export type QuestionType =
    | 'SINGLE'
    | 'MULTIPLE'
    | 'JUDGE'
    | 'BLANK'
    | 'SUBJECTIVE'
    | 'CODE'
    | 'COMPOSITE';

export interface Question {
    id: number;
    courseId: number;
    chapterId?: number | null;
    knowledgeId?: number | null;
    type: QuestionType;
    stem: string;
    options?: string[];
    answer?: string[];
    analysis?: string | null;
    difficulty?: number;
    bloom?: string | null;
    reviewStatus?: 'PENDING' | 'ACCEPTED' | 'REJECTED';
    materialId?: number | null;
    sourceExamItemId?: number | null;
    pageNo?: number | null;
    quote?: string | null;
}

export interface Mastery {
    knowledgeId: number;
    totalCount: number;
    correctCount: number;
    accuracy: number;
    stage: number;
    nextReview?: string | null;
    surfaceAccuracy?: number | null;
    deepAccuracy?: number | null;
    transferFlag?: number | null;
}

export interface GenerateResult {
    knowledge: number;
    questions: number;
    failed: number;
    types: Record<string, number>;
    errors: string[];
}

export interface DueQuestion extends Question {
    questionId: number;
}

export interface DueQueue {
    questions: DueQuestion[];
    pendingKnowledgeIds: number[];
}

export interface AnswerResult {
    score: number;
    rating: number;
    nextDueDate: string;
    masterySynced: boolean;
    correctAnswer: string[];
    analysis?: string | null;
}

export interface Overview {
    totalQuestions: number;
    dueToday: number;
    masteredQuestions: number;
    streakDays: number;
    reviewedToday: number;
    totalReviews: number;
}

export interface TrendPoint {
    statDate: string;
    reviewCount: number;
    accuracy: number;
}

export interface Knowledge {
    id: number;
    courseId: number;
    chapterId?: number | null;
    name: string;
    type?: string;
    importance?: number;
    pageNo?: number;
    materialId?: number | null;
}

export interface KnowledgeEvidence {
    knowledgeId: number;
    materialId?: number | null;
    pageNo?: number;
    quote: string;
    signalType?: string;
    weight?: number;
    pageText?: string | null;
}

export interface QuizQuestion extends Question {
    score?: number;
}

export interface QuizDetail {
    id: number;
    courseId: number;
    title: string;
    questionCount: number;
    totalScore?: number;
    durationMinutes?: number;
    questions: QuizQuestion[];
}

export interface QuizResultItem {
    questionId: number;
    type: QuestionType;
    stem: string;
    yourAnswer: string[];
    correctAnswer: string[];
    score: number;
    analysis?: string | null;
}

export interface QuizResult {
    quizId: number;
    score: number;
    earnedScore: number;
    totalScore: number;
    total: number;
    correctCount: number;
    items: QuizResultItem[];
}

export interface AiStatus {
    usable: boolean;
    model: string;
    baseUrl: string;
    keySet: boolean;
    source: string;
    usingGlobal?: boolean;
    updatedAt?: string;
}

export interface AiConfig extends AiStatus {
    id?: number | null;
    name?: string;
    active?: boolean;
    enabled: boolean;
    source: string;
    updatedAt?: string;
    updatedBy?: number | null;
}

export interface AiProfile extends AiConfig {
    id: number;
    name: string;
    active: boolean;
}

export interface User {
    id: number;
    username: string;
    nickname?: string | null;
    role: Role;
    deleted: number;
    createdAt?: string;
}

export interface Notification {
    id: number;
    type: string;
    title: string;
    content: string;
    readAt?: string | null;
    createdAt?: string;
}

export interface NotificationPage {
    unread: number;
    total: number;
    page: number;
    size: number;
    hasMore: boolean;
    items: Notification[];
}

export interface CalendarDay {
    date: string;
    reviewCount: number;
    correctCount: number;
    wrongCount: number;
}

export interface DailyQuestion {
    attemptId: number;
    questionId: number;
    stem: string;
    type: QuestionType;
    options: string[];
    answer: string[];
    analysis?: string | null;
    score: number;
    correct: boolean;
    costMs: number;
    answeredAt: string;
}

export interface DailyStats {
    date: string;
    reviewCount: number;
    correctCount: number;
    wrongCount: number;
    accuracy: number;
    totalCostMs: number;
    questions: DailyQuestion[];
}


export interface GenerationTask {
    id: number;
    status: 'PENDING' | 'RUNNING' | 'SUCCESS' | 'FAILED';
    progress: number;
    knowledgeCount: number;
    generatedCount: number;
    failedCount: number;
    message?: string | null;
    createdAt?: string;
    updatedAt?: string;
}


export interface GenerationPlanChapter {
    chapterId: number;
    title: string;
    status: 'PENDING' | 'RUNNING' | 'SUCCESS' | 'FAILED' | 'STALE';
    progress: number;
    attempts: number;
    generatedCount: number;
    message?: string | null;
}

export interface GenerationPlan {
    id: number;
    courseId: number;
    status: 'PENDING' | 'RUNNING' | 'PARTIAL' | 'SUCCESS' | 'FAILED';
    totalChapters: number;
    doneChapters: number;
    failedChapters: number;
    pendingChapters?: number;
    missingChapters?: number;
    message?: string | null;
    chapters: GenerationPlanChapter[];
}

export interface Profile {
    userId: number;
    username: string;
    nickname: string;
    email?: string | null;
    avatar?: string | null;
    role?: string;
}
