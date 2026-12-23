import { downloadFile, http } from '@/utils/request';
import type {
    AiConfig,
    AiProfile,
    AiStatus,
    AnswerResult,
    CalendarDay,
    Chapter,
    Course,
    DailyStats,
    DueQueue,
    GenerationPlan,
    GenerationTask,
    GenerateResult,
    Knowledge,
    KnowledgeEvidence,
    LoginResult,
    Mastery,
    Material,
    MaterialPage,
    NotificationPage,
    Overview,
    Profile,
    PageResult,
    PageSearchHit,
    ParseStatus,
    Question,
    QuizDetail,
    QuizResult,
    TrendPoint,
    User
} from './types';

/** 账号 */
export const login = (data: { username: string; password: string }) =>
    http.post<LoginResult>('/auth/login', data);

export const register = (data: { username: string; password: string; nickname?: string }) =>
    http.post<number>('/auth/register', data);

export const getProfile = () => http.get<Profile>('/profile');
export const updateProfile = (data: { nickname?: string; email?: string; avatar?: string }) =>
    http.put<Profile>('/profile', data);

export const uploadAvatar = (file: File) => {
    const body = new FormData();
    body.append('file', file);
    return http.post<Profile>('/profile/avatar', body, { headers: { 'Content-Type': 'multipart/form-data' } });
};

/** 课程 */
export const getCourses = (params: { page: number; size: number; keyword?: string }) =>
    http.get<PageResult<Course>>('/courses', params);

export const createCourse = (data: object) => http.post<number>('/courses', data);

export const updateCourse = (id: number, data: object) => http.put<void>(`/courses/${id}`, data);

export const deleteCourse = (id: number) => http.delete<void>(`/courses/${id}`);

/** 章节 */
export const getChapters = (courseId: number) => http.get<Chapter[]>(`/courses/${courseId}/chapters`);

export const createChapter = (courseId: number, data: object) =>
    http.post<number>(`/courses/${courseId}/chapters`, data);

export const updateChapter = (id: number, data: { title: string; sort?: number }) =>
    http.put<void>(`/chapters/${id}`, data);

export const deleteChapter = (id: number) => http.delete<void>(`/chapters/${id}`);

/** 资料 */
export const getMaterials = (courseId: number) => http.get<Material[]>('/materials', { courseId });

export const getMaterialParseStatus = (id: number) => http.get<ParseStatus>(`/materials/${id}/parse-status`);

export const getAssessment = (courseId: number) => http.get(`/courses/${courseId}/assessment`);

export const extractAssessment = (courseId: number, materialId: number) =>
    http.post(`/courses/${courseId}/assessment/extract`, {}, { params: { materialId }, timeout: 300000 });

export const uploadMaterial = (form: FormData) =>
    http.post<number>('/materials', form, { headers: { 'Content-Type': 'multipart/form-data' }, timeout: 180000 });

export const setMaterialTeacherProvided = (id: number, value: boolean) =>
    http.put<void>(`/materials/${id}/teacher-provided?value=${value}`, {});

export const setMaterialSourceScope = (id: number, scope: string) =>
    http.put<void>(`/materials/${id}/source-scope?scope=${scope}`, {});

export const deleteMaterial = (id: number) => http.delete<void>(`/materials/${id}`);

export const requestMaterialOcr = (id: number) => http.post<Record<string, any>>(`/materials/${id}/ocr`);

export const getMaterialPages = (id: number) => http.get<MaterialPage[]>(`/materials/${id}/pages`);

export const searchMaterial = (id: number, keyword: string) =>
    http.get<PageSearchHit[]>(`/materials/${id}/search`, { keyword });

/** 题目 */
export const getQuestions = (params: object) => http.get<PageResult<Question>>('/questions', params);

