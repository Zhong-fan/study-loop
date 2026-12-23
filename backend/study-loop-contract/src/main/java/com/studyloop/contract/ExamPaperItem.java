package com.studyloop.contract;

import java.math.BigDecimal;
import java.util.List;

/** 真题整卷条目：保留原题结构，供整卷判分和来源展示。 */
public record ExamPaperItem(
        Long id,
        Integer seq,
        String type,
        String stem,
        List<String> options,
        String answer,
        String analysis,
        BigDecimal score,
        Integer pageNo,
        String sourceQuote
) {
}
