package com.studyloop.content.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.studyloop.common.context.UserContext;
import com.studyloop.common.exception.BizException;
import com.studyloop.common.result.ErrorCode;
import com.studyloop.content.entity.Material;
import com.studyloop.content.entity.MaterialPage;
import com.studyloop.content.mapper.MaterialMapper;
import com.studyloop.content.mapper.MaterialPageMapper;
import com.studyloop.content.service.MaterialPageService;
import com.studyloop.content.vo.MaterialPageVO;
import com.studyloop.content.vo.PageSearchHitVO;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSlide;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextShape;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFGroupShape;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * PDF 文本解析。
 * <p>
 * 用 PDFBox 的 PDFTextStripper 逐页抽字：
 * 只能抽"有文字层"的 PDF，扫描件抽出来是空的，
 * 这种文件会一条记录都没有，前端提示"该文件可能是扫描件"即可。
 */
// [注解] @Slf4j：Lombok 注入 SLF4J logger：日志进入 Spring Boot 的日志体系，便于跨服务排查；不要用 System.out 或 printStackTrace 直接输出。
@Slf4j
// [注解] @Service：业务层 Bean：由 Spring 扫描注册，Controller 和其他 Service 通过接口/构造器注入调用；业务规则、跨表编排和事务边界放在这一层，HTTP 参数适配留给 Controller。
@Service
public class MaterialPageServiceImpl implements MaterialPageService {

    /** 单份文件最多解析多少页，防止有人传一本几百页的书把服务拖死 */
    private static final int MAX_PAGES = 200;

    /** 关键词前后各保留多少字 */
    private static final int SNIPPET_PADDING = 30;

    private final MaterialPageMapper pageMapper;
    private final MaterialMapper materialMapper;

