package com.studyloop.practice.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 导入时某一行的错误，行号与 Excel 可见行号一致 */
// [注解] @Data：Lombok 生成访问器：作为 Controller/Feign 响应的 VO 序列化成 JSON；只做展示/传输，不映射数据库表。
@Data
// [注解] @AllArgsConstructor：Lombok 生成包含全部字段的构造器：用于值对象/错误明细的一次性构造；它只是编译期生成代码，不替代 Spring 的构造器注入。
@AllArgsConstructor
public class ImportErrorVO {

    private int row;

    private String stem;

    private String message;
}