export const importQuestions = (form: FormData) => http.post('/questions/import/excel', form);
export const exportQuestions = (params: { courseId?: number | null; type?: string | null }) => {
    const query = new URLSearchParams();
    if (params.courseId) query.set('courseId', String(params.courseId));
    if (params.type) query.set('type', params.type);
    return downloadFile(`/questions/export?${query.toString()}`, 'questions.xlsx');
};
export const exportWrongQuestions = (params: { courseId?: number | null }) => {
    const query = new URLSearchParams();
    if (params.courseId) query.set('courseId', String(params.courseId));
    return downloadFile(`/questions/wrong-book/export?${query.toString()}`, 'wrong-questions.xlsx');
};

export const downloadQuestionTemplate = () =>
    downloadFile('/questions/template/excel', 'question-import-template.xlsx');
export const generateQuestions = (courseId: number, limit = 2, chapterId?: number | null) =>
    http.post<GenerateResult>('/questions/generate', {}, { params: { courseId, limit, chapterId: chapterId || undefined }, timeout: 300000 });

export const createQuestion = (data: object) => http.post<number>('/questions', data);

export const getQuestion = (id: number) => http.get<Question>(`/questions/${id}`);
export const getWrongQuestions = (courseId?: number | null, chapterId?: number | null, date?: string | null, knowledgeId?: number | null) => {
    const query = new URLSearchParams();
    if (courseId) query.set('courseId', String(courseId));
    if (chapterId) query.set('chapterId', String(chapterId));
    if (date) query.set('date', date);
    if (knowledgeId) query.set('knowledgeId', String(knowledgeId));
    return http.get<Question[]>(`/questions/wrong-book${query.toString() ? `?${query}` : ''}`);
};

export const getWrongBookPage = (params: {
    page: number;
    size: number;
    courseId?: number | null;
    chapterId?: number | null;
    date?: string | null;
    knowledgeId?: number | null;
    type?: string | null;
}) => http.get<PageResult<Question>>('/questions/wrong-book/page', params);

export const reviewQuestion = (id: number, status: 'ACCEPTED' | 'REJECTED' | 'PENDING') =>
    http.put<void>(`/questions/${id}/review?status=${status}`, {});

export const updateQuestion = (id: number, data: object) => http.put<void>(`/questions/${id}`, data);

export const deleteQuestion = (id: number) => http.delete<void>(`/questions/${id}`);

/** 复习 */
export const getDueQuestions = (limit = 20, courseId?: number | null) =>
    http.get<DueQueue>('/review/due-questions', { limit, courseId });

export const submitQuestionAnswer = (questionId: number, answer: string[], costMs: number) =>
    http.post<AnswerResult>(`/review/questions/${questionId}/answer`, { answer, costMs });

export const rateQuestion = (questionId: number, rating: number, costMs: number, userAnswer?: string | null) =>
    http.post<AnswerResult>(`/review/questions/${questionId}/rate`, { rating, costMs, userAnswer });

/** 统计 */
export const getOverview = (courseId?: number | null) =>
    http.get<Overview>('/review/stats/overview', { courseId });
export const getWeakChapters = (courseId?: number | null) =>
    http.get<any[]>('/review/stats/weak-chapters', { courseId });

export const getTrend = (days = 30, courseId?: number | null) =>
    http.get<TrendPoint[]>('/review/stats/trend', { days, courseId });
export const getCalendar = (month: string, courseId?: number | null) =>
    http.get<CalendarDay[]>('/review/stats/calendar', { month, courseId });
export const getDailyStats = (date: string, courseId?: number | null) =>
    http.get<DailyStats>('/review/stats/daily', { date, courseId });

/** 自测组卷 */
export const createQuiz = (data: { courseId: number; count?: number; title?: string; blueprint?: any; questionIds?: number[] }) =>
    http.post<number>('/quizzes', data);

export const getQuiz = (id: number) => http.get<QuizDetail>(`/quizzes/${id}`);
export const getQuizResult = (id: number) => http.get<QuizResult>(`/quizzes/${id}/result`);
export const selfReviewExam = (examId: number, courseId: number, ratings: Record<number, number>, answers?: Record<number, string>) =>
    http.post<number>(`/quizzes/from-exam/${examId}/self-review`, { courseId, ratings, answers });

