package com.studyloop.content.service;

import com.studyloop.content.vo.DownloadFile;
import com.studyloop.content.vo.MaterialVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * 资料业务接口。
 */
public interface MaterialService {

    default Long upload(Long courseId, Long chapterId, String title, MultipartFile file, boolean teacherProvided) {
        return upload(courseId, chapterId, title, file, teacherProvided, null, null);
    }

    default Long upload(Long courseId, Long chapterId, String title, MultipartFile file,
                        boolean teacherProvided, String sourceType) {
        return upload(courseId, chapterId, title, file, teacherProvided, sourceType, null);
    }

    Long upload(Long courseId, Long chapterId, String title, MultipartFile file,
                boolean teacherProvided, String sourceType, String sourceScope);

    List<MaterialVO> listByCourse(Long courseId);

    void delete(Long id);

    void markTeacherProvided(Long id, boolean teacherProvided);

    /** 更新资料来源：TEACHER 老师提供 / SELF 自己找的 / UNCONFIRMED 待确认 */
    void updateSourceScope(Long id, String sourceScope);

    /** 下载用：先校验归属，再打开文件流（本地磁盘和 MinIO 都走这里） */
    DownloadFile download(Long id);

    /** 请求 OCR：没配置引擎时返回失败任务，前端降级为图片浏览 */
    Map<String, Object> requestOcr(Long id);

    /** 上传后的文字层解析状态（NONE/PENDING/RUNNING/SUCCESS/FAILED） */
    Map<String, Object> parseStatus(Long id);
}
