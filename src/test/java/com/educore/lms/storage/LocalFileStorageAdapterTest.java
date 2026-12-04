package com.educore.lms.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.ResourceNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

class LocalFileStorageAdapterTest {

    @TempDir
    Path tempDir;

    private LocalFileStorageAdapter storageAdapter;

    @BeforeEach
    void setUp() {
        storageAdapter = new LocalFileStorageAdapter(tempDir.toString());
    }

    @Test
    void store_validFile_savesFileWithUuidKeyAndReturnsMetadata() throws IOException {
        byte[] content = "Lecture notes content".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "lecture 1 (final).pdf",
                "application/pdf",
                content
        );

        StoredFile stored = storageAdapter.store(file, "courses/cs101");

        assertThat(stored.storageKey()).startsWith("courses/cs101/");
        assertThat(stored.storageKey()).endsWith("_lecture_1__final_.pdf");
        assertThat(stored.originalName()).isEqualTo("lecture 1 (final).pdf");
        assertThat(stored.contentType()).isEqualTo("application/pdf");
        assertThat(stored.size()).isEqualTo(content.length);
        assertThat(stored.url()).isEqualTo("/uploads/" + stored.storageKey());

        Path expectedPath = tempDir.resolve(stored.storageKey());
        assertThat(Files.exists(expectedPath)).isTrue();
        assertThat(Files.readAllBytes(expectedPath)).isEqualTo(content);
    }

    @Test
    void load_existingFile_returnsReadableResource() throws IOException {
        byte[] content = "Sample text content".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "notes.txt",
                "text/plain",
                content
        );
        StoredFile stored = storageAdapter.store(file, "materials");

        Resource loaded = storageAdapter.load(stored.storageKey());

        assertThat(loaded.exists()).isTrue();
        assertThat(loaded.isReadable()).isTrue();
        assertThat(loaded.getContentAsByteArray()).isEqualTo(content);
    }

    @Test
    void delete_existingFile_removesFileFromDisk() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "diagram.png",
                "image/png",
                new byte[]{1, 2, 3, 4}
        );
        StoredFile stored = storageAdapter.store(file, "images");
        Path storedPath = tempDir.resolve(stored.storageKey());
        assertThat(Files.exists(storedPath)).isTrue();

        storageAdapter.delete(stored.storageKey());

        assertThat(Files.exists(storedPath)).isFalse();
        assertThatThrownBy(() -> storageAdapter.load(stored.storageKey()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void storeAndLoad_pathTraversalAttempt_throwsBadRequestException() {
        MockMultipartFile maliciousFile = new MockMultipartFile(
                "file",
                "../../secret.pdf",
                "application/pdf",
                "data".getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile normalFile = new MockMultipartFile(
                "file",
                "valid.pdf",
                "application/pdf",
                "data".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> storageAdapter.store(maliciousFile, "courses"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("path traversal");

        assertThatThrownBy(() -> storageAdapter.store(normalFile, "../outside"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("path traversal");

        assertThatThrownBy(() -> storageAdapter.load("../outside.pdf"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("path traversal");

        assertThatThrownBy(() -> storageAdapter.delete("courses/../../secret.pdf"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("path traversal");
    }

    @Test
    void store_disallowedExtension_throwsBadRequestException() {
        MockMultipartFile executableFile = new MockMultipartFile(
                "file",
                "payload.exe",
                "application/octet-stream",
                "MZ".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> storageAdapter.store(executableFile, "materials"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not allowed");
    }

    @Test
    void store_fileExceedingMaxSize_throwsBadRequestException() {
        byte[] oversized = new byte[(20 * 1024 * 1024) + 1];
        MockMultipartFile largeFile = new MockMultipartFile(
                "file",
                "huge-archive.zip",
                "application/zip",
                oversized
        );

        assertThatThrownBy(() -> storageAdapter.store(largeFile, "archives"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("20 MB");
    }
}
