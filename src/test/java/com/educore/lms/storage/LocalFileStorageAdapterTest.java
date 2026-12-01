package com.educore.lms.storage;

import com.educore.lms.common.exception.BadRequestException;
import com.educore.lms.common.exception.FileStorageException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalFileStorageAdapterTest {

    @TempDir
    Path tempDir;

    private LocalFileStorageAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new LocalFileStorageAdapter(tempDir.toString());
    }

    @Test
    void store_validFile_persistsFileAndReturnsStoredFile() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "lecture notes.pdf",
                "application/pdf",
                "pdf-content".getBytes(StandardCharsets.UTF_8)
        );

        StoredFile stored = adapter.store(file, "courses/cs101");

        assertThat(stored.storageKey()).startsWith("courses/cs101/");
        assertThat(stored.storageKey()).endsWith("_lecture_notes.pdf");
        assertThat(stored.originalName()).isEqualTo("lecture notes.pdf");
        assertThat(stored.contentType()).isEqualTo("application/pdf");
        assertThat(stored.size()).isEqualTo(11L);
        assertThat(stored.url()).isEqualTo("/uploads/" + stored.storageKey());
        assertThat(Files.exists(tempDir.resolve(stored.storageKey()))).isTrue();
    }

    @Test
    void load_existingFile_returnsReadableResource() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "syllabus.txt",
                "text/plain",
                "hello educore".getBytes(StandardCharsets.UTF_8)
        );
        StoredFile stored = adapter.store(file, "notices");

        Resource resource = adapter.load(stored.storageKey());

        assertThat(resource.exists()).isTrue();
        assertThat(resource.isReadable()).isTrue();
        assertThat(resource.getContentAsString(StandardCharsets.UTF_8)).isEqualTo("hello educore");
    }

    @Test
    void delete_existingFile_removesFileFromDisk() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "diagram.png",
                "image/png",
                new byte[]{1, 2, 3, 4}
        );
        StoredFile stored = adapter.store(file, "materials");
        Path storedPath = tempDir.resolve(stored.storageKey());
        assertThat(Files.exists(storedPath)).isTrue();

        adapter.delete(stored.storageKey());

        assertThat(Files.exists(storedPath)).isFalse();
        assertThatThrownBy(() -> adapter.load(stored.storageKey()))
                .isInstanceOf(FileStorageException.class);
    }

    @Test
    void storeAndLoad_pathTraversal_throwsBadRequestException() {
        MockMultipartFile traversalFile = new MockMultipartFile(
                "file",
                "../../secret.txt",
                "text/plain",
                "bad".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> adapter.store(traversalFile, "materials"))
                .isInstanceOf(BadRequestException.class);

        MockMultipartFile validFile = new MockMultipartFile(
                "file",
                "notes.txt",
                "text/plain",
                "ok".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> adapter.store(validFile, "../outside"))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> adapter.load("../outside/notes.txt"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void store_disallowedExtension_throwsBadRequestException() {
        MockMultipartFile exeFile = new MockMultipartFile(
                "file",
                "malware.exe",
                "application/octet-stream",
                "mz".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> adapter.store(exeFile, "submissions"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("exe");
    }
}
