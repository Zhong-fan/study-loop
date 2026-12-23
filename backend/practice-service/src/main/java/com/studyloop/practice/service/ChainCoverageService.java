package com.studyloop.practice.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.contract.KnowledgeChainSummary;
import com.studyloop.practice.client.ContentKnowledgeClient;
import com.studyloop.practice.entity.Question;
import com.studyloop.practice.mapper.QuestionMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 课程知识串覆盖：每条 CHAIN/POINT 已有多少道已验收题。 */
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class ChainCoverageService {
    private final ContentKnowledgeClient knowledgeClient;
    private final QuestionMapper questionMapper;

    public ChainCoverageService(ContentKnowledgeClient knowledgeClient, QuestionMapper questionMapper) {
        this.knowledgeClient = knowledgeClient;
        this.questionMapper = questionMapper;
    }

    public List<Map<String, Object>> coverage(Long userId, Long courseId) {
        List<KnowledgeChainSummary> chains = knowledgeClient.allChains(userId, courseId).getData();
        if (chains == null) chains = List.of();
        Map<Long, Integer> counts = new LinkedHashMap<>();
        for (Question q : questionMapper.selectList(new QueryWrapper<Question>()
                .eq("user_id", userId).eq("course_id", courseId).eq("deleted", 0)
                .eq("review_status", "ACCEPTED").isNotNull("chain_id"))) {
            counts.merge(q.getChainId(), 1, Integer::sum);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (KnowledgeChainSummary chain : chains) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", chain.id());
            item.put("chapterId", chain.chapterId());
            item.put("name", chain.name());
            item.put("kind", chain.kind());
            item.put("stepCount", chain.stepCount());
            item.put("questionCount", counts.getOrDefault(chain.id(), 0));
            out.add(item);
        }
        return out;
    }
}
