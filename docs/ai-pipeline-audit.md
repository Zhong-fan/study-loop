# AI 资料处理流水线审计

> 目标：回答“上传一份 PPT/PDF 后，到底发生了什么；为什么生成出来的题目学生做不了；应该怎么改”。
>
> 审计对象：`content-service`、`ai-service`、`practice-service` 当前代码与课程 8 的真实数据。
>
> 结论先说：**现在的出题链路只把“知识点名称 + 一小段证据引用”交给模型，没有把完整原文/章节结构交给它。** 模型只能靠猜来补场景，于是出现“题目引用 2.3.1、3.1.1.1，却不给任何上下文”的问题。

---

## 1. 当前真实流程

### 1.1 上传

入口：`MaterialController.upload` → `MaterialServiceImpl.upload`

1. 校验课程、文件后缀、大小。
2. 文件落盘。
3. 写 `material` 表，`course_id` / `chapter_id` 来自上传时选择。
4. 只有 `pdf / ppt / pptx` 会自动启动页面解析任务：
   ```java
   if ("pdf".equals(extension) || "ppt".equals(extension) || "pptx".equals(extension)) {
       parseTaskService.start(course.getUserId(), material.getId());
   }
   ```
5. **上传不会自动抽知识点，也不会自动出题。**

### 1.2 页面解析

入口：`MaterialParseServiceImpl.parseMaterial`

1. 读取 PDF/PPT 的文字层；没有文字层时走视觉解析。
2. 每一页调用 AI，产出 `PageDoc`：`text`、`blocks`、`formulas`、`tables`、`figures`、`emphasis`、`raw_questions`、`warnings`。
3. 页码由服务端回填，模型不能改。
4. 结果写 `material_page`。
5. 失败页标记 `NEEDS_REVIEW`，但不会阻塞后续步骤。

这一步的产物是“页文本 + 页内结构”，**没有文档级目录、章节树、上下文摘要**。

### 1.3 知识点抽取

入口：`KnowledgeController.extract-async` → `KnowledgeExtractTaskService` → `KnowledgeExtractServiceImpl`

前置条件很关键：**用户必须在课程页先选中一个章节，再对某份资料点「抽知识点」**。

实际执行：

1. 取这份资料所有非空页。
2. **按每 2 页一批**切分，最多 4 个批次并发调用 AI。
3. 每个批次最多返回 5 个知识点。
4. 名称/别名归一化后按课程去重；重复的只补证据。
5. 新知识点统一写入“用户当前选中的 chapterId”，**没有使用模型返回的 `chapter_title` / `parent_name`**。
6. 置信度映射成 `importance` 1–5。
7. 证据写 `knowledge_evidence`，最多保存 500 字。

结果：
- 知识点数量看起来很多（课程 8 有 150 个），但分布和章节结构不可靠；
- 会抽到「课程考核方式」「期末项目组队要求」这类非学科内容；
- 课程页只有“选中章节 → 看本章知识点”的隐藏入口，没有全局知识点浏览。

### 1.4 出题

入口：`QuestionController.generate` → `QuestionGenerateService`

前置条件：用户要在「题库」点「AI 生成」。

实际执行：

1. 取课程全部知识点和证据。
2. 按 `importance` 排序，**一次只取前 3 个知识点**。
3. 每个知识点单独调用一次 AI：
   - 只传 1 个知识点的 `id + name`；
   - 最多传 3 条证据，每条只有 `page + quote + signal`；
   - **不传该页完整原文，不传章节上下文，不传相邻知识点**。
4. 根据知识点类型和序号机械选择题型：
   - SKILL → BLANK / CODE
   - CASE → SUBJECTIVE / COMPOSITE
   - CONCEPT → SINGLE / JUDGE / BLANK / MULTIPLE 轮换
5. 每个知识点生成 2–3 题。
6. `QuestionDraftService.save` 落库，`review_status = PENDING`。
7. 由于前端审核入口被移除，这些 PENDING 题会直接出现在题库里。

### 1.5 展示

- 知识点：只在课程详情的章节下按需加载，没有独立的知识点页面/侧边栏。
- 题目：题库和学生端做题混在一起；错题本又是另一套列表。
- 题目上下文：`question.quote` 只有一句证据，`material_id/page_no` 有，但做题页不展示。

---

## 2. 当前提示词（逐字）

### 2.1 页面解析

System：

