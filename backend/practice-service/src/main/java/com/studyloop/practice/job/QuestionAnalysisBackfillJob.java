package com.studyloop.practice.job;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.studyloop.practice.client.AiAnalysisClient;
import com.studyloop.practice.entity.Question;
import com.studyloop.practice.mapper.QuestionMapper;
import com.studyloop.practice.util.JsonConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** 旧题解析持久回填：version=0 的题逐批重写，失败累计 attempts，最多 3 次。 */
// [注解] @Component：通用 Spring 组件：注册为 Bean 后与 @Scheduled 配合成为后台任务；它属于任务线程，不接收 HTTP 请求，也不直接暴露给 Gateway。
@Component
public class QuestionAnalysisBackfillJob {
    private static final Logger LOG = LoggerFactory.getLogger(QuestionAnalysisBackfillJob.class);
    private static final List<String> CHOICE_TYPES = List.of("SINGLE", "MULTIPLE", "JUDGE");
    private final QuestionMapper questionMapper;
    private final AiAnalysisClient aiClient;

    public QuestionAnalysisBackfillJob(QuestionMapper questionMapper, AiAnalysisClient aiClient) {
        this.questionMapper = questionMapper;
        this.aiClient = aiClient;
    }

    // [注解] @Scheduled：Spring 定时任务：按 initialDelay/fixedDelay 等配置由调度线程周期调用；这里用于后台归并、回填和自愈，与 HTTP 请求链解耦，不应长时间阻塞。
    @Scheduled(initialDelayString = "${app.analysis-backfill.initial-delay-ms:30000}",
            fixedDelayString = "${app.analysis-backfill.interval-ms:120000}")
    public void backfill() {
        List<Question> rows = questionMapper.selectList(new QueryWrapper<Question>()
                .eq("deleted", 0)
                .eq("analysis_version", 0)
                .lt("analysis_attempts", 3)
                .orderByAsc("id")
                .last("LIMIT 5"));
        for (Question q : rows) {
            String text = null;
            try {
                for (int attempt = 0; attempt < 2; attempt++) {
                    Map<String, Object> body = Map.of(
                            "type", q.getType() == null ? "" : q.getType(),
                            "stem", q.getStem() == null ? "" : q.getStem(),
                            "options", q.getOptions() == null ? "[]" : q.getOptions(),
                            "answer", q.getAnswer() == null ? "[]" : q.getAnswer());
                    var response = aiClient.rewrite(body);
                    String candidate = response == null || response.getData() == null ? "" : response.getData().trim();
                    if (candidate.length() >= 20 && !(isChoice(q.getType()) && !missingOptions(q, candidate).isEmpty())) {
                        text = candidate;
                        break;
                    }
                }
                if (text == null) {
                    if (isChoice(q.getType())) {
                        // 选择题没有逐个讲完所有选项时宁可留待重试，也不要把残缺解析标成已回填。
                        bumpAttempts(q.getId());
                        LOG.warn("旧题解析仍缺少选项讲解，稍后重试 questionId={}", q.getId());
                    } else {
                        text = fallbackAnalysis(q);
                    }
                }
                if (text != null) {
                    questionMapper.update(null, new UpdateWrapper<Question>()
                            .eq("id", q.getId())
                            .set("analysis", text)
                            .set("analysis_version", 1)
                            .setSql("analysis_attempts = analysis_attempts + 1")
                            .set("updated_at", LocalDateTime.now()));
                }
            } catch (Exception e) {
                if (isChoice(q.getType())) {
                    bumpAttempts(q.getId());
                    LOG.warn("旧题解析回填 AI 调用失败，稍后重试 questionId={}", q.getId(), e);
                } else {
                    String fallback = fallbackAnalysis(q);
                    questionMapper.update(null, new UpdateWrapper<Question>()
                            .eq("id", q.getId())
                            .set("analysis", fallback)
                            .set("analysis_version", 1)
                            .setSql("analysis_attempts = analysis_attempts + 1")
                            .set("updated_at", LocalDateTime.now()));
                    LOG.warn("旧题解析回填改用确定性说明 questionId={}", q.getId(), e);
                }
            }
        }
    }

    private boolean isChoice(String type) {
        return type != null && CHOICE_TYPES.contains(type);
    }

    private List<String> missingOptions(Question q, String analysis) {
        List<String> missing = new ArrayList<>();
        List<String> options = JsonConverter.toList(q.getOptions());
        for (int i = 0; i < options.size(); i++) {
            String letter = String.valueOf((char) ('A' + i));
            boolean letterHit = Pattern.compile("(?<![A-Za-z])" + letter + "(?![A-Za-z])")
                    .matcher(analysis).find();
            String option = options.get(i) == null ? "" : options.get(i).trim();
            boolean textHit = option.length() >= 2 && analysis.contains(option);
            if (!letterHit && !textHit) {
                missing.add(letter);
            }
        }
        return missing;
    }

    private String fallbackAnalysis(Question q) {
        String answer = String.join("；", JsonConverter.toList(q.getAnswer()));
        String stem = q.getStem() == null ? "" : q.getStem().trim();
        if (stem.length() > 120) stem = stem.substring(0, 120) + "…";
        return "参考答案：" + (answer.isBlank() ? "未提供" : answer)
                + "。题干关键信息：" + stem + "。请对照参考答案检查关键步骤和结论。";
    }

    private void bumpAttempts(Long id) {
        questionMapper.update(null, new UpdateWrapper<Question>()
                .eq("id", id)
                .setSql("analysis_attempts = analysis_attempts + 1")
                .set("updated_at", LocalDateTime.now()));
    }
}
