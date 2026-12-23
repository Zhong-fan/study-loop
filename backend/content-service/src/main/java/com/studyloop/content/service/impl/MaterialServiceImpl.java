package com.studyloop.content.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.content.entity.Chapter;
import com.studyloop.content.entity.Course;
import com.studyloop.content.entity.Material;
import com.studyloop.content.entity.Task;
import com.studyloop.content.mapper.ChapterMapper;
import com.studyloop.content.mapper.CourseMapper;
import com.studyloop.content.mapper.MaterialMapper;
import com.studyloop.content.mapper.TaskMapper;
import com.studyloop.content.service.MaterialParseTaskService;
import com.studyloop.content.service.MaterialService;
import com.studyloop.content.storage.FileStorage;
import com.studyloop.content.storage.LocalFileStorage;
import com.studyloop.content.vo.DownloadFile;
import com.studyloop.content.vo.MaterialVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 资料业务实现。
 * <p>
 * 上传顺序：先校验课程归属 → 校验后缀 → 存文件 → 写数据库。
 * 反过来的话，文件存失败会在数据库里留下一条打不开的记录。
 */
// [注解] @Slf4j：Lombok 注入 SLF4J logger：日志进入 Spring Boot 的日志体系，便于跨服务排查；不要用 System.out 或 printStackTrace 直接输出。
@Slf4j
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class MaterialServiceImpl implements MaterialService {

    /** 允许上传的后缀，和前端 accept 保持一致 */
    private static final List<String> ALLOWED_TYPES = Arrays.asList(
            "pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx", "txt", "md", "png", "jpg", "jpeg", "zip"
    );

    private final MaterialMapper materialMapper;
    private final CourseMapper courseMapper;
    private final FileStorage fileStorage;
    private final MaterialParseTaskService parseTaskService;
    private final TaskMapper taskMapper;
    private final ChapterMapper chapterMapper;

    public MaterialServiceImpl(MaterialMapper materialMapper,
                               CourseMapper courseMapper,
                               FileStorage fileStorage,
                               MaterialParseTaskService parseTaskService,
                               TaskMapper taskMapper,
                               ChapterMapper chapterMapper) {
        this.materialMapper = materialMapper;
        this.courseMapper = courseMapper;
        this.fileStorage = fileStorage;
        this.parseTaskService = parseTaskService;
        this.taskMapper = taskMapper;
        this.chapterMapper = chapterMapper;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public Long upload(Long courseId, Long chapterId, String title, MultipartFile file, boolean teacherProvided) {
        return upload(courseId, chapterId, title, file, teacherProvided, null, null);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public Long upload(Long courseId, Long chapterId, String title, MultipartFile file,
                       boolean teacherProvided, String requestedSourceType) {
        return upload(courseId, chapterId, title, file, teacherProvided, requestedSourceType, null);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public Long upload(Long courseId, Long chapterId, String title, MultipartFile file,
                       boolean teacherProvided, String requestedSourceType, String requestedSourceScope) {
        Course course = checkCourse(courseId);
        checkChapter(course, chapterId);

        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择要上传的文件");
        }

        String originalName = file.getOriginalFilename() == null ? "未命名" : file.getOriginalFilename();
        String extension = LocalFileStorage.getExtension(originalName);
        if (!ALLOWED_TYPES.contains(extension)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的文件类型：" + extension);
        }

        if ("zip".equals(extension)) {
            return uploadZip(course, chapterId, file, teacherProvided, requestedSourceType, requestedSourceScope);
        }

        String fileKey = fileStorage.save(file);

        String resolvedTitle = title == null || title.isBlank() ? removeExtension(originalName) : title.trim();
        String sourceType = requestedSourceType == null || requestedSourceType.isBlank()
                ? "AUTO"
                : normalizeSourceType(requestedSourceType);
        String sourceScope = normalizeSourceScope(requestedSourceScope, teacherProvided);
        if ("REVIEW".equals(sourceType) || "SYLLABUS".equals(sourceType)) {
            sourceScope = "TEACHER";
        }
        boolean teacher = "TEACHER".equals(sourceScope);
        // 资料类型和章节都由后台解析任务识别：学生上传时不需要先选章节或分类。

        Material material = new Material();
        material.setUserId(course.getUserId());
        material.setCourseId(courseId);
        material.setChapterId(chapterId);
        material.setTitle(resolvedTitle);
        material.setFileName(originalName);
        material.setFileKey(fileKey);
        material.setFileSize(file.getSize());
        material.setFileType(extension);
        material.setSourceType(sourceType);
        material.setTeacherProvided(teacher ? 1 : 0);
        material.setSourceScope(sourceScope);
        material.setSourcePriority(teacher ? Math.max(1, priorityOf(sourceType) - 1) : priorityOf(sourceType));
        material.setCreatedAt(LocalDateTime.now());
        material.setDeleted(0);

        materialMapper.insert(material);

        // 文字层解析改为后台任务：上传只落文件，避免大 PDF/PPT 撞上网关超时
        if ("pdf".equals(extension) || "ppt".equals(extension) || "pptx".equals(extension)
                || "doc".equals(extension) || "docx".equals(extension)
                || "png".equals(extension) || "jpg".equals(extension)
                || "jpeg".equals(extension) || "webp".equals(extension)
                || "txt".equals(extension) || "md".equals(extension)) {
            try {
                parseTaskService.start(course.getUserId(), material.getId());
            } catch (Exception e) {
                // 资料已经落库，任务创建失败不能让上传接口报错；用户仍可手动点解析
                log.warn("创建解析任务失败，materialId={}", material.getId(), e);
            }
        }

        return material.getId();
    }

    private Long uploadZip(Course course, Long chapterId, MultipartFile zip, boolean teacherProvided,
                           String requestedSourceType, String requestedSourceScope) {
        Long firstId = null;
        int count = 0;
        long archiveTotal = 0;
        try (ZipInputStream input = new ZipInputStream(zip.getInputStream())) {
            ZipEntry entry;
            while ((entry = input.getNextEntry()) != null && count < 40) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName().replace('\\', '/');
                name = name.substring(name.lastIndexOf('/') + 1);
                if (name.isBlank() || name.startsWith(".")) {
                    continue;
                }
                String extension = LocalFileStorage.getExtension(name);
                if ("zip".equals(extension) || !ALLOWED_TYPES.contains(extension)) {
                    continue;
                }
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int read;
                long total = 0;
                boolean oversize = false;
                while ((read = input.read(chunk)) != -1) {
                    total += read;
                    archiveTotal += read;
                    if (total > 50L * 1024 * 1024 || archiveTotal > 200L * 1024 * 1024) {
                        oversize = true;
                        break;
                    }
                    buffer.write(chunk, 0, read);
                }
                if (oversize) {
                    // 必须消费完当前 entry，否则下一次 getNextEntry 会把剩余字节当成新条目
                    input.closeEntry();
                    continue;
                }
                if (total <= 0) {
                    continue;
                }
                MultipartFile child = new ByteArrayMultipartFile(
                        "file", name, "application/octet-stream", buffer.toByteArray());
                Long id = upload(course.getId(), chapterId, removeExtension(name), child, teacherProvided,
                        requestedSourceType, requestedSourceScope);
                if (firstId == null) {
                    firstId = id;
                }
                count++;
            }
        } catch (Exception e) {
            throw new BizException(ErrorCode.PARAM_ERROR, "压缩包展开失败：" + e.getMessage());
        }
        if (firstId == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "压缩包里没有可识别的资料");
        }
        return firstId;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<MaterialVO> listByCourse(Long courseId) {
        checkCourse(courseId);

        QueryWrapper<Material> wrapper = new QueryWrapper<>();
        wrapper.eq("course_id", courseId);
        wrapper.eq("deleted", 0);
        wrapper.orderByDesc("created_at");

        List<Material> materials = materialMapper.selectList(wrapper);
        List<MaterialVO> result = new ArrayList<>();
        for (Material material : materials) {
            result.add(toVO(material));
        }
        return result;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public void markTeacherProvided(Long id, boolean teacherProvided) {
        updateSourceScope(id, teacherProvided ? "TEACHER" : "SELF");
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public void updateSourceScope(Long id, String sourceScope) {
        Material material = findOwnedMaterial(id);
        String scope = normalizeSourceScope(sourceScope, false);
        if ("REVIEW".equalsIgnoreCase(material.getSourceType())
                || "SYLLABUS".equalsIgnoreCase(material.getSourceType())) {
            scope = "TEACHER";
        }
        boolean teacher = "TEACHER".equals(scope);
        material.setSourceScope(scope);
        material.setTeacherProvided(teacher ? 1 : 0);
        material.setSourcePriority(teacher
                ? Math.max(1, priorityOf(material.getSourceType()) - 1)
                : priorityOf(material.getSourceType()));
        materialMapper.updateById(material);
    }

    private String normalizeSourceScope(String value, boolean teacherProvided) {
        if (value == null || value.isBlank()) {
            return teacherProvided ? "TEACHER" : "UNCONFIRMED";
        }
        String scope = value.trim().toUpperCase(java.util.Locale.ROOT);
        if ("TEACHER".equals(scope) || "SELF".equals(scope) || "UNCONFIRMED".equals(scope)) {
            return scope;
        }
        throw new BizException(ErrorCode.PARAM_ERROR, "不支持的资料来源范围：" + value);
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public void delete(Long id) {
        Material material = findOwnedMaterial(id);
        material.setDeleted(1);
        materialMapper.updateById(material);
        // 先不删磁盘文件：万一是误删还能恢复；磁盘清理以后单独做
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public DownloadFile download(Long id) {
        Material material = findOwnedMaterial(id);
        return new DownloadFile(
                material.getFileName(),
                material.getFileSize() == null ? 0L : material.getFileSize(),
                fileStorage.open(material.getFileKey())
        );
    }

    private void checkChapter(Course course, Long chapterId) {
        if (chapterId == null) {
            return;
        }
        Chapter chapter = chapterMapper.selectById(chapterId);
        if (chapter == null || Integer.valueOf(1).equals(chapter.getDeleted())
                || !course.getId().equals(chapter.getCourseId())
                || !course.getUserId().equals(chapter.getUserId())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "章节不属于当前课程");
        }
    }

    private Course checkCourse(Long courseId) {
        Long userId = UserContext.requireContentOwnerId();

        Course course = courseMapper.selectById(courseId);
        if (course == null || course.getDeleted() == 1 || !userId.equals(course.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        return course;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public Map<String, Object> requestOcr(Long materialId) {
        Material material = findOwnedMaterial(materialId);

        // 没有接 OCR 引擎：如实记一条失败任务，前端按"图片浏览"降级展示
        Task task = new Task();
        task.setUserId(material.getUserId());
        task.setMaterialId(materialId);
        task.setType("OCR");
        task.setStatus("FAILED");
        task.setRetryCount(0);
        task.setErrorMsg("OCR 未配置，已降级为图片浏览");
        task.setCreatedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.insert(task);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("taskId", task.getId());
        result.put("status", task.getStatus());
        result.put("message", task.getErrorMsg());
        return result;
    }

    private Material findOwnedMaterial(Long id) {
        Long userId = UserContext.requireContentOwnerId();

        Material material = materialMapper.selectById(id);
        if (material == null || material.getDeleted() == 1 || !userId.equals(material.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "资料不存在");
        }
        return material;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public Map<String, Object> parseStatus(Long id) {
        return parseTaskService.latest(UserContext.requireContentOwnerId(), id);
    }

    private String removeExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    /** 同一门课按章号/讲号/Topic 归并，文件名不完全一致也不建碎章。 */
    private String chapterKey(String title) {
        if (title == null) {
            return null;
        }
        Matcher chapter = Pattern.compile("第\\s*(\\d+)\\s*[章节讲]").matcher(title);
        if (chapter.find()) {
            return "chapter:" + chapter.group(1);
        }
        Matcher topic = Pattern.compile("(?i)topic[-_\\s]*(\\d+)").matcher(title);
        if (topic.find()) {
            return "topic:" + topic.group(1);
        }
        Matcher numbered = Pattern.compile("^\\s*(\\d+)[-_\\.、\\s]").matcher(title);
        if (numbered.find() && !"0".equals(numbered.group(1))) {
            return "number:" + numbered.group(1);
        }
        return null;
    }

    private String normalizeSourceType(String value) {
        String type = value == null ? "" : value.trim().toUpperCase(java.util.Locale.ROOT);
        return switch (type) {
            case "AUTO", "LECTURE", "REVIEW", "ASSIGNMENT", "LAB", "SYLLABUS", "TEXTBOOK" -> type;
            default -> throw new BizException(ErrorCode.PARAM_ERROR, "不支持的资料来源类型：" + value);
        };
    }

    private String inferSourceType(String title, String extension) {
        String text = title == null ? "" : title.toLowerCase();
        if (text.contains("作业") || text.contains("习题") || text.contains("答案") || text.contains("作业本")) {
            return "ASSIGNMENT";
        }
        if (text.contains("实验") || text.contains("lab") || text.contains("实训")) {
            return "LAB";
        }
        if (text.contains("复习提纲") || text.contains("复习") || text.contains("提纲")) {
            return "REVIEW";
        }
        if (text.contains("教学大纲") || text.contains("授课计划") || text.contains("大纲")) {
            return "SYLLABUS";
        }
        if (text.contains("教材") || text.contains("textbook")) {
            return "TEXTBOOK";
        }
        return "LECTURE";
    }

    private boolean isPrimarySource(String sourceType) {
        return "LECTURE".equals(sourceType) || "REVIEW".equals(sourceType)
                || "SYLLABUS".equals(sourceType) || "TEXTBOOK".equals(sourceType);
    }

    /** 文件标题就是章节线索；同一课程同名章节复用，避免一个文件建一章重复。 */
    private Long findOrCreateChapter(Course course, String rawTitle) {
        String title = removeExtension(rawTitle == null ? "未命名" : rawTitle).replaceFirst("^\\.~", "").trim();
        if (title.length() > 50) {
            title = title.substring(0, 50);
        }
        if (title.isEmpty()) {
            title = "未命名章节";
        }
        String key = chapterKey(title);
        if (key != null) {
            for (Chapter candidate : chapterMapper.selectList(new QueryWrapper<Chapter>()
                    .eq("course_id", course.getId())
                    .eq("deleted", 0))) {
                if (key.equals(chapterKey(candidate.getTitle()))) {
                    return candidate.getId();
                }
            }
        }
        Chapter existing = chapterMapper.selectOne(new QueryWrapper<Chapter>()
                .eq("course_id", course.getId())
                .eq("title", title)
                .eq("deleted", 0)
                .last("LIMIT 1"));
        if (existing != null) {
            return existing.getId();
        }
        Chapter last = chapterMapper.selectOne(new QueryWrapper<Chapter>()
                .eq("course_id", course.getId())
                .eq("deleted", 0)
                .orderByDesc("sort")
                .last("LIMIT 1"));
        Chapter chapter = new Chapter();
        chapter.setCourseId(course.getId());
        chapter.setUserId(course.getUserId());
        chapter.setTitle(title);
        chapter.setSort(last == null || last.getSort() == null ? 1 : last.getSort() + 1);
        chapter.setCreatedAt(LocalDateTime.now());
        chapter.setDeleted(0);
        chapterMapper.insert(chapter);
        return chapter.getId();
    }

    private int priorityOf(String sourceType) {
        return switch (sourceType == null ? "LECTURE" : sourceType) {
            case "SYLLABUS" -> 1;
            case "REVIEW" -> 2;
            case "LECTURE", "AUTO" -> 3;
            case "TEXTBOOK" -> 4;
            case "LAB" -> 6;
            case "ASSIGNMENT" -> 7;
            default -> 9;
        };
    }

    private MaterialVO toVO(Material material) {
        MaterialVO vo = new MaterialVO();
        vo.setId(material.getId());
        vo.setCourseId(material.getCourseId());
        vo.setChapterId(material.getChapterId());
        vo.setTitle(material.getTitle());
        vo.setFileName(material.getFileName());
        vo.setFileSize(material.getFileSize());
        vo.setFileType(material.getFileType());
        vo.setSourceType(material.getSourceType());
        vo.setSourcePriority(material.getSourcePriority());
        vo.setTeacherProvided(material.getTeacherProvided());
        vo.setSourceScope(material.getSourceScope());
        vo.setDownloadUrl("/api/materials/" + material.getId() + "/download");
        vo.setCreatedAt(material.getCreatedAt());
        return vo;
    }
}