export interface ExamPaperStart {
    mode: 'QUIZ' | 'SELF_REVIEW';
    quizId?: number;
    examId: number;
    courseId: number;
    objectiveCount: number;
    selfReviewCount: number;
    message?: string;
}
export const createQuizFromExam = (examId: number, courseId: number, title: string) =>
    http.post<ExamPaperStart>(`/quizzes/from-exam/${examId}`, {}, { params: { courseId, title } });

export const submitQuiz = (id: number, answers: object[]) =>
    http.post<QuizResult>(`/quizzes/${id}/submit`, { answers });
export const selfReviewQuiz = (quizId: number, ratings: Record<number, number>) =>
    http.post<number>(`/quizzes/${quizId}/self-review`, { ratings });

/** 知识点（节） */
export const getKnowledgeByChapter = (chapterId: number) => http.get<Knowledge[]>('/knowledge', { chapterId });

export const getKnowledgeByCourse = (courseId: number) => http.get<Knowledge[]>('/knowledge/by-course', { courseId });

export const getKnowledgeChains = (courseId: number, chapterId: number) =>
    http.get<any[]>('/knowledge/chains', { courseId, chapterId });
export const consolidateKnowledgeChains = (courseId: number, chapterId: number) =>
    http.post<any>('/knowledge/chains/consolidate', {}, { params: { courseId, chapterId }, timeout: 300000 });
export const getKnowledgeChainSummary = (courseId: number) =>
    http.get<any>('/knowledge/chains/summary', { courseId });
export const getChainCoverage = (courseId: number) =>
    http.get<any[]>('/questions/chain-coverage', { courseId });

export const createKnowledge = (courseId: number, data: object) =>
    http.post<number>(`/knowledge/${courseId}`, data);

export const updateKnowledge = (id: number, data: object) => http.put<void>(`/knowledge/${id}`, data);

export const deleteKnowledge = (id: number) => http.delete<void>(`/knowledge/${id}`);

/** 覆盖与调度 */
export const getCoverage = (courseId?: number | null) => http.get('/insight/coverage', { courseId });

export const getWeakKnowledge = (courseId?: number | null) => http.get('/insight/weak', { courseId });
export const getMastery = (courseId?: number | null) => http.get<Mastery[]>('/insight/mastery', { courseId });
export const getTransfer = (courseId?: number | null) => http.get('/insight/transfer', { courseId });

export const resetMastery = (knowledgeId: number) =>
    http.delete(`/insight/mastery/knowledge/${knowledgeId}`);
export const getExams = (courseId: number) => http.get('/exams', { courseId });
export const createExam = (data: any) => http.post('/exams', data);
export const deleteExam = (id: number) => http.delete(`/exams/${id}`);
export const importExam = (id: number, materialId: number) =>
    http.post(`/exams/${id}/import?materialId=${materialId}`, {});
export const getExamDistribution = (id: number) => http.get(`/exams/${id}/distribution`);
export const getExamItems = (id: number) => http.get<any[]>(`/exams/${id}/items`);

export const getPredict = (courseId: number, size: number) =>
    http.get('/review/predict', { courseId, size });

export const createPredictionPaper = (courseId: number, size: number) =>
    http.post<any>('/review/predict/papers', {}, { params: { courseId, size } });

export const getPredictionPapers = (courseId?: number | null) =>
    http.get<any[]>('/review/predict/papers', courseId ? { courseId } : {});

export const getPredictionPaper = (id: number) =>
    http.get<any>(`/review/predict/papers/${id}`);

export const deletePredictionPaper = (id: number) =>
    http.delete<void>(`/review/predict/papers/${id}`);

/** 知识点证据：出处页码与原文 */
export const getKnowledgeEvidence = (courseId: number) =>
    http.get<KnowledgeEvidence[]>('/knowledge/evidence', { courseId });

/** 按知识点生成题目草稿（多知识点、带评分点） */
export const startGenerateTask = (courseId: number, chapterId: number | null, limit = 2) =>
    http.post<number>('/questions/generate-async', {}, { params: { courseId, chapterId: chapterId || undefined, limit } });