```text
你是一位课件解析器。你只输出 JSON 对象，不要输出解释、不要用 markdown 代码块。
字段必须严格符合给定的结构，signal 只能是 KEYWORD/VISUAL/REPEAT/EXAMPLE/OUTLINE。
```

User：

```text
请把下面这一页内容解析成 JSON，结构如下（不要省略字段）：
{
  "page": %d,
  "doc_type": "%s",
  "text": "整页纯文本",
  "blocks": [{"kind":"heading|paragraph|bullet|code|note","level":1,"text":"..."}],
  "formulas": [{"latex":"...","context":"..."}],
  "tables": [{"caption":"...","rows":[["表头","..."],["值","..."]]}],
  "figures": [{"caption":"...","desc":"..."}],
  "emphasis": [{"target":"被强调的内容","signal":"KEYWORD|VISUAL|REPEAT|EXAMPLE|OUTLINE","quote":"证据原文"}],
  "raw_questions": [{"text":"例题/思考题原文","has_answer":true,"answer_hint":"..."}],
  "warnings": ["识别不确定的地方"]
}

规则：
- 只依据原文，不要添加原文没有的知识；
- 原文里出现「重点/必考/掌握/考点」等词，记入 emphasis，signal 用 KEYWORD；
- 出现「例题/练习/思考题」，记入 raw_questions，并在 emphasis 里加一条 EXAMPLE；
- 公式用 LaTeX，表格保留行列结构；
- 识别不清的地方写进 warnings，不要猜。
```

### 2.2 知识点抽取

System：

```text
你是一位课程知识点抽取器。你只输出 JSON 数组，不要解释，不要 markdown 代码块。
每个元素都必须能从原文找到依据；找不到依据的不要输出。
```

User：

```text
从下面的课程资料里抽取知识点，输出 JSON 数组，每个元素结构：
{
  "name": "知识点名称（2~80 字）",
  "aliases": ["别名"],
  "chapter_title": "章节标题（能从原文看出才填）",
  "parent_name": "上级知识点（可空）",
  "type": "CONCEPT|METHOD|CALC|PROOF|CASE",
  "bloom": "REMEMBER|UNDERSTAND|APPLY|ANALYZE",
  "evidence": [{"material_id": %d, "page": 页码, "quote": "原文片段", "signal": "KEYWORD|VISUAL|REPEAT|EXAMPLE|OUTLINE"}],
  "confidence": 0.0~1.0
}

规则：
- 一个知识点至少一条 evidence，quote 必须是原文里真实出现的片段；
- 出现「重点/必考/掌握」的知识点，confidence 给高一些，signal 用 KEYWORD；
- 不要把整章标题当成知识点，粒度控制在「一节/一个概念/一种方法」；
- name 要像教材目录条目，不超过 20 字，不要整句照抄原文，不要带「重点：」这类前缀；
- 没有依据的不要输出，宁可少抽；
- 最多输出 5 个知识点，alias 最多 2 个，每条 evidence 只留 1 条，quote 不超过 80 字。

资料内容：
【第 N 页】
...
```

### 2.3 出题

System：

```text
你是一位命题老师。你只输出 JSON 数组，不要解释，不要 markdown 代码块。
每一道题都必须挂到给定的知识点上，不能引用列表外的知识点。
```

User：

```text
请基于下面的知识点出 %d 道题，题型为 %s。
题型要求：%s
目标认知层级：%s；同一批题尽量不要集中在同一层。
每道题输出一个对象，全部放在一个 JSON 数组里，结构：
{
  "type": "%s",
  "stem": "题干",
  "options": ["选项A","选项B"],
  "answer": ["A"],
  "total_score": 2,
  "difficulty": 1~5,
  "bloom": "REMEMBER|UNDERSTAND|APPLY|ANALYZE",
  "source": "AI",
  "knowledge": [{"knowledge_id": 数字, "weight": 0~1, "role": "PRIMARY|RELATED|CONFUSABLE"}],
  "sub_questions": [{"no":1,"stem":"...","score":8,"answer":"...","rubric":[{"point":"...","score":4,"knowledge_id":数字}]}],
  "evidence": [{"material_id": 1, "page": 1, "quote": "原文片段"}],
  "explain": "为什么出这道题（结合证据）"
}

规则：
- 只能使用下面列出的 knowledge_id；
- 单选/判断 1 个知识点，多选 2~3 个，综合题 5~8 个（1 主考点 + 若干关联 + 1 易混）；
- 综合题必须有小问 sub_questions，小问分值之和等于 total_score，每个小题的评分点分值之和等于该小题分值；
- evidence 至少一条，页码和原文要来自上面的证据；
- 题干用中文；选择题提供 4 个选项，其他题型不要 options。

可用知识点：
- id=...：...
原文证据：
- 知识点 ...：第 32 页「完成概要设计，重点完成“2.3.1、3.1.1.1、3.1.2.1和4.1.1”」信号 KEYWORD
```

