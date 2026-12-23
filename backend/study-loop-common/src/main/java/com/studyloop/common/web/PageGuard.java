package com.studyloop.common.web;

import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;

/** 分页参数统一边界，避免负页码和超大 size 打到数据库。 */
public final class PageGuard {

    private PageGuard() {
    }

    public static void check(long page, long size) {
        if (page < 1) {
            throw new BizException(ErrorCode.PARAM_ERROR, "page 必须大于等于 1");
        }
        if (size < 1 || size > 100) {
            throw new BizException(ErrorCode.PARAM_ERROR, "size 必须在 1 到 100 之间");
        }
    }
}
