package com.studyloop.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 合同字段快照：改字段名会直接红，提醒同步改内容服务/前端。
 */
class ContractShapeTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private Set<String> fields(Object value) {
        JsonNode node = mapper.valueToTree(value);
        Set<String> names = new TreeSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    @Test
    void knowledgeSummaryFieldNames() {
        assertEquals(Set.of("id", "courseId", "chapterId", "name", "type", "importance", "pageNo", "materialId"),
                fields(new KnowledgeSummary(1L, 2L, 3L, "k", "CONCEPT", 4, 5, 6L)));
    }

    @Test
    void knowledgeEvidenceFieldNames() {
        assertEquals(Set.of("knowledgeId", "materialId", "pageNo", "quote", "signalType", "weight"),
                fields(new KnowledgeEvidence(1L, 2L, 3, "q", "KEYWORD", 0.8)));
    }

    @Test
    void examFrequencyFieldNames() {
        assertEquals(Set.of("knowledgeId", "examCount", "examScore"),
                fields(new ExamFrequency(1L, 2, BigDecimal.ONE)));
    }
}
