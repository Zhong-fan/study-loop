package com.studyloop.practice.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 某天做错的一道题（保留 attempt，便于同题多次作答时区分）。 */
@Data
public class DailyWrongVO {

    private Long attemptId;
    private Long questionId;
    private String stem;
    private String type;
    private Double score;
    private LocalDateTime answeredAt;
}
