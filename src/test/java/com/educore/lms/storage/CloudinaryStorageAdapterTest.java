package com.educore.lms.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.cloudinary.utils.ObjectUtils;
import com.educore.lms.common.exception.FileStorageException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class CloudinaryStorageAdapterTest {

    @Mock
    private Cloudinary cloudinary;

    @Mock
    private Uploader uploader;

    private CloudinaryStorageAdapter storageAdapter;

    @BeforeEach
    void setUp() {
        when(cloudinary.uploader()).thenReturn(uploader);
        storageAdapter = new CloudinaryStorageAdapter(cloudinary);
    }

    @Test
    void store_validFile_uploadsWithAutoResourceTypeAndReturnsStoredFile() throws IOException {
        byte[] content = "PDF bytes".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "syllabus.pdf",
                "application/pdf",
                content
        );

        when(uploader.upload(any(byte[].class), anyMap())).thenReturn(Map.of(
                "public_id", "courses/10/abc-123",
                "secure_url", "https://res.cloudinary.com/demo/raw/upload/v1/courses/10/abc-123.pdf"
        ));

        StoredFile stored = storageAdapter.store(file, "courses/10");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> optionsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(uploader).upload(eq(content), optionsCaptor.capture());

        Map<String, Object> capturedOptions = optionsCaptor.getValue();
        assertThat(capturedOptions).containsEntry("resource_type", "auto");
        assertThat(capturedOptions).containsEntry("folder", "courses/10");
        assertThat(capturedOptions.get("public_id")).isNotNull();

        assertThat(stored.storageKey()).isEqualTo("courses/10/abc-123");
        assertThat(stored.originalName()).isEqualTo("syllabus.pdf");
        assertThat(stored.contentType()).isEqualTo("application/pdf");
        assertThat(stored.size()).isEqualTo(content.length);
        assertThat(stored.url()).isEqualTo("https://res.cloudinary.com/demo/raw/upload/v1/courses/10/abc-123.pdf");
    }

    @Test
    void delete_existingKey_invokesCloudinaryDestroy() throws IOException {
        when(uploader.destroy(eq("courses/10/abc-123"), anyMap())).thenReturn(Map.of("result", "ok"));

        storageAdapter.delete("courses/10/abc-123");

        verify(uploader).destroy("courses/10/abc-123", ObjectUtils.emptyMap());
    }

    @Test
    void store_uploaderIoException_throwsFileStorageException() throws IOException {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "slides.pptx",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "PPTX".getBytes(StandardCharsets.UTF_8)
        );
        when(uploader.upload(any(byte[].class), anyMap())).thenThrow(new IOException("Network timeout"));

        assertThatThrownBy(() -> storageAdapter.store(file, "slides"))
                .isInstanceOf(FileStorageException.class)
                .hasMessageContaining("Failed to upload file to Cloudinary");
    }
}
