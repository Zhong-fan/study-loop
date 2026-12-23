# 五门课程内容治理方案

> 范围说明：这五门课是本次数据清理的样例，不是要做一个通用内容摄取平台。本文和脚本只服务这一批目录，不作为产品需求或通用架构。

> 扫描器：`scripts/scan_course_content.py`
> 产物：`runtime/content-manifest/manifest.json`、`manifest.csv`、`report.md`

## 1. 结论：课件只是少数，不能全量入库

五门课目录合计约 7,913 个可识别文件，真正的主来源（SYLLABUS/LECTURE/REVIEW）只有 43 份：39 份课件/讲义、2 份大纲、2 份复习提纲。其余大部分是作业、实验报告、代码项目、截图、依赖和压缩包。

典型噪声：

- 操作系统：`deepseek/` 下 79 份 AI 整理副本、`tmp/` 截图、实验编译产物
- 计算机网络：作业本照片、微信图片、pcap、`deepseek/` 实验记录
- 软件质量：`实验/` 1,210 份文件，其中 947 份是源码/截图/构建产物
- 系统集成：`实验/` 258 份文件，大量 Spring Demo 源码与重复压缩包
- 信息技术服务管理：`Lecture7/iTop-3-2-源码/` 5,627 份 PHP/JS/依赖文件

如果直接把这些都解析、切片、出题，知识点会被“组队要求、实验提交、源码函数、截图文字”污染。

## 2. 来源分类

| 类型 | 判定 | 用途 | 是否进知识库 |
|---|---|---|---|
| `LECTURE` | 第 X 章/讲 PPT、Lecture PDF、Topic PPT | 知识点主来源 | 是，优先 |
| `REVIEW` | 复习提纲 | 考试范围/重点 | 是，高权重 |
| `TEXTBOOK` | 教材 PDF | 定义、背景、公式补充 | 只取关键章节，不逐页切题 |
| `ASSIGNMENT` | 作业、作业本、作业图片、答案 | 题型、易错点、应用题情境 | 否，仅参考 |
| `LAB` | 实验指导、实验报告、实验代码 | 应用/案例题、实践题 | 否，仅参考 |
| `PROJECT` | iTop 源码、Spring Demo、示例工程 | 只取 README/手册/关键配置 | 否，源码跳过 |
| `NOISE` | 截图、考场记录、exe、bin、临时文件 | 不处理 | 否 |

### 作业/实验怎么用

作业和实验不是“知识主来源”，但有三个价值：

1. **题型参考**：老师实际怎么问、选项怎么设。
2. **应用情境**：实验步骤、故障排查、代码任务可以转化为应用题。
3. **易错点**：作业/实验报告里的错误和修正，可以用来设计干扰项。

生成题目时给来源打标：

```text
source_type: LECTURE | REVIEW | TEXTBOOK | ASSIGNMENT | LAB
```

学生端可以只显示题目，不暴露来源标签；审计时能查到题目来自哪类材料。

## 3. 五门课盘点

### 操作系统

- 主课件：第 1–7 章 PPT，共 7 份；第 3 章在 `第3章 处理机调度与死锁.rar`，已用 7z 解出主 deck。**第 8 章没有 deck**，只有作业参考答案提到“第七、八章”。
- 大纲：`2020-2021-1操作系统原理学期授课计划.doc`、`JK160350-计算机操作系统原理教学大纲（计科）.docx`，作为考纲主来源。
- 教材：汤小丹《计算机操作系统》与 `Operating System Concepts`，共 4 个版本，去重后保留 1–2 份。
- 作业：27 份，全部只作参考。
- 实验：42 份，含 C 代码、报告、编译产物，只取实验指导/报告。
- 噪声：`deepseek/` 79 份副本、`tmp/` 截图，跳过。

### 计算机网络

- 主课件：第 1–6、8、9 讲，共 8 份；**第 7 讲缺失**。
- 重复：根目录 1–3 讲与 `计算机网络ppt2026/` 内 1–3 讲重复，保留根目录版本；zip 与解压目录重复。
- 教材：谢希仁《计算机网络》第 5 版，作参考。
- 作业：42 份，多为作业本照片/PDF，只作题型参考。
- 实验：5 份，含 pcap、Python、文本记录，只作应用参考。

### 软件质量保证与测试

- 主课件：Topic 2、3、4、6、7、8，共 6 份 PPT + 8 张课件图示（图示只作补充）。
- **Topic 1、Topic 5 缺失**；Topic 4 另有一张 13.6 MB JPG，不单独入库。
- 实验：1,210 份，含 JavaWeb 源码、测试报告、963 张截图；只取实验报告/测试用例。
- 噪声：`上课截图/` 21 张，跳过。

