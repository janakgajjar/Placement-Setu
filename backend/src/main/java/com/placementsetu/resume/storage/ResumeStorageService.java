package com.placementsetu.resume.storage;

import com.placementsetu.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

/**
 * Local-disk implementation of the "storage_key" reference described in
 * Section 18 of the architecture doc ("resume files should be represented
 * through controlled storage/reference metadata"). Swap this out for S3/MinIO
 * behind the same interface when Docker/object storage is introduced
 * (Section 21 item 27) without touching ResumeService.
 */
@Component
public class ResumeStorageService {

    private final Path baseDir;

    public ResumeStorageService(@Value("${app.storage.resume-dir}") String resumeDir) {
        this.baseDir = Paths.get(resumeDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(baseDir);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create resume storage directory: " + baseDir, e);
        }
    }

    /** Validates actual file content (magic bytes + structure + size) and stores using a server-generated filename. */
    public String store(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("No file was uploaded.");
        }
        if (file.getSize() > ResumeFileValidator.MAX_FILE_SIZE_BYTES) {
            throw new BadRequestException("Uploaded file exceeds the maximum allowed size of 10 MB.");
        }

        byte[] bytes = readBoundedBytes(file);
        ResumeFileValidator.ResumeFormat format = ResumeFileValidator.validate(bytes, file.getOriginalFilename());

        String storageKey = UUID.randomUUID() + format.getExtension();
        Path target = baseDir.resolve(storageKey).normalize();

        // Path Traversal Guard: ensure target file remains inside baseDir
        if (!target.startsWith(baseDir)) {
            throw new SecurityException("Invalid target file path traversal detected.");
        }

        try {
            Files.write(target, bytes);
            return storageKey;
        } catch (IOException e) {
            Files.deleteIfExists(target);
            throw e;
        }
    }

    private byte[] readBoundedBytes(MultipartFile file) throws IOException {
        try (InputStream in = file.getInputStream()) {
            byte[] data = in.readNBytes((int) ResumeFileValidator.MAX_FILE_SIZE_BYTES + 1);
            if (data.length > ResumeFileValidator.MAX_FILE_SIZE_BYTES) {
                throw new BadRequestException("Uploaded file exceeds the maximum allowed size of 10 MB.");
            }
            return data;
        }
    }

    public org.springframework.core.io.Resource loadAsResource(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new IllegalArgumentException("Storage key is missing.");
        }
        Path target = baseDir.resolve(storageKey).normalize();
        if (!target.startsWith(baseDir) || !Files.exists(target) || !Files.isReadable(target)) {
            throw new com.placementsetu.exception.ResourceNotFoundException("Resume file not found on storage.");
        }
        return new org.springframework.core.io.PathResource(target);
    }

    public void delete(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        try {
            Path target = baseDir.resolve(storageKey).normalize();
            if (target.startsWith(baseDir)) {
                Files.deleteIfExists(target);
            }
        } catch (IOException ignored) {
            // Best-effort cleanup — a leftover file on disk is not worth failing the request for.
        }
    }
}
