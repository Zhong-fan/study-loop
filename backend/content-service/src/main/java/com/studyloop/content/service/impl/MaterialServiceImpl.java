package com.studyloop.content.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.content.entity.Course;
import com.studyloop.content.entity.Material;
import com.studyloop.content.entity.Task;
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

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 资料业务实现。
 * <p>
 * 上传顺序：先校验课程归属 → 校验后缀 → 存文件 → 写数据库。
 * 反过来的话，文件存失败会在数据库里留下一条打不开的记录。
 */
@Slf4j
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

    public MaterialServiceImpl(MaterialMapper materialMapper,
                               CourseMapper courseMapper,
                               FileStorage fileStorage,
                               MaterialParseTaskService parseTaskService,
                               TaskMapper taskMapper) {
        this.materialMapper = materialMapper;
        this.courseMapper = courseMapper;
        this.fileStorage = fileStorage;
        this.parseTaskService = parseTaskService;
        this.taskMapper = taskMapper;
    }

    @Override
    public Long upload(Long courseId, Long chapterId, String title, MultipartFile file) {
        Course course = checkCourse(courseId);

        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择要上传的文件");
        }

        String originalName = file.getOriginalFilename() == null ? "未命名" : file.getOriginalFilename();
        String extension = LocalFileStorage.getExtension(originalName);
        if (!ALLOWED_TYPES.contains(extension)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的文件类型：" + extension);
        }

        String fileKey = fileStorage.save(file);

        Material material = new Material();
        material.setUserId(course.getUserId());
        material.setCourseId(courseId);
        material.setChapterId(chapterId);
        material.setTitle(title == null || title.isBlank() ? removeExtension(originalName) : title.trim());
        material.setFileName(originalName);
        material.setFileKey(fileKey);
        material.setFileSize(file.getSize());
        material.setFileType(extension);
        material.setCreatedAt(LocalDateTime.now());
        material.setDeleted(0);

        materialMapper.insert(material);

        // 文字层解析改为后台任务：上传只落文件，避免大 PDF/PPT 撞上网关超时
        if ("pdf".equals(extension) || "ppt".equals(extension) || "pptx".equals(extension)) {
            try {
                parseTaskService.start(course.getUserId(), material.getId());
            } catch (Exception e) {
                // 资料已经落库，任务创建失败不能让上传接口报错；用户仍可手动点解析
                log.warn("创建解析任务失败，materialId={}", material.getId(), e);
            }
        }

        return material.getId();
    }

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

    @Override
    public void delete(Long id) {
        Material material = findOwnedMaterial(id);
        material.setDeleted(1);
        materialMapper.updateById(material);
        // 先不删磁盘文件：万一是误删还能恢复；磁盘清理以后单独做
    }

    @Override
    public DownloadFile download(Long id) {
        Material material = findOwnedMaterial(id);
        return new DownloadFile(
                material.getFileName(),
                material.getFileSize() == null ? 0L : material.getFileSize(),
                fileStorage.open(material.getFileKey())
        );
    }

    private Course checkCourse(Long courseId) {
        Long userId = UserContext.requireContentOwnerId();

        Course course = courseMapper.selectById(courseId);
        if (course == null || course.getDeleted() == 1 || !userId.equals(course.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        return course;
    }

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

    @Override
    public Map<String, Object> parseStatus(Long id) {
        return parseTaskService.latest(UserContext.requireContentOwnerId(), id);
    }

    private String removeExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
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
        vo.setDownloadUrl("/api/materials/" + material.getId() + "/download");
        vo.setCreatedAt(material.getCreatedAt());
        return vo;
    }
}