### 系统集成与优化

- 主课件：0–8 讲，共 9 份 PPT。
- 复习提纲：`复习提纲2025.pptx`、`实验/复习提纲2024.pptx`。
- 实验：258 份，含 Spring Boot/Dubbo/Docker Demo 源码；只取实验指导/报告/README。
- 压缩包：`midware.zip`、`shop-demo`、`第三部分.zip` 需列目录，不直接入库。
- 作业：1 份 Markdown，作参考。

### 信息技术服务管理

- 主课件：Lecture 1、2、3、4、7、8、9、10、11，共 9 份；**Lecture 5、6 缺失**。
- 教材/手册：iTop 操作手册、ITIL 实践 PDF，作实验参考。
- 噪声：`Lecture7/iTop-3-2-源码/` 5,627 份源码/依赖；`考场情况记录表.xls`；临时 PPT。
- `Lecture7-iTop部署.pptx` 是第 7 讲课件，不是源码。

### 评审后修正

- 去重改为哈希 + 同标题跨格式的并查集聚类，所有 `duplicate_of` 都指向最终 canonical，不再出现指向非 canonical 的悬挂链。
- 大纲/授课计划独立为 `SYLLABUS`，权重 1.0；不再落到 LAB 0.3。
- `deepseek/` 不再整目录跳过：只有重复副本才会因哈希去重被跳过，唯一内容保留为参考。
- 图片不再列入“主来源”；主来源只统计 INGEST/CONVERT。
- 超过 300MB 的压缩包（如 774MB `Lecture7.zip`）会登记为“被大小上限挡下”，不再静默消失。
- 章节缺口按课程预期讲次计算，能发现尾部缺口（OS 第 8 章、软件 Topic 1）。
- 视频/录播、源码压缩包、压缩包分别有 `VIDEO/PROJECT/ARCHIVE` 类型，不再混为一谈。

## 4. 处理流程

```text
目录扫描
  → manifest（类型/哈希/重复/章节提示）
  → 只对 LECTURE/REVIEW + 教材关键章节做解析
  → 按幻灯片/章节切块（不按 2 页）
  → 知识点抽取
  → 出题（题干自包含）
  → 独立质检
  → 学生端只展示 ACCEPTED
```

### 必须做的规则

1. **排除目录**：`node_modules/vendor/target/build/dist/bin/obj/.git/tmp/.gradle`。
2. **压缩包先列目录**：`.rar/.zip` 不直接上传；OS 第 3 章、网络 PPT zip、系统集成 demo 都要先展开。
3. **哈希去重**：同 SHA-256 只留一份；同标题近似重复优先 PPTX > PPT > PDF > DOCX，根目录 > 深层目录。
4. **图片不单独入库**：课件图示作为对应 PPT 的附件；截图/微信图片全部跳过。
5. **项目源码只取文档**：README、实验指导、部署手册；`iTop-3-2-源码` 全跳过。
6. **章节归属**：按 PPT 标题/编号映射；不能全塞当前 chapter。
7. **来源优先级**：LECTURE/REVIEW > TEXTBOOK > LAB > ASSIGNMENT；题目必须记录 `source_type`。

## 5. 运行扫描器

课程材料默认从已忽略的 `runtime/course-materials` 读取，也可以用 `CMMR_COURSE_ROOT_DIR` 指向本地目录：

```powershell
$env:CMMR_COURSE_ROOT_DIR = "D:\path\to\semester"
python scripts/scan_course_content.py --out runtime/content-manifest
```

输出：

- `manifest.json`：每条文件的类型、action、hash、重复关系、章节提示
- `manifest.csv`：方便人工筛选/导入
- `report.md`：按课程的主来源、参考来源、跳过项、章节缺口

### 按章节批量出题

```powershell
$env:ADMIN_PASSWORD = "你的管理员密码"
python scripts/generate_course_questions.py --course all --per-chapter 1
```

- 每个章节选重要度最高、页文本 ≥120 字的知识点
- 自动拒绝标题级上下文和乱码
- 通过 `/questions/from-drafts` 直接入库
- 默认跳过已有新题的章节，避免重复生成；`--force` 可重跑
- `--chapters 38,45` 可只跑指定章；`--dry-run` 只列计划

当前按章节生成 46 道，按章节去重后保留 32 道（同一章保留信息更完整的一题）；旧 261 道题仍在库中，尚未替换，避免新旧混在一起时误删可用内容。

## 5.1 新题抽查结果

- 32 道新题逐题核对，答案与解析基本一致
- 发现 #349、#354 的选项 C 有 PDF 乱码，已修正为“互不相干”“概要设计说明书”
- 新增选项乱码守卫，后续生成直接拒绝
- #348、#351 已软删除并标 REJECTED

