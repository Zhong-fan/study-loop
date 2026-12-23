package com.studyloop.content.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ExamStemNormalizerTest {

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    // [注解] @DisplayName：JUnit 5 测试报告名称：把用例意图写成人话，便于失败报告定位；不改变执行器和断言逻辑。
    @DisplayName("空白、标点、大小写不影响去重键")
    void punctuationIgnored() {
        assertEquals(ExamStemNormalizer.key("进程状态转换中，等待 I/O 完成后进入（ ）"),
                ExamStemNormalizer.key("进程状态转换中 等待 I/O 完成后进入()"));
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    // [注解] @DisplayName：JUnit 5 测试报告名称：把用例意图写成人话，便于失败报告定位；不改变执行器和断言逻辑。
    @DisplayName("不同题目不会被误合并")
    void differentStayDifferent() {
        assertNotEquals(ExamStemNormalizer.key("进程是什么"), ExamStemNormalizer.key("线程是什么"));
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    // [注解] @DisplayName：JUnit 5 测试报告名称：把用例意图写成人话，便于失败报告定位；不改变执行器和断言逻辑。
    @DisplayName("超长题干截断到 180 字")
    void truncate() {
        assertEquals(180, ExamStemNormalizer.key("题".repeat(300)).length());
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    // [注解] @DisplayName：JUnit 5 测试报告名称：把用例意图写成人话，便于失败报告定位；不改变执行器和断言逻辑。
    @DisplayName("空值安全")
    void nullSafe() {
        assertEquals("", ExamStemNormalizer.key(null));
    }
}
