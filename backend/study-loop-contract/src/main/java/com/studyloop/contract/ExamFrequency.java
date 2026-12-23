package com.studyloop.contract;

import java.math.BigDecimal;

/** 真题频次：某知识点在历年卷中出现次数与累计分值。 */
public record ExamFrequency(
        Long knowledgeId,
        Integer examCount,
        BigDecimal examScore
) {
}