---

## 3. 为什么题目不合要求

### 3.1 模型拿到的上下文严重不足

以题 339 为例：

- 题干：某项目组按规范编制概要设计说明书，设计人员已完成 2.3.1、3.1.1.1、3.1.2.1 三个章节，还缺哪一个？
- 传给模型的证据只有：
  ```text
  完成概要设计，重点完成“2.3.1、3.1.1.1、3.1.2.1和4.1.1”
  ```
- 模型不知道：
  - 这是什么项目；
  - 概要设计说明书包含哪些章节；
  - 2.3.1 等编号分别是什么内容；
  - 为什么这些是“重点”。

于是模型只能编一个“某项目组自查”的场景，把缺失项变成“4.1.1”这种编号游戏。学生没有原文，当然做不了。

### 3.2 生成粒度是“知识点”，不是“可作答情境”

`QuestionGenerateService` 每个知识点单独调用一次 AI，只传：
- 一个知识点名称；
- 最多三条 80 字证据引用。

它没有传：
- 该页完整原文；
- 该节标题链；
- 同一节的其他概念；
- 原始例题/案例；
- 术语定义。

提示词也没有要求“题干必须自包含”。相反，它鼓励模型“基于知识点”发挥，结果就是大量“根据知识点 X，下列说法正确的是”这类题。

### 3.3 章节结构在入库时丢失

AI 返回了 `chapter_title` 和 `parent_name`，但 `KnowledgeExtractServiceImpl.buildKnowledge` 没有使用，统一写入调用时传的 `chapterId`。

这导致：
- 同一份资料跨章节的知识点被塞进一个章节；
- 知识点没有父子关系；
- 后续无法做“按章节/知识点复习”；
- 题库侧只有知识点 id，没有可读的章节路径。

### 3.4 知识点抽取的批次与上限不合理

- 每 2 页一次 AI，最多 5 个知识点；
- 4 个批次并发，彼此看不到上下文；
- 行政内容（考核方式、组队要求、实验提交）也会被当成知识点；
- 没有文档级目录/outline，无法判断“这一页属于哪一节”。

### 3.5 质量门只有“格式正确”，没有“能作答”

当前校验：
- JSON Schema；
- 证据 quote 是否是原文子串；
- 分值加总；
- 题干去重。

没有校验：
- 不看原文能否作答；
- 题干是否出现“原文/课件/第 X 页/如图”等外部引用；
- 条件是否完整；
- 选择题干扰项是否同质；
- 答案是否唯一；
- 是否只是复述知识点名称。

### 3.6 出题题型是机械轮换

`chooseType` 按知识点类型和序号轮换：
- SKILL → BLANK / CODE
- CASE → SUBJECTIVE / COMPOSITE
- CONCEPT → SINGLE / JUDGE / BLANK / MULTIPLE

这会让“适合出选择题的概念”被强行出成填空，或把没有编程要求的 SKILL 出成代码题。题型应该由**内容适合什么**决定，不是由 index 决定。

### 3.7 没有真正的“生成后审核”

`QuestionDraftService` 写入 `review_status = PENDING`，但审核入口被移除，导致：
- 学生端能直接看到 PENDING 题；
- 没有“题目可作答性”的人工/自动复核；
- 生成失败/低质量题混在题库里。

---

## 4. 建议的完整流水线

### 4.1 状态机

```text
上传
  ↓
解析结构（页/幻灯片 + 标题层级 + 表格/公式/例题）
  ↓
生成文档目录（章 → 节 → 知识点候选）
  ↓
知识点抽取（按节，不按 2 页；带定义/条件/例子/证据）
  ↓
题目生成（按知识点 + 完整节上下文；强制自包含）
  ↓
独立质检（不带原文，只看题干能否作答）
  ↓
通过 → ACCEPTED 入库
失败 → REJECTED / 重写一次 / 人工复核
  ↓
学生端：知识点树 + 题目回顾
```

上传后应该由一条 **pipeline task** 串起来，前端显示：

```text
解析中 3/26 页
知识点 12 个
生成题目 8 道
质检通过 6 道
```

