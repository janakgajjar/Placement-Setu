package com.placementsetu.resume.storage;

import com.placementsetu.exception.BadRequestException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Validates uploaded resume files using actual content signatures (magic bytes),
 * structural checks, and resource limits rather than trusting client extensions or MIME types.
 */
public final class ResumeFileValidator {

    public static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024; // 10 MB
    static final int MAX_ZIP_ENTRIES = 200;
    static final long MAX_ZIP_ENTRY_UNCOMPRESSED_BYTES = 20L * 1024 * 1024; // 20 MB
    static final long MAX_ZIP_TOTAL_UNCOMPRESSED_BYTES = 30L * 1024 * 1024; // 30 MB

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".pdf", ".docx", ".txt");

    private ResumeFileValidator() {
    }

    public enum ResumeFormat {
        PDF(".pdf", "application/pdf"),
        DOCX(".docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
        TXT(".txt", "text/plain");

        private final String extension;
        private final String canonicalMimeType;

        ResumeFormat(String extension, String canonicalMimeType) {
            this.extension = extension;
            this.canonicalMimeType = canonicalMimeType;
        }

        public String getExtension() {
            return extension;
        }

        public String getCanonicalMimeType() {
            return canonicalMimeType;
        }
    }

    public static String sanitizeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new BadRequestException("File name is missing.");
        }
        String normalized = originalFilename.replace('\\', '/');
        String baseName = Paths.get(normalized).getFileName().toString().trim();
        if (baseName.isEmpty() || baseName.equals(".") || baseName.equals("..")) {
            throw new BadRequestException("Invalid file name.");
        }
        return baseName;
    }

    public static ResumeFormat validate(byte[] bytes, String originalFilename) {
        if (bytes == null || bytes.length == 0) {
            throw new BadRequestException("Uploaded file is empty.");
        }
        if (bytes.length > MAX_FILE_SIZE_BYTES) {
            throw new BadRequestException("Uploaded file exceeds the maximum allowed size of 10 MB.");
        }

        String safeName = sanitizeFilename(originalFilename);
        String ext = extractExtension(safeName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BadRequestException("Unsupported file type. Only .pdf, .docx, and .txt files are allowed.");
        }

        return switch (ext) {
            case ".pdf" -> {
                validatePdfSignature(bytes);
                yield ResumeFormat.PDF;
            }
            case ".docx" -> {
                validateDocxStructure(bytes);
                yield ResumeFormat.DOCX;
            }
            case ".txt" -> {
                validatePlainText(bytes);
                yield ResumeFormat.TXT;
            }
            default -> throw new BadRequestException("Unsupported file type.");
        };
    }

    private static String extractExtension(String filename) {
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex < 0) {
            return "";
        }
        return filename.substring(dotIndex).toLowerCase();
    }

    private static void validatePdfSignature(byte[] bytes) {
        // %PDF- (0x25 0x50 0x44 0x46 0x2D)
        if (bytes.length < 5
                || bytes[0] != 0x25
                || bytes[1] != 0x50
                || bytes[2] != 0x44
                || bytes[3] != 0x46
                || bytes[4] != 0x2D) {
            throw new BadRequestException("Invalid PDF file: file content does not match PDF signature.");
        }
    }

    private static void validateDocxStructure(byte[] bytes) {
        // ZIP local file header signature: PK\x03\x04
        if (bytes.length < 4
                || bytes[0] != 0x50
                || bytes[1] != 0x4B
                || bytes[2] != 0x03
                || bytes[3] != 0x04) {
            throw new BadRequestException("Invalid DOCX file: file content does not match DOCX/ZIP signature.");
        }

        boolean hasContentTypes = false;
        boolean hasWordDocument = false;
        int entryCount = 0;
        long totalUncompressed = 0L;
        byte[] buffer = new byte[8192];

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new BadRequestException("Invalid DOCX file: archive exceeds maximum allowed entry count.");
                }

                String entryName = entry.getName();
                if (entryName != null) {
                    if (entryName.contains("..")) {
                        throw new BadRequestException("Invalid DOCX file: unsafe archive entry path.");
                    }
                    if ("[Content_Types].xml".equals(entryName)) {
                        hasContentTypes = true;
                    } else if ("word/document.xml".equals(entryName)) {
                        hasWordDocument = true;
                    }
                }

                long entryBytes = 0L;
                int read;
                while ((read = zis.read(buffer)) != -1) {
                    entryBytes += read;
                    totalUncompressed += read;
                    if (entryBytes > MAX_ZIP_ENTRY_UNCOMPRESSED_BYTES
                            || totalUncompressed > MAX_ZIP_TOTAL_UNCOMPRESSED_BYTES) {
                        throw new BadRequestException("Invalid DOCX file: decompressed content exceeds safety limits.");
                    }
                }
                zis.closeEntry();
            }
        } catch (BadRequestException e) {
            throw e;
        } catch (IOException e) {
            throw new BadRequestException("Invalid or corrupted DOCX file.");
        }

        if (!hasContentTypes || !hasWordDocument) {
            throw new BadRequestException("Invalid DOCX file: required Word document structure is missing.");
        }
    }

    private static void validatePlainText(byte[] bytes) {
        // Reject disguised PDF, ZIP/DOCX, or executable headers
        if (bytes.length >= 5 && bytes[0] == 0x25 && bytes[1] == 0x50 && bytes[2] == 0x44 && bytes[3] == 0x46 && bytes[4] == 0x2D) {
            throw new BadRequestException("Invalid TXT file: PDF content cannot be uploaded as .txt.");
        }
        if (bytes.length >= 4 && bytes[0] == 0x50 && bytes[1] == 0x4B && bytes[2] == 0x03 && bytes[3] == 0x04) {
            throw new BadRequestException("Invalid TXT file: ZIP/DOCX content cannot be uploaded as .txt.");
        }
        if (bytes.length >= 2 && bytes[0] == 0x4D && bytes[1] == 0x5A) {
            throw new BadRequestException("Invalid TXT file: binary executable content is not allowed.");
        }

        for (byte b : bytes) {
            if (b == 0x00) {
                throw new BadRequestException("Invalid TXT file: binary null bytes detected.");
            }
        }

        try {
            CharBuffer decoded = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes));
            if (decoded.length() == 0) {
                throw new BadRequestException("Uploaded TXT file is empty.");
            }
        } catch (CharacterCodingException e) {
            throw new BadRequestException("Invalid TXT file: content is not valid UTF-8 text.");
        }
    }
}