export const getLatestPlan = (courseId: number) =>
    http.get<GenerationPlan | null>('/questions/plans/latest', { courseId });

export const resumePlan = (id: number) => http.post<number>(`/questions/plans/${id}/resume`);

export const getGenerateTask = (id: number) => http.get<GenerationTask>(`/questions/generate-tasks/${id}`);

export const aiGenerateDrafts = (data: object) =>
    http.post('/questions/generate-drafts', data, { timeout: 300000 });

/** 草稿存入题库（含知识点关联与评分点） */
export const saveDrafts = (courseId: number, chapterId: number | null, drafts: any[]) =>
    http.post('/questions/from-drafts', drafts, { params: { courseId, chapterId } });

export const getNotifications = (page = 1, size = 10) =>
    http.get<NotificationPage>('/insight/notifications', { page, size });

export const markNotificationsRead = () => http.post('/insight/notifications/read-all');

/** 教育 AI */
export const getAiStatus = () => http.get<AiStatus>('/ai/status');
export const getAiConfig = () => http.get<AiConfig>('/ai/config');
export const getAiProfiles = () => http.get<AiProfile[]>('/ai/config/profiles');
export const createAiProfile = (data: object) => http.post<AiProfile>('/ai/config/profiles', data);
export const updateAiProfile = (id: number, data: object) => http.put<AiProfile>(`/ai/config/profiles/${id}`, data);
export const activateAiProfile = (id: number) => http.post<AiConfig>(`/ai/config/profiles/${id}/activate`);
export const deleteAiProfile = (id: number) => http.delete<AiConfig>(`/ai/config/profiles/${id}`);
export const saveAiConfig = (data: object) => http.put<AiConfig>('/ai/config', data);
export const testAiConfig = (data: object) => http.post('/ai/config/test', data);
export const getAiModels = (data: object) => http.post<{ models: string[]; model: string }>('/ai/config/models', data);


export const aiGradeQuestion = (id: number, answer: string) =>
    http.post(`/review/questions/${id}/ai-grade`, { answer });

/** 管理员 */
export const getUsers = () => http.get<User[]>('/admin/users');

export const setUserStatus = (id: number, deleted: 0 | 1) =>
    http.put<void>(`/admin/users/${id}/status?deleted=${deleted}`);

export const setUserRole = (id: number, role: 'STUDENT' | 'ADMIN') =>
    http.put<void>(`/admin/users/${id}/role?role=${role}`);

/** 页面解析：建异步任务，前端用 getPageParseTask 轮询 */
export const splitMaterialToc = (id: number) =>
    http.post<number[]>(`/materials/${id}/split-toc`, {}, { timeout: 300000 });

export const parseMaterial = (id: number) => http.post<{ taskId: number; status: string }>(`/materials/${id}/parse`);

export const getPageParseTask = (taskId: number) => http.get<ParseStatus>(`/materials/page-parse/tasks/${taskId}`);

export const extractKnowledgeAsync = (courseId: number, chapterId: number, materialId: number) =>
    http.post<number>('/knowledge/extract-async', {}, { params: { courseId, chapterId, materialId } });

/** 资料级抽取：一份资料拆到多个章节时按页面所在章节逐章建任务 */
export const extractMaterialKnowledgeAsync = (courseId: number, materialId: number, chapterId?: number | null) =>
    http.post<number[]>('/knowledge/extract-material-async', {}, {
        params: { courseId, materialId, ...(chapterId ? { chapterId } : {}) }
    });

export const retryFailedKnowledge = (courseId: number) =>
    http.post<{ retried: number; skipped: number }>('/knowledge/retry-failed', {}, { params: { courseId } });

export const getLatestKnowledgeTasks = (materialIds: number[]) =>
    http.get<Record<number, any>>('/knowledge/tasks/latest-batch', { materialIds: materialIds.join(',') });

export const getLatestKnowledgeTask = (materialId: number) =>
    http.get('/knowledge/tasks/latest', { materialId });

export const getKnowledgeTask = (id: number) => http.get(`/knowledge/tasks/${id}`);
