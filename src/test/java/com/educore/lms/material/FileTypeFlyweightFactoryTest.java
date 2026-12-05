package com.educore.lms.material;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FileTypeFlyweightFactoryTest {

    private FileTypeFlyweightFactory factory;

    @BeforeEach
    void setUp() {
        factory = new FileTypeFlyweightFactory();
    }

    @Test
    void getFileTypeInfo_repeatedPdfLookup_returnsSameInstance() {
        FileTypeInfo first = factory.getFileTypeInfo("pdf");
        FileTypeInfo second = factory.getFileTypeInfo("pdf");

        assertThat(first).isSameAs(second);
        assertThat(first.extension()).isEqualTo("pdf");
        assertThat(first.previewable()).isTrue();
    }

    @Test
    void getFileTypeInfo_caseInsensitiveLookup_returnsSameInstance() {
        FileTypeInfo lower = factory.getFileTypeInfo("pdf");
        FileTypeInfo upper = factory.getFileTypeInfo("PDF");
        FileTypeInfo dotted = factory.getFileTypeInfo(" .Pdf ");

        assertThat(upper).isSameAs(lower);
        assertThat(dotted).isSameAs(lower);
    }

    @Test
    void getFileTypeInfo_unknownExtension_returnsSharedUnknownFallback() {
        FileTypeInfo exe = factory.getFileTypeInfo("exe");
        FileTypeInfo blank = factory.getFileTypeInfo("  ");
        FileTypeInfo nullExt = factory.getFileTypeInfo(null);

        assertThat(exe.extension()).isEqualTo("unknown");
        assertThat(blank).isSameAs(exe);
        assertThat(nullExt).isSameAs(exe);
    }

    @Test
    void getFileTypeInfo_thousandLookups_cacheSizeStaysSmall() {
        List<String> extensions = List.of(
                "pdf", "PDF", "docx", "pptx", "xlsx", "zip", "png", "jpg", "mp4", "txt", "link", "exe", "bin"
        );

        for (int i = 0; i < 1000; i++) {
            factory.getFileTypeInfo(extensions.get(i % extensions.size()) + (i % 17 == 0 ? "_custom" : ""));
        }

        assertThat(factory.cacheSize()).isLessThanOrEqualTo(11);
    }
}
