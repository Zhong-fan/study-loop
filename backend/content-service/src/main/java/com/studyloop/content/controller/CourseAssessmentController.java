package com.studyloop.content.controller;

import com.studyloop.common.context.UserContext;
import com.studyloop.common.result.Result;
import com.studyloop.content.service.CourseAssessmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "课程考核方案")
@RestController
@RequestMapping("/api/courses")
public class CourseAssessmentController {

    private final CourseAssessmentService assessmentService;

    public CourseAssessmentController(CourseAssessmentService assessmentService) {
        this.assessmentService = assessmentService;
    }

    @Operation(summary = "读取课程考核方案（没有则返回默认方案）")
    @GetMapping("/{courseId}/assessment")
    public Result<Map<String, Object>> get(@PathVariable Long courseId) {
        return Result.ok(assessmentService.get(courseId));
    }

    @Operation(summary = "从课件抽取考核方案，抽不到落默认方案")
    @PostMapping("/{courseId}/assessment/extract")
    public Result<Map<String, Object>> extract(@PathVariable Long courseId,
                                               @RequestParam Long materialId) {
        UserContext.requireAdmin();
        return Result.ok(assessmentService.extract(courseId, materialId));
    }
}
