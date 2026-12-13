package com.placementsetu.resume;

import com.placementsetu.exception.BadRequestException;
import com.placementsetu.exception.ResourceNotFoundException;
import com.placementsetu.resume.service.FileTextExtractor;
import com.placementsetu.resume.storage.ResumeFileValidator;
import com.placementsetu.resume.storage.ResumeStorageService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResumeValidationAndStorageTest {

    @TempDir
    Path tempStorageDir;

    private final FileTextExtractor textExtractor = new FileTextExtractor();

    private byte[] createValidPdfBytes(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText(text);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private byte[] createValidDocxBytes(String text) throws Exception {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText(text);
            doc.write(out);
            return out.toByteArray();
        }
    }

    private byte[] createMalformedZipBytes(String entryName, byte[] content) throws Exception {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream(); ZipOutputStream zos = new ZipOutputStream(out)) {
            zos.putNextEntry(new ZipEntry(entryName));
            zos.write(content);
            zos.closeEntry();
            zos.finish();
            return out.toByteArray();
        }
    }

    @Test
    void validPdfUploadAndDownloadAndExtraction_succeeds() throws Exception {
        ResumeStorageService storage = new ResumeStorageService(tempStorageDir.toString());
        byte[] pdfBytes = createValidPdfBytes("Aarav Patel Java Spring Boot");
        MockMultipartFile file = new MockMultipartFile("file", "resume.pdf", "application/pdf", pdfBytes);

        String storageKey = storage.store(file);
        assertThat(storageKey).endsWith(".pdf");
        assertThat(Files.exists(tempStorageDir.resolve(storageKey))).isTrue();

        Resource loaded = storage.loadAsResource(storageKey);
        assertThat(loaded.exists()).isTrue();
        assertThat(loaded.contentLength()).isEqualTo(pdfBytes.length);

        String extracted = textExtractor.extractText(file);
        assertThat(extracted).contains("Aarav Patel");
    }

    @Test
    void validDocxUploadAndExtraction_succeeds() throws Exception {
        ResumeStorageService storage = new ResumeStorageService(tempStorageDir.toString());
        byte[] docxBytes = createValidDocxBytes("Diya Shah React TypeScript");
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "resume.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                docxBytes
        );

        String storageKey = storage.store(file);
        assertThat(storageKey).endsWith(".docx");
        assertThat(Files.exists(tempStorageDir.resolve(storageKey))).isTrue();

        String extracted = textExtractor.extractText(file);
        assertThat(extracted).contains("Diya Shah");
    }

    @Test
    void pdfRenamedAsDocx_isRejectedAndLeavesNoFiles() throws Exception {
        ResumeStorageService storage = new ResumeStorageService(tempStorageDir.toString());
        byte[] pdfBytes = createValidPdfBytes("Disguised PDF");
        MockMultipartFile spoofed = new MockMultipartFile("file", "spoof.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", pdfBytes);

        assertThatThrownBy(() -> storage.store(spoofed))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DOCX/ZIP signature");
        assertThat(Files.list(tempStorageDir)).isEmpty();
    }

    @Test
    void docxRenamedAsPdf_isRejectedAndLeavesNoFiles() throws Exception {
        ResumeStorageService storage = new ResumeStorageService(tempStorageDir.toString());
        byte[] docxBytes = createValidDocxBytes("Disguised DOCX");
        MockMultipartFile spoofed = new MockMultipartFile("file", "spoof.pdf", "application/pdf", docxBytes);

        assertThatThrownBy(() -> storage.store(spoofed))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("PDF signature");
        assertThat(Files.list(tempStorageDir)).isEmpty();
    }

    @Test
    void invalidContentsWithValidExtension_isRejected() throws Exception {
        ResumeStorageService storage = new ResumeStorageService(tempStorageDir.toString());
        byte[] fakeExecutable = new byte[]{0x4D, 0x5A, 0x00, 0x01, 0x02};

        MockMultipartFile fakePdf = new MockMultipartFile("file", "malware.pdf", "application/pdf", fakeExecutable);
        MockMultipartFile fakeTxt = new MockMultipartFile("file", "malware.txt", "text/plain", fakeExecutable);

        assertThatThrownBy(() -> storage.store(fakePdf)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> storage.store(fakeTxt)).isInstanceOf(BadRequestException.class);
        assertThat(Files.list(tempStorageDir)).isEmpty();
    }

    @Test
    void malformedDocxZipStructure_isRejected() throws Exception {
        ResumeStorageService storage = new ResumeStorageService(tempStorageDir.toString());
        byte[] plainZip = createMalformedZipBytes("hello.txt", "not a docx".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile badDocx = new MockMultipartFile("file", "bad.docx", "application/octet-stream", plainZip);

        assertThatThrownBy(() -> storage.store(badDocx))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Word document structure");
        assertThat(Files.list(tempStorageDir)).isEmpty();
    }

    @Test
    void oversizedFile_isRejectedAndLeavesNoFiles() throws Exception {
        ResumeStorageService storage = new ResumeStorageService(tempStorageDir.toString());
        byte[] oversized = new byte[(int) ResumeFileValidator.MAX_FILE_SIZE_BYTES + 10];
        oversized[0] = 0x25;
        oversized[1] = 0x50;
        oversized[2] = 0x44;
        oversized[3] = 0x46;
        oversized[4] = 0x2D;
        MockMultipartFile hugePdf = new MockMultipartFile("file", "huge.pdf", "application/pdf", oversized);

        assertThatThrownBy(() -> storage.store(hugePdf))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("10 MB");
        assertThat(Files.list(tempStorageDir)).isEmpty();
    }

    @Test
    void pathTraversalFilename_isSanitizedAndStoredInsideBaseDir() throws Exception {
        ResumeStorageService storage = new ResumeStorageService(tempStorageDir.toString());
        byte[] txtBytes = "Valid resume text".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile traversalFile = new MockMultipartFile("file", "../../etc/passwd/resume.txt", "text/plain", txtBytes);

        String storageKey = storage.store(traversalFile);
        Path storedPath = tempStorageDir.resolve(storageKey).normalize();
        assertThat(storedPath.startsWith(tempStorageDir)).isTrue();
        assertThat(storageKey).endsWith(".txt").doesNotContain("..");

        assertThatThrownBy(() -> storage.loadAsResource("../../application.yml"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