    public MaterialPageServiceImpl(MaterialPageMapper pageMapper, MaterialMapper materialMapper) {
        this.pageMapper = pageMapper;
        this.materialMapper = materialMapper;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public int parsePdf(Long materialId, Long userId, InputStream inputStream) {
        clearPages(materialId);
        int saved = 0;

        try (PDDocument document = PDDocument.load(inputStream)) {
            int total = Math.min(document.getNumberOfPages(), MAX_PAGES);
            PDFTextStripper stripper = new PDFTextStripper();

            for (int pageNo = 1; pageNo <= total; pageNo++) {
                stripper.setStartPage(pageNo);
                stripper.setEndPage(pageNo);
                String text = stripper.getText(document).trim();

                // 空白页不存，省得列表里全是空行
                if (text.isEmpty()) {
                    continue;
                }

                MaterialPage page = new MaterialPage();
                page.setMaterialId(materialId);
                page.setUserId(userId);
                page.setPageNo(pageNo);
                page.setContent(text);
                page.setCreatedAt(LocalDateTime.now());
                pageMapper.insert(page);
                saved++;
            }
        } catch (Exception e) {
            // 加密 PDF、损坏文件都会走到这里；上传已经成功了，这里只记日志
            log.warn("解析 PDF 失败，materialId={}", materialId, e);
        }
        return saved;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public int parsePpt(Long materialId, Long userId, InputStream inputStream, String fileType) {
        clearPages(materialId);
        int saved = 0;
        try {
            if ("pptx".equalsIgnoreCase(fileType)) {
                try (XMLSlideShow ppt = new XMLSlideShow(inputStream)) {
                    int pageNo = 0;
                    for (XSLFSlide slide : ppt.getSlides()) {
                        pageNo++;
                        if (pageNo > MAX_PAGES) {
                            break;
                        }
                        saved += saveSlidePage(materialId, userId, pageNo, extractSlideText(slide));
                    }
                }
            } else {
                try (HSLFSlideShow ppt = new HSLFSlideShow(inputStream)) {
                    int pageNo = 0;
                    for (HSLFSlide slide : ppt.getSlides()) {
                        pageNo++;
                        if (pageNo > MAX_PAGES) {
                            break;
                        }
                        saved += saveSlidePage(materialId, userId, pageNo, extractLegacySlideText(slide));
                    }
                }
            }
        } catch (Exception e) {
            log.warn("解析 PPT 失败，materialId={}", materialId, e);
        }
        return saved;
    }

    /**
     * 抽幻灯片文字时必须递归组合形状：
     * 流程图里的标签经常全在一个 grpSp 里，只看顶层 XSLFTextShape 只会得到标题。
     */
    private String extractLegacySlideText(HSLFSlide slide) {
        StringBuilder text = new StringBuilder();
        collectLegacyShapeText(slide.getShapes(), text);
        return text.toString();
    }

    private void collectLegacyShapeText(List<HSLFShape> shapes, StringBuilder text) {
        for (HSLFShape shape : shapes) {
            if (shape instanceof HSLFTextShape textShape) {
                String value = textShape.getText();
                if (value != null && !value.isBlank()) {
                    if (text.length() > 0) {
                        text.append('\n');
                    }
                    text.append(value.trim());
                }
            } else if (shape instanceof HSLFGroupShape groupShape) {
                collectLegacyShapeText(groupShape.getShapes(), text);
            }
        }
    }

    private String extractSlideText(XSLFSlide slide) {
        StringBuilder text = new StringBuilder();
        collectShapeText(slide.getShapes(), text);
        return text.toString();
    }

    private void collectShapeText(List<XSLFShape> shapes, StringBuilder text) {
        for (XSLFShape shape : shapes) {
            if (shape instanceof XSLFTextShape textShape) {
                String value = textShape.getText();
                if (value != null && !value.isBlank()) {
                    if (text.length() > 0) {
                        text.append('\n');
                    }
                    text.append(value.trim());
                }
            } else if (shape instanceof XSLFGroupShape groupShape) {
                collectShapeText(groupShape.getShapes(), text);
            }
        }
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public int parseText(Long materialId, Long userId, InputStream inputStream) {
        clearPages(materialId);
        try {
            String text = new String(inputStream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
            if (text.isEmpty()) {
                return 0;
            }
            MaterialPage page = new MaterialPage();
            page.setMaterialId(materialId);
            page.setUserId(userId);
            page.setPageNo(1);
            page.setContent(text);
            page.setParseStatus("SUCCESS");
            page.setDocType("TEXT");
            page.setCreatedAt(LocalDateTime.now());
            pageMapper.insert(page);
            return 1;
        } catch (Exception e) {
            log.warn("解析文本资料失败，materialId={}", materialId, e);
            return 0;
        }
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public int parseDocx(Long materialId, Long userId, InputStream inputStream) {
        clearPages(materialId);
        int saved = 0;
        try (XWPFDocument doc = new XWPFDocument(inputStream)) {
            StringBuilder chunk = new StringBuilder();
            int pageNo = 0;
            for (XWPFParagraph paragraph : doc.getParagraphs()) {
                String text = paragraph.getText();
                if (text == null || text.isBlank()) {
                    continue;
                }
                chunk.append(text.trim()).append('\n');
                // Word 没有稳定分页，按约 2500 字切块，避免一整本书只有一页
                if (chunk.length() >= 2500) {
                    pageNo++;
                    saved += saveDocxPage(materialId, userId, pageNo, chunk.toString());
                    chunk.setLength(0);
                }
            }
            if (!chunk.toString().isBlank()) {
                pageNo++;
                saved += saveDocxPage(materialId, userId, pageNo, chunk.toString());
            }
        } catch (Exception e) {
            log.warn("解析 DOCX 失败，materialId={}", materialId, e);
        }
        return saved;
    }

    private void clearPages(Long materialId) {
        pageMapper.delete(new QueryWrapper<MaterialPage>().eq("material_id", materialId));
    }

    private int saveDocxPage(Long materialId, Long userId, int pageNo, String content) {
        if (content == null || content.isBlank()) {
            return 0;
        }
        MaterialPage page = new MaterialPage();
        page.setMaterialId(materialId);
        page.setUserId(userId);
        page.setPageNo(pageNo);
        page.setContent(content.trim());
        page.setParseStatus("SUCCESS");
        page.setDocType("DOCX");
        page.setCreatedAt(LocalDateTime.now());
        pageMapper.insert(page);
        return 1;
    }

    private int saveSlidePage(Long materialId, Long userId, int pageNo, String content) {
        if (content == null || content.isBlank()) {
            return 0;
        }
        MaterialPage page = new MaterialPage();
        page.setMaterialId(materialId);
        page.setUserId(userId);
        page.setPageNo(pageNo);
        page.setContent(content.trim());
        page.setParseStatus("SUCCESS");
        page.setDocType("PPT");
        page.setCreatedAt(LocalDateTime.now());
        pageMapper.insert(page);
        return 1;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public int countByMaterial(Long userId, Long materialId) {
        return Math.toIntExact(pageMapper.selectCount(new QueryWrapper<MaterialPage>()
                .eq("material_id", materialId)
                .eq("user_id", userId)));
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<MaterialPageVO> listByMaterial(Long materialId) {
        checkMaterial(materialId);

        QueryWrapper<MaterialPage> wrapper = new QueryWrapper<>();
        wrapper.eq("material_id", materialId);
        wrapper.orderByAsc("page_no");

        List<MaterialPageVO> result = new ArrayList<>();
        for (MaterialPage page : pageMapper.selectList(wrapper)) {
            MaterialPageVO vo = new MaterialPageVO();
            vo.setPageNo(page.getPageNo());
            vo.setContent(page.getContent());
            result.add(vo);
        }
        return result;
    }

    // [注解] @Override：实现 Service 接口或父类方法：编译器校验签名一致性；调用方通常依赖接口，Spring 代理（事务等切面）作用在实现外层，@Override 本身不改变调用链。
    @Override
    public List<PageSearchHitVO> search(Long materialId, String keyword) {
        Material material = checkMaterial(materialId);

        if (keyword == null || keyword.trim().length() < 2) {
            throw new BizException(ErrorCode.PARAM_ERROR, "关键词至少 2 个字");
        }

        QueryWrapper<MaterialPage> wrapper = new QueryWrapper<>();
        wrapper.eq("material_id", materialId);
        wrapper.like("content", keyword.trim());
        wrapper.orderByAsc("page_no");
        // 命中太多也没意义，给前 20 条
        wrapper.last("LIMIT 20");

        List<PageSearchHitVO> result = new ArrayList<>();
        for (MaterialPage page : pageMapper.selectList(wrapper)) {
            PageSearchHitVO vo = new PageSearchHitVO();
            vo.setMaterialId(materialId);
            vo.setMaterialTitle(material.getTitle());
            vo.setPageNo(page.getPageNo());
            vo.setSnippet(snippet(page.getContent(), keyword.trim()));
            result.add(vo);
        }
        return result;
    }

    private Material checkMaterial(Long materialId) {
        Long userId = UserContext.requireContentOwnerId();

        Material material = materialMapper.selectById(materialId);
        if (material == null || material.getDeleted() == 1 || !userId.equals(material.getUserId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "资料不存在");
        }
        return material;
    }

    /** 截取关键词附近的一段文字，给前端做高亮 */
    private String snippet(String content, String keyword) {
        int index = content.indexOf(keyword);
        if (index < 0) {
            return content.length() > 80 ? content.substring(0, 80) : content;
        }
        int start = Math.max(0, index - SNIPPET_PADDING);
        int end = Math.min(content.length(), index + keyword.length() + SNIPPET_PADDING);

        String prefix = start > 0 ? "..." : "";
        String suffix = end < content.length() ? "..." : "";
        return prefix + content.substring(start, end).replace("\n", " ") + suffix;
    }
}
