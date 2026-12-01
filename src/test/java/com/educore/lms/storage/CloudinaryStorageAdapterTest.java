package com.educore.lms.storage;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CloudinaryStorageAdapterTest {

    @Mock
    private Cloudinary cloudinary;

    @Mock
    private Uploader uploader;

    private CloudinaryStorageAdapter adapter;

    @BeforeEach
    void setUp() {
        when(cloudinary.uploader()).thenReturn(uploader);
        adapter = new CloudinaryStorageAdapter(cloudinary);
    }

    @Test
    @SuppressWarnings("unchecked")
    void store_validFile_uploadsWithAutoResourceTypeAndReturnsStoredFile() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "slides.pptx",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "pptx-bytes".getBytes(StandardCharsets.UTF_8)
        );
        when(uploader.upload(any(byte[].class), anyMap())).thenReturn(Map.of(
                "public_id", "courses/abc-123",
                "secure_url", "https://res.cloudinary.com/demo/raw/upload/courses/abc-123.pptx"
        ));

        StoredFile stored = adapter.store(file, "courses");

        ArgumentCaptor<Map<String, Object>> optionsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(uploader).upload(eq(file.getBytes()), optionsCaptor.capture());
        assertThat(optionsCaptor.getValue())
                .containsEntry("resource_type", "auto")
                .containsEntry("folder", "courses");
        assertThat(stored.storageKey()).isEqualTo("courses/abc-123");
        assertThat(stored.originalName()).isEqualTo("slides.pptx");
        assertThat(stored.size()).isEqualTo(10L);
        assertThat(stored.url()).isEqualTo("https://res.cloudinary.com/demo/raw/upload/courses/abc-123.pptx");
    }

    @Test
    void delete_validStorageKey_invokesCloudinaryDestroy() throws Exception {
        when(uploader.destroy(eq("courses/abc-123"), anyMap())).thenReturn(Map.of("result", "ok"));

        adapter.delete("courses/abc-123");

        verify(uploader).destroy(eq("courses/abc-123"), anyMap());
    }
}