而不是现在“上传成功，后台解析中”之后没有下文。

### 4.2 数据/接口改动

1. `material` 增加 `pipeline_status`、`pipeline_error`、`pipeline_progress`。
2. `page` 增加文档级结构：`doc_title`、`section_path`、`slide_no`。
3. `knowledge` 写入真实的 `chapter_id` / `parent_id` / `section_path`。
4. `question` 增加：
   - `context`（题目依据的完整上下文，不是一句 quote）；
   - `quality_status`（PASS/REVIEW/REJECT）；
   - `self_contained`（是否通过无原文作答检查）。
5. 出题请求增加：
   - `source_context`（该知识点所属节的完整文本）；
   - `source_title`；
   - `neighbor_concepts`；
   - `raw_examples`。
6. 生成接口按节批处理，不再每个知识点单独请求。

### 4.3 不造假数据的迁移方式

- 不 seed 假知识点/假题。
- 保留原始资料和解析页。
- 把当前 `PENDING` 且未通过质检的题标为 `REJECTED`，不直接展示。
- 用新流水线重新跑 5 门真实课程。
- 旧题不物理删除，保留审计；学生端只展示 `ACCEPTED`。

---

## 5. 提示词 v2

### 5.1 文档目录/章节抽取（新增）

System：

```text
你是一位课程资料结构分析器。你只输出 JSON，不要解释，不要 markdown 代码块。
你的任务是还原这份资料真实的章节目录，而不是总结内容。
```

User：

```text
下面是同一份课程资料的第 {start_page}-{end_page} 页。
请输出它在整份资料中的结构，严格基于标题、编号、幻灯片标题和页内层级：

{
  "doc_title": "资料标题",
  "sections": [
    {
      "section_path": ["第1章 ...", "1.2 ...", "1.2.3 ..."],
      "title": "本节标题",
      "start_page": 1,
      "end_page": 3,
      "summary": "本节讲了什么，80字以内",
      "is_subject_content": true
    }
  ]
}

规则：
- 只依据原文的标题/编号/层级，不要凭常识补章节；
- 考核方式、成绩构成、组队要求、提交时间等行政内容标为 is_subject_content=false；
- 同一节跨页时合并；
- 找不到标题就保留空 section_path，不要编造；
- 输出 JSON 数组或对象必须能被 JSON.parse 解析。

资料页面：
{页面文本}
```

### 5.2 知识点抽取 v2

System：

```text
你是一位课程知识点抽取器。你只输出 JSON 数组，不要解释，不要 markdown 代码块。
知识点必须来自给定章节，必须能被原文支撑，必须能独立解释。
```

User：

```text
下面是同一节（section_path={section_path}）的完整原文，不是摘要。
请抽取这一节的知识点，输出：

{
  "name": "2~40字，教材目录式名称",
  "aliases": ["别名，最多3个"],
  "section_path": ["第1章 ...", "1.2 ...", "1.2.3 ..."],
  "type": "CONCEPT|METHOD|CALC|PROOF|CASE",
  "bloom": "REMEMBER|UNDERSTAND|APPLY|ANALYZE",
  "definition": "用原文解释这个知识点是什么",
  "conditions": ["成立条件/前提/适用范围"],
  "formula": "公式，没有就空字符串",
  "example": "原文例子/案例，没有就空字符串",
  "common_mistake": "易错点，没有就空字符串",
  "evidence": [{"page": 页码, "quote": "原文片段", "signal": "KEYWORD|VISUAL|REPEAT|EXAMPLE|OUTLINE"}],
  "confidence": 0.0~1.0
}

规则：
- 只抽学科知识；考核方式、组队、提交时间、行政通知不要；
- 粒度是“一个概念/一种方法/一个案例”，不要整章；
- definition 必须能在原文找到依据，不能只写名称；
- 如果原文只有标题没有解释，不要抽，宁缺毋滥；
- 每个知识点至少 1 条 evidence，quote 必须逐字出现在原文；
- 一节最多 8 个知识点，按重要性排序。

章节原文：
{section_text}
```

### 5.3 出题 v2（核心）

System：

```text
你是一位命题老师。你只输出 JSON 数组，不要解释，不要 markdown 代码块。
你出的每道题都必须让没有看过原始资料的学生仅凭题干就能作答。
```

User：