## 6. 下一步

1. 处理缺口：OS 第 8 章、网络第 7 讲、软件 Topic 1/5、ITSM Lecture 5/6；已确认这些资料不在目录里，不能凭空生成，需标注“缺失”。OS 第 3 章 rar 已解出。
2. 将 LECTURE 清单导入 content-service，补齐当前只有 29 份的资料库。
3. material 已有 `source_type/source_priority`：LECTURE/REVIEW/TEXTBOOK 才自动抽知识点，LAB/ASSIGNMENT 只作参考。
4. 先重跑知识点，再重跑题目；LAB/ASSIGNMENT 只用于应用题。
5. 用 manifest 做验收：每道题都能回溯到某个 canonical 来源。

## 7. 从高星开源项目学什么

调研了 RAGFlow、MinerU、Docling、Unstructured、MarkItDown、LlamaIndex、Onyx、Ragas。只 borrow 方法，不引入它们的全栈。

### 采用

| 做法 | 来源 | 在我们的落地 |
|---|---|---|
| 按文档形态和扩展名路由 parser，每类有降级链 | RAGFlow、MinerU | PPT/PPTX 先走文本层；PDF 先文本层，扫描页再 OCR；代码/压缩包只登记 |
| 低成本快路 + 低置信度才上模型 | MinerU tier | 不让每页都跑 VLM；先 `pdfinfo`/PPT 文本层，失败/空白页再视觉解析 |
| 统一中间表示，保留 slide/page、标题路径、表格/图 | DoclingDocument | `material_page` + `section_path`，后续题目引用 `material_id + page_no + quote` |
| 按语义单元切块，超长才切；不要全局 overlap | Docling HybridChunker、Unstructured | 一页/一节一块；只有超过 token 上限才切，表格重复表头 |
| 父子块：小块检索，父块回填上下文 | RAGFlow、LlamaIndex | 出题时用整节 `source_context`，不是 80 字 quote |
| 文件指纹 + 多版本选主 | LlamaIndex docstore、自建规则 | SHA-256 去重；PPTX > PPT > PDF；根目录 > 深层副本 |
| 来源权重和角色标签 | Onyx、RAGFlow PageRank | LECTURE/REVIEW 为主，TEXTBOOK 补充，LAB/ASSIGNMENT 只作题型/情境 |
| 生成带 provenance + 支持度/覆盖度门禁 | Ragas | 每题带页码/quote；独立质检 + 知识点覆盖率抽样 |

### 不采用

- RAGFlow 全栈（Go + Elasticsearch + 复杂 Docker）——我们只需要它的配置模型。
- 全量 VLM 图片理解——先把文本课件跑通，图多字少的页再兜底。
- 知识图谱/RAPTOR/多向量——当前数据量和收益不匹配。
- 全局 overlap——会破坏 slide/题目边界，只在超长块内部 overlap。

### 来源权重（对应现有类型）

| 现有类型 | 角色 | 权重 | 生成时 |
|---|---|---:|---|
| LECTURE | primary | 0.9 | 主知识 + 主题目 |
| REVIEW | primary | 0.8 | 考点权重、覆盖检查 |
| TEXTBOOK | primary | 0.7 | 定义/公式补充 |
| LAB | supplement | 0.3 | 应用题/案例题，标注来源 |
| ASSIGNMENT | supplement | 0.4 | 题型/易错点参考 |
| PROJECT | supplement | 0.2 | 只取 README/手册 |
| NOISE | noise | 0 | 不解析 |

### 参考链接

- RAGFlow: https://github.com/infiniflow/ragflow · https://ragflow.io/docs/dataset_configuration
- MinerU: https://github.com/opendatalab/MinerU · https://opendatalab.github.io/MinerU/usage/tiers/
- Docling: https://github.com/docling-project/docling · https://docling-project.github.io/docling/concepts/chunking/
- Unstructured: https://github.com/Unstructured-IO/unstructured · https://docs.unstructured.io/open-source/core-functionality/chunking
- MarkItDown: https://github.com/microsoft/markitdown
- LlamaIndex: https://github.com/run-llama/llama_index · https://developers.llamaindex.ai/python/framework/module_guides/loading/ingestion_pipeline/
- Onyx: https://github.com/onyx-dot-app/onyx · https://docs.onyx.app/overview/core_features/internal_search
- Ragas: https://github.com/explodinggradients/ragas · https://docs.ragas.io/en/stable/concepts/metrics/available_metrics/
- 中文 OCR 备选：https://github.com/PaddlePaddle/PaddleOCR · https://github.com/VikParuchuri/marker
