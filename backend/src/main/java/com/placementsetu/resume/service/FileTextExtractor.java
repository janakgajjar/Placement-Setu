package com.placementsetu.resume.service;

import com.placementsetu.resume.storage.ResumeFileValidator;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class FileTextExtractor {

    public String extractText(MultipartFile file) throws IOException {
        if (file == null) {
            throw new IllegalArgumentException("File is missing");
        }
        return extractTextFromBytes(file.getBytes(), file.getOriginalFilename());
    }

    public String extractTextFromBytes(byte[] bytes, String fileName) throws IOException {
        ResumeFileValidator.ResumeFormat format = ResumeFileValidator.validate(bytes, fileName);

        return switch (format) {
            case TXT -> new String(bytes, StandardCharsets.UTF_8);
            case PDF -> {
                try (PDDocument document = Loader.loadPDF(bytes)) {
                    PDFTextStripper stripper = new PDFTextStripper();
                    yield stripper.getText(document);
                }
            }
            case DOCX -> {
                try (ByteArrayInputStream bis = new ByteArrayInputStream(bytes);
                     XWPFDocument document = new XWPFDocument(bis)) {
                    StringBuilder text = new StringBuilder();
                    document.getParagraphs().forEach(p -> text.append(p.getText()).append("\n"));
                    document.getTables().forEach(table ->
                            table.getRows().forEach(row ->
                                    row.getTableCells().forEach(cell -> text.append(cell.getText()).append("\n"))));
                    yield text.toString();
                }
            }
        };
    }
}