```text
请基于下面这一节完整资料出 {count} 道题，题型 {type}。

【本节标题】
{section_path}

【本节完整原文】
{section_text}

【知识点】
{knowledge_json}

【原始例题/案例】
{raw_examples}

硬性规则：
1. 题干必须自包含：把作答所需的背景、定义、条件、数据、场景全部写进题干。
2. 禁止出现“原文、课件、资料、第X页、如图所示、上述材料、根据知识点X”等依赖外部资料的表述。
3. 如果题目使用案例，必须把案例事实完整写进题干，不能只写“某项目”。
4. 如果原文不足以支撑一道可作答的题，返回空数组 []，不要编造。
5. 选择题必须有 4 个同质选项；错误选项要明确错误，不能靠“以上都对/以上都错”凑数。
6. 答案必须唯一，且能从题干和知识点定义推出；主观题给分点必须可核对。
7. 不要直接考“知识点名称”或章节编号；要考理解、应用、辨析。
8. 题型不合适就换题型，不要为了满足题型硬出题。

输出：
{
  "type": "SINGLE|MULTIPLE|JUDGE|BLANK|SUBJECTIVE|COMPOSITE",
  "stem": "完整题干",
  "options": ["..."],
  "answer": ["..."],
  "explain": "答案依据与解析",
  "difficulty": 1-5,
  "bloom": "REMEMBER|UNDERSTAND|APPLY|ANALYZE",
  "knowledge": [{"knowledge_id": 1, "role": "PRIMARY"}],
  "evidence": [{"page": 1, "quote": "原文片段"}],
  "self_check": {
    "can_answer_without_source": true,
    "missing_conditions": [],
    "ambiguity_notes": []
  }
}
```

### 5.4 独立质检（新增，必须做）

System：

```text
你是一名严格的题目质检员。你看不到原始资料，只能看题干、选项、答案。
你的任务不是解题，而是判断“一个没看过资料的学生能否作答”。
```

User：

```text
题目：
{question_json}

请检查并输出：
{
  "pass": true/false,
  "reasons": ["..."],
  "checks": {
    "self_contained": true/false,
    "external_reference": true/false,
    "answer_unique": true/false,
    "conditions_complete": true/false,
    "distractors_plausible": true/false,
    "not_memorizing_title": true/false
  },
  "suggested_fix": "如果不通过，给出一条最小修改建议"
}

判定标准：
- 题干出现“原文/课件/第X页/如图/上述材料” → self_contained=false；
- 解题需要题外知识 → conditions_complete=false；
- 多个选项都能成立 → answer_unique=false；
- 只考知识点名称/章节编号 → not_memorizing_title=false；
- 任何一项 false，pass=false。
```

---

## 6. 题库/错题本合并与命名

现状：
- 题库 = 所有题 + 编辑/删除
- 错题本 = 最后一次作答未满分的题
- 学生要做题还要去「做题」页重新选课程/章节

建议合并成一个学生端页面：

```text
题目回顾
├─ 左侧：知识点树（课程 → 章节 → 知识点）
├─ 顶部筛选：全部 / 没做 / 生疏 / 熟悉 / 错题
├─ 主区：题目卡片
└─ 操作：开始本章练习 / 重练错题
```

命名建议：

- **「知识点」**：合适，学生熟悉，不要改成“知识图谱”（当前没有图谱）。
- **「题目回顾」**：只在“看做过/错过的题”时合适；如果这个页面包含全部题和未做题，叫 **「题目」** 更准确。
- 备选：
  - `题目` + `知识点`（最稳）
  - `题目回顾` + `知识清单`（偏复习）
  - `错题回顾` + `知识点`（只保留错题时）

我不建议继续保留「题库 / 错题本 / 做题」三个入口，它们对学生的区别不清晰。

---

## 7. 推荐落地顺序

1. 先修出题上下文：出题请求带 `source_context`，题干自包含规则 + 质检。
2. 修知识点归属：使用 `chapter_title`/`section_path`，不要再统一塞到当前 chapterId。
3. 修流水线：上传 → 结构 → 知识点 → 出题 → 质检，一条任务可观测。
4. 修 UI：知识点树 + 题目回顾；去掉题库/错题本重复入口。
5. 用五门真实课程重新跑，不 seed 假数据；旧 PENDING 题标记拒绝，不直接展示。

---

## 8. 一句话总结

**不是模型不会出题，是我们在出题时只给了它“知识点名字 + 一句 80 字引用”，却要求它产出“学生不看资料也能做”的题。** 这必然导致题目引用原文编号、编造场景、条件缺失。修复的核心不是换模型，而是把完整章节上下文交给模型，并增加“无原文可作答”的质检门。
