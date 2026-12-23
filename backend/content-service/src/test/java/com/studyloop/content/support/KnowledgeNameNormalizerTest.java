package com.studyloop.content.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class KnowledgeNameNormalizerTest {

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    // [注解] @DisplayName：JUnit 5 测试报告名称：把用例意图写成人话，便于失败报告定位；不改变执行器和断言逻辑。
    @DisplayName("空白与连接词不影响归一化")
    void connectorsIgnored() {
        assertEquals(KnowledgeNameNormalizer.key("进程与线程"), KnowledgeNameNormalizer.key("进程 和 线程"));
        assertEquals(KnowledgeNameNormalizer.key("进程的调度"), KnowledgeNameNormalizer.key("进程调度"));
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    // [注解] @DisplayName：JUnit 5 测试报告名称：把用例意图写成人话，便于失败报告定位；不改变执行器和断言逻辑。
    @DisplayName("全半角与大小写统一")
    void widthAndCase() {
        assertEquals(KnowledgeNameNormalizer.key("ＦＣＦＳ"), KnowledgeNameNormalizer.key("fcfs"));
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    // [注解] @DisplayName：JUnit 5 测试报告名称：把用例意图写成人话，便于失败报告定位；不改变执行器和断言逻辑。
    @DisplayName("标点不影响归一化")
    void punctuationIgnored() {
        assertEquals(KnowledgeNameNormalizer.key("时间片轮转（RR）"), KnowledgeNameNormalizer.key("时间片轮转RR"));
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    // [注解] @DisplayName：JUnit 5 测试报告名称：把用例意图写成人话，便于失败报告定位；不改变执行器和断言逻辑。
    @DisplayName("不同知识点不会被误合并")
    void differentStayDifferent() {
        assertNotEquals(KnowledgeNameNormalizer.key("进程"), KnowledgeNameNormalizer.key("线程"));
        assertNotEquals(KnowledgeNameNormalizer.key("进程"), KnowledgeNameNormalizer.key("进程与线程"));
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    // [注解] @DisplayName：JUnit 5 测试报告名称：把用例意图写成人话，便于失败报告定位；不改变执行器和断言逻辑。
    @DisplayName("空值安全")
    void nullSafe() {
        assertEquals("", KnowledgeNameNormalizer.key(null));
    }
}
