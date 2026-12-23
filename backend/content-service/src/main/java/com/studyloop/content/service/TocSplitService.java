package com.studyloop.content.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.studyloop.content.client.AiChapterClient;
import com.studyloop.content.entity.Chapter;
import com.studyloop.content.entity.Material;
import com.studyloop.content.entity.MaterialPage;
import com.studyloop.content.mapper.ChapterMapper;
import com.studyloop.content.mapper.MaterialMapper;
import com.studyloop.content.mapper.MaterialPageMapper;
import com.studyloop.content.storage.FileStorage;
import com.studyloop.common.result.Result;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageTree;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * PDF 拆章：优先让 AI 根据页首文本识别章节；AI 失败时回退 PDF bookmarks。
 * 只创建章节并给 material_page 打 chapter_id，不改资料原件。
 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class TocSplitService {

    private static final Logger LOG = LoggerFactory.getLogger(TocSplitService.class);
    private static final Pattern CHAPTER_LEVEL_TITLE = Pattern.compile(
            "(?i)^\\s*(?:第\\s*[一二三四五六七八九十百0-9]+\\s*[章节篇讲部]|chapter\\s+\\d+|part\\s+\\d+"
                    + "|模块\\s*[一二三四五六七八九十0-9]+|topic[-_\\s]*\\d+|专题\\s*[一二三四五六七八九十0-9]+"
                    + "|\\d+\\s+\\S)");
    private static final Pattern SUBSECTION_TITLE = Pattern.compile("^\\s*\\d+(?:\\.\\d+)+");

    private final MaterialMapper materialMapper;
    private final MaterialPageMapper pageMapper;
    private final ChapterMapper chapterMapper;
    private final FileStorage fileStorage;
    private final AiChapterClient aiChapterClient;

    public TocSplitService(MaterialMapper materialMapper, MaterialPageMapper pageMapper,
                           ChapterMapper chapterMapper, FileStorage fileStorage,
                           AiChapterClient aiChapterClient) {
        this.materialMapper = materialMapper;
        this.pageMapper = pageMapper;
        this.chapterMapper = chapterMapper;
        this.fileStorage = fileStorage;
        this.aiChapterClient = aiChapterClient;
    }

    public List<Long> split(Long userId, Long materialId) {
        Material material = materialMapper.selectById(materialId);
        if (material == null || material.getDeleted() == 1 || !userId.equals(material.getUserId())) {
            throw new com.studyloop.common.exception.BizException(
                    com.studyloop.common.result.ErrorCode.NOT_FOUND, "资料不存在");
        }
        String fileType = material.getFileType() == null ? "" : material.getFileType().toLowerCase();
        if (!"pdf".equals(fileType) && !"pptx".equals(fileType) && !"ppt".equals(fileType)) {
            throw new com.studyloop.common.exception.BizException(
                    com.studyloop.common.result.ErrorCode.PARAM_ERROR, "只有 PDF/PPT 支持按目录拆章");
        }

        List<ChapterRange> ranges = splitByAi(userId, material);
        if (ranges.size() < 2 && "pdf".equals(fileType)) {
            ranges = splitByBookmarks(material);
        }
        if (ranges.size() < 2) {
            ranges = splitByHeadings(material);
        }
        if (ranges.size() < 2) {
            ranges = splitByFixedPages(material);
        }
        ranges = keepRangesWithPages(material, ranges);
        if (ranges.size() < 2) {
            return List.of();
        }
        return applyRanges(material, ranges);
    }

    /** 目录可能指向尚未解析出内容页的章节；这些章节不建章，否则知识点抽取会报“没有已解析的页面”。 */
    private List<ChapterRange> keepRangesWithPages(Material material, List<ChapterRange> ranges) {
        if (ranges.isEmpty()) {
            return List.of();
        }
        List<MaterialPage> pages = pageMapper.selectList(new QueryWrapper<MaterialPage>()
                .select("page_no")
                .eq("material_id", material.getId())
                .eq("user_id", material.getUserId()));
        List<Integer> pageNos = pages.stream()
                .map(MaterialPage::getPageNo)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        List<ChapterRange> result = new ArrayList<>();
        for (ChapterRange range : ranges) {
            if (pageNos.stream().anyMatch(no -> no >= range.startPage && no <= range.endPage)) {
                result.add(range);
            }
        }
        return result;
    }

    /** 没有识别出多个章节时，以资料标题生成/复用一章，并把资料页面归到这一章。 */
    public Long ensureSingleChapter(Material material) {
        String title = clean(material.getTitle());
        Chapter chapter = findOrCreateForSingle(material, title.isBlank() ? "课程资料" : title);
        pageMapper.update(null, new UpdateWrapper<MaterialPage>()
                .eq("material_id", material.getId())
                .eq("user_id", material.getUserId())
                .set("chapter_id", chapter.getId()));
        return chapter.getId();
    }

    /** 单章兜底仍沿用上传时的 Topic/讲次归并，避免“Topic-9 第1次 / 第2次”各建一章。 */
    private Chapter findOrCreateForSingle(Material material, String rawTitle) {
        String title = clean(rawTitle);
        if (title.length() > 50) {
            title = title.substring(0, 50);
        }
        String key = chapterKey(title);
        if (key != null) {
            for (Chapter candidate : chapterMapper.selectList(new QueryWrapper<Chapter>()
                    .eq("course_id", material.getCourseId()).eq("deleted", 0))) {
                if (key.equals(chapterKey(candidate.getTitle()))) {
                    return candidate;
                }
            }
        }
        return findOrCreate(material, title);
    }

    /** 与上传兜底一致的章号归并键：第X章/第X讲、Topic N、N-标题。 */
    private String chapterKey(String title) {
        if (title == null) {
            return null;
        }
        java.util.regex.Matcher chapter = Pattern.compile("第\\s*(\\d+)\\s*[章节讲]").matcher(title);
        if (chapter.find()) {
            return "chapter:" + chapter.group(1);
        }
        java.util.regex.Matcher topic = Pattern.compile("(?i)topic[-_\\s]*(\\d+)").matcher(title);
        if (topic.find()) {
            return "topic:" + topic.group(1);
        }
        java.util.regex.Matcher numbered = Pattern.compile("^\\s*(\\d+)[-_\\.、\\s]").matcher(title);
        if (numbered.find() && !"0".equals(numbered.group(1))) {
            return "number:" + numbered.group(1);
        }
        return null;
    }

    private List<ChapterRange> splitByAi(Long userId, Material material) {
        List<MaterialPage> pages = pageMapper.selectList(new QueryWrapper<MaterialPage>()
                .eq("material_id", material.getId())
                .eq("user_id", material.getUserId())
                .orderByAsc("page_no"));
        if (pages.size() < 2) {
            return List.of();
        }
        List<Map<String, Object>> payload = new ArrayList<>();
        for (MaterialPage page : pages) {
            if (page.getPageNo() == null || page.getContent() == null || page.getContent().isBlank()) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("page", page.getPageNo());
            item.put("text", page.getContent());
            payload.add(item);
        }
        LOG.info("AI 目录候选 materialId={} pages={} payload={}", material.getId(), pages.size(), payload.size());
        if (payload.size() < 2) {
            return List.of();
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("courseId", material.getCourseId());
            body.put("materialId", material.getId());
            body.put("pages", payload);
            Result<JsonNode> response = aiChapterClient.extractChapters(userId, body);
            LOG.info("AI 目录响应 materialId={} code={} hasData={}", material.getId(),
                    response == null ? null : response.getCode(), response != null && response.getData() != null);
            if (response == null || response.getData() == null) {
                return List.of();
            }
            JsonNode chapters = response.getData().path("chapters");
            if (!chapters.isArray()) {
                return List.of();
            }
            List<ChapterRange> ranges = new ArrayList<>();
            for (JsonNode item : chapters) {
                String title = item.path("title").asText("").trim();
                int start = item.path("startPage").asInt(-1);
                int end = item.path("endPage").asInt(-1);
                if (!title.isBlank() && !SUBSECTION_TITLE.matcher(title).find() && start > 0 && end >= start) {
                    ranges.add(new ChapterRange(title, start, end));
                }
            }
            ranges.sort(Comparator.comparingInt(ChapterRange::startPage));
            return valid(ranges);
        } catch (Exception e) {
            LOG.warn("AI 目录拆章失败，回退书签 materialId={}", material.getId(), e);
            return List.of();
        }
    }

    private List<ChapterRange> splitByBookmarks(Material material) {
        List<Outline> outlines = new ArrayList<>();
        try (InputStream in = fileStorage.open(material.getFileKey());
             PDDocument document = PDDocument.load(in)) {
            PDDocumentOutline outline = document.getDocumentCatalog().getDocumentOutline();
            if (outline == null) {
                return List.of();
            }
            walk(outline.getFirstChild(), 1, document, outlines);
            outlines.sort(Comparator.comparingInt(Outline::pageNo));
            List<ChapterRange> ranges = new ArrayList<>();
            int lastPage = -1;
            for (int i = 0; i < outlines.size(); i++) {
                Outline item = outlines.get(i);
                if (item.pageNo <= lastPage || item.pageNo < 1 || item.title.isBlank()) {
                    continue;
                }
                int end = i + 1 < outlines.size() ? outlines.get(i + 1).pageNo - 1 : document.getNumberOfPages();
                ranges.add(new ChapterRange(item.title, item.pageNo, Math.max(item.pageNo, end)));
                lastPage = item.pageNo;
            }
            return valid(ranges);
        } catch (Exception e) {
            LOG.warn("PDF 书签拆章失败 materialId={}", material.getId(), e);
            return List.of();
        }
    }

    /** 从页首的“第X章/第X讲/Chapter X”等标题兜底切章。 */
    private List<ChapterRange> splitByHeadings(Material material) {
        List<MaterialPage> pages = pageMapper.selectList(new QueryWrapper<MaterialPage>()
                .eq("material_id", material.getId()).eq("user_id", material.getUserId())
                .orderByAsc("page_no"));
        Pattern heading = Pattern.compile(
                "^(第\\s*[一二三四五六七八九十百0-9]+\\s*[章节讲篇]|Chapter\\s+\\d+|Part\\s+\\d+|模块\\s*[一二三四五六七八九十0-9]+)");
        List<Integer> starts = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        for (MaterialPage page : pages) {
            if (page.getContent() == null) continue;
            String first = page.getContent().lines().map(String::trim).filter(s -> !s.isEmpty()).findFirst().orElse("");
            if (heading.matcher(first).find() && !starts.contains(page.getPageNo())) {
                starts.add(page.getPageNo());
                titles.add(first.length() > 80 ? first.substring(0, 80) : first);
            }
        }
        if (starts.size() < 2) return List.of();
        List<ChapterRange> ranges = new ArrayList<>();
        int lastPage = pages.get(pages.size() - 1).getPageNo();
        for (int i = 0; i < starts.size(); i++) {
            int start = starts.get(i);
            int end = i + 1 < starts.size() ? starts.get(i + 1) - 1 : lastPage;
            ranges.add(new ChapterRange(titles.get(i), start, Math.max(start, end)));
        }
        return valid(ranges);
    }

    /** 无法识别标题时按 25 页一块兜底，避免整门课变成一个超大章节。 */
    private List<ChapterRange> splitByFixedPages(Material material) {
        List<MaterialPage> pages = pageMapper.selectList(new QueryWrapper<MaterialPage>()
                .eq("material_id", material.getId()).eq("user_id", material.getUserId())
                .orderByAsc("page_no"));
        if (pages.size() < 50) return List.of();
        int block = 25;
        List<ChapterRange> ranges = new ArrayList<>();
        int index = 1;
        for (int i = 0; i < pages.size(); i += block) {
            int start = pages.get(i).getPageNo();
            int end = pages.get(Math.min(i + block - 1, pages.size() - 1)).getPageNo();
            ranges.add(new ChapterRange(material.getTitle() + " · 第" + (index++) + "部分", start, end));
        }
        return valid(ranges);
    }

    private List<Long> applyRanges(Material material, List<ChapterRange> ranges) {
        List<Long> chapterIds = new ArrayList<>();
        for (ChapterRange range : ranges) {
            Chapter chapter = findOrCreate(material, range.title);
            pageMapper.update(null, new UpdateWrapper<MaterialPage>()
                    .eq("material_id", material.getId())
                    .between("page_no", range.startPage, range.endPage)
                    .set("chapter_id", chapter.getId()));
            chapterIds.add(chapter.getId());
        }
        return chapterIds;
    }

    private List<ChapterRange> valid(List<ChapterRange> ranges) {
        List<ChapterRange> result = new ArrayList<>();
        int lastEnd = 0;
        for (ChapterRange range : ranges) {
            if (range.startPage <= lastEnd || range.endPage < range.startPage) {
                continue;
            }
            result.add(range);
            lastEnd = range.endPage;
        }
        return result.size() >= 2 ? result : List.of();
    }

    private void walk(PDOutlineItem item, int depth, PDDocument document, List<Outline> out) {
        while (item != null && depth <= 3) {
            String title = clean(item.getTitle());
            int page = pageOf(item, document);
            if (page > 0 && PAGE_NUMBER_HINT(title)) {
                out.add(new Outline(title, page));
            }
            if (item.getFirstChild() != null) {
                walk(item.getFirstChild(), depth + 1, document, out);
            }
            item = item.getNextSibling();
        }
    }

    private boolean PAGE_NUMBER_HINT(String title) {
        return CHAPTER_LEVEL_TITLE.matcher(title).find()
                && !SUBSECTION_TITLE.matcher(title).find();
    }

    private int pageOf(PDOutlineItem item, PDDocument document) {
        try {
            if (item.getDestination() instanceof PDPageDestination destination) {
                PDPage page = destination.getPage();
                if (page != null) {
                    PDPageTree pages = document.getPages();
                    for (int i = 0; i < pages.getCount(); i++) {
                        if (pages.get(i).equals(page)) {
                            return i + 1;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // 外部链接/损坏目的页
        }
        return -1;
    }

    private Chapter findOrCreate(Material material, String rawTitle) {
        String title = clean(rawTitle);
        if (title.length() > 100) {
            title = title.substring(0, 100);
        }
        Chapter existing = chapterMapper.selectOne(new QueryWrapper<Chapter>()
                .eq("course_id", material.getCourseId())
                .eq("title", title)
                .eq("deleted", 0)
                .last("LIMIT 1"));
        if (existing != null) {
            return existing;
        }
        Chapter last = chapterMapper.selectOne(new QueryWrapper<Chapter>()
                .eq("course_id", material.getCourseId())
                .eq("deleted", 0)
                .orderByDesc("sort")
                .last("LIMIT 1"));
        Chapter chapter = new Chapter();
        chapter.setCourseId(material.getCourseId());
        chapter.setUserId(material.getUserId());
        chapter.setTitle(title);
        chapter.setSort(last == null || last.getSort() == null ? 1 : last.getSort() + 1);
        chapter.setCreatedAt(LocalDateTime.now());
        chapter.setDeleted(0);
        chapterMapper.insert(chapter);
        return chapter;
    }

    private String clean(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\u0000", " ").replaceAll("\\s+", " ").trim();
    }

    private record Outline(String title, int pageNo) {
    }

    private record ChapterRange(String title, int startPage, int endPage) {
    }
}
