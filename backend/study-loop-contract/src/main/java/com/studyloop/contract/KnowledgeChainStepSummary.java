package com.studyloop.contract;

import java.util.List;

public record KnowledgeChainStepSummary(
        Integer step,
        String action,
        String description,
        List<Long> knowledgeIds
) {
}