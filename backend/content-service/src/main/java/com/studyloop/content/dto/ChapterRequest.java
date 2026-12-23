package com.studyloop.content.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新建 / 修改章节都用这一个。
 * <p>
 * 字段少、校验规则完全一样，硬拆成两个类只会多出一个空壳；
 * 等哪天"改名"和"改排序"需要不同权限时再拆。
 */
// [注解] @Data：Lombok 生成访问器：作为 HTTP/Feign 请求的 DTO 承载 JSON；配合 @NotBlank/@Size 等校验注解由 @Valid 在接口边界执行。
@Data
public class ChapterRequest {

    // [注解] @NotBlank：Jakarta Bean Validation：字符串不能为 null 且去掉空白后不能为空；由 Controller 入参上的 @Valid 触发，失败在进入 Service 前交给 GlobalExceptionHandler。
    @NotBlank(message = "章节名称不能为空")
    // [注解] @Size：Jakarta Bean Validation：限制字符串长度或集合元素数量范围；配合 @Valid 在 Controller 入口拒绝过长/过短输入。
    @Size(max = 50, message = "章节名称不能超过 50 个字")
    private String title;

    /** 为空时排到最后 */
    private Integer sort;
}
