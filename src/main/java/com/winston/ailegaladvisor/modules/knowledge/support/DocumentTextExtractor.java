package com.winston.ailegaladvisor.modules.knowledge.support;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 从上传文件抽取纯文本（txt/md/pdf/docx/doc）。
 */
@Component
public class DocumentTextExtractor {

    public String extract(InputStream in, String originalName, String contentType) throws IOException {
        String ext = extensionOf(originalName);
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if ("pdf".equals(ext) || ct.contains("pdf")) {
            return extractPdf(in);
        }
        if ("docx".equals(ext) || ct.contains("wordprocessingml")) {
            return extractDocx(in);
        }
        if ("doc".equals(ext) || ct.contains("msword")) {
            // 少数环境会把 docx 误报为 msword，优先尝试 docx
            byte[] bytes = in.readAllBytes();
            try {
                return extractDocx(new ByteArrayInputStream(bytes));
            } catch (Exception ignored) {
                return extractDoc(new ByteArrayInputStream(bytes));
            }
        }
        // 默认按 UTF-8 文本处理
        String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        return normalize(text);
    }

    private String extractPdf(InputStream in) throws IOException {
        try (PDDocument document = Loader.loadPDF(in.readAllBytes())) {
            PDFTextStripper stripper = new PDFTextStripper();
            return normalize(stripper.getText(document));
        }
    }

    private String extractDocx(InputStream in) throws IOException {
        try (XWPFDocument document = new XWPFDocument(in);
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            return normalize(extractor.getText());
        }
    }

    private String extractDoc(InputStream in) throws IOException {
        try (HWPFDocument document = new HWPFDocument(in);
             WordExtractor extractor = new WordExtractor(document)) {
            return normalize(extractor.getText());
        }
    }

    private static String normalize(String text) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        return text.replace("\r\n", "\n").replace('\r', '\n').trim();
    }

    private static String extensionOf(String name) {
        if (!StringUtils.hasText(name)) {
            return "";
        }
        int idx = name.lastIndexOf('.');
        if (idx < 0 || idx == name.length() - 1) {
            return "";
        }
        return name.substring(idx + 1).toLowerCase(Locale.ROOT);
    }
}
