package com.studyloop.practice.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 今日待练队列。
 * <p>
 * questions 是能直接做的题；pendingKnowledgeIds 是到期但还没有题目的知识点，
 * 前端提示"去 AI 出题"，避免用户以为系统坏了。
 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
public class DueQueueVO {

    private List<DueQuestionVO> questions = new ArrayList<>();

    private List<Long> pendingKnowledgeIds = new ArrayList<>();
}
