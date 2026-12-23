package com.studyloop.content.service;

import com.studyloop.content.client.AiMaterialClient;
import com.studyloop.content.entity.Material;
import com.studyloop.content.entity.MaterialPage;
import com.studyloop.content.mapper.MaterialMapper;
import com.studyloop.content.mapper.MaterialPageMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// [注解] @ExtendWith：JUnit 5 扩展入口：加载 MockitoExtension，处理 @Mock 注入和测试生命周期；它不会启动 Spring 容器，因此测试更快且只聚焦当前类。
@ExtendWith(MockitoExtension.class)
class MaterialOrganizeServiceTest {

    // [注解] @Mock：Mockito 测试替身：替换 Mapper、Feign 客户端或下游 Service 的真实 IO，让单元测试只验证当前类的编排和分支，不连数据库或网络。
    @Mock
    private MaterialMapper materialMapper;
    // [注解] @Mock：Mockito 测试替身：替换 Mapper、Feign 客户端或下游 Service 的真实 IO，让单元测试只验证当前类的编排和分支，不连数据库或网络。
    @Mock
    private MaterialPageMapper pageMapper;
    // [注解] @Mock：Mockito 测试替身：替换 Mapper、Feign 客户端或下游 Service 的真实 IO，让单元测试只验证当前类的编排和分支，不连数据库或网络。
    @Mock
    private TocSplitService tocSplitService;
    // [注解] @Mock：Mockito 测试替身：替换 Mapper、Feign 客户端或下游 Service 的真实 IO，让单元测试只验证当前类的编排和分支，不连数据库或网络。
    @Mock
    private AiMaterialClient aiMaterialClient;

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    void pptMaterialAlwaysGetsOneFileChapterWithoutTocSplit() {
        Material material = primary("LECTURE", "1-Springboot", null);
        when(materialMapper.selectById(1L)).thenReturn(material);
        when(pageMapper.selectList(any())).thenReturn(List.of(page(1L), page(2L), page(3L)));
        when(tocSplitService.ensureSingleChapter(material)).thenReturn(247L);

        List<Long> chapters = service().organize(23L, 1L);

        assertEquals(List.of(247L), chapters);
        assertEquals(247L, material.getChapterId());
        verify(tocSplitService).ensureSingleChapter(material);
        verify(tocSplitService, never()).split(anyLong(), anyLong());
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    void reviewMaterialUsesExistingPageChaptersAndAddsNoChapter() {
        Material material = primary("REVIEW", "复习提纲2025", null);
        when(materialMapper.selectById(1L)).thenReturn(material);
        when(pageMapper.selectList(any())).thenReturn(List.of(page(254L), page(246L), page(254L), page(250L)));

        List<Long> chapters = service().organize(23L, 1L);

        assertEquals(List.of(254L, 246L, 250L), chapters);
        assertNull(material.getChapterId());
        verify(tocSplitService, never()).ensureSingleChapter(any());
        verify(tocSplitService, never()).split(anyLong(), anyLong());
    }

    // [注解] @Test：JUnit 5 测试入口：只在测试 classpath 运行，不是生产 Bean；这里用真实规则对象或 Mockito 替身验证本层逻辑，不依赖运行中的微服务和数据库。
    @Test
    void selfLectureIsStoredOnlyAndDoesNotCreateChapter() {
        Material material = primary("LECTURE", "自己找的课件", null);
        material.setSourceScope("SELF");
        material.setTeacherProvided(0);
        when(materialMapper.selectById(1L)).thenReturn(material);
        when(pageMapper.selectList(any())).thenReturn(List.of(page(null), page(null)));

        List<Long> chapters = service().organize(23L, 1L);

        assertTrue(chapters.isEmpty());
        assertNull(material.getChapterId());
        verify(tocSplitService, never()).ensureSingleChapter(any());
        verify(tocSplitService, never()).split(anyLong(), anyLong());
    }

    private MaterialOrganizeService service() {
        return new MaterialOrganizeService(materialMapper, pageMapper, tocSplitService, aiMaterialClient);
    }

    private Material primary(String sourceType, String title, Long chapterId) {
        Material material = new Material();
        material.setId(1L);
        material.setUserId(23L);
        material.setCourseId(82L);
        material.setTitle(title);
        material.setFileType("pptx");
        material.setSourceType(sourceType);
        material.setSourceScope("TEACHER");
        material.setTeacherProvided(1);
        material.setChapterId(chapterId);
        material.setDeleted(0);
        return material;
    }

    private MaterialPage page(Long chapterId) {
        MaterialPage page = new MaterialPage();
        page.setMaterialId(1L);
        page.setUserId(23L);
        page.setChapterId(chapterId);
        page.setContent("资料正文");
        return page;
    }
}
