package com.educore.lms.config;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/**
 * Builds the small, real files the demo data uploads (lecture notes, assignment briefs, student reports),
 * so every demo "Download" button returns an actual, openable PDF.
 */
final class DemoFiles {

    private DemoFiles() {
    }

    /** A valid one-page A4 PDF with a heading and body lines (Helvetica, ASCII text). */
    static byte[] pdf(String heading, List<String> lines) {
        StringBuilder content = new StringBuilder();
        content.append("BT\n/F1 18 Tf\n56 780 Td\n(").append(escape(heading)).append(") Tj\n");
        content.append("/F1 11 Tf\n0 -30 Td\n");
        boolean first = true;
        for (String line : wrap(lines, 90)) {
            if (!first) {
                content.append("0 -16 Td\n");
            }
            content.append('(').append(escape(line)).append(") Tj\n");
            first = false;
        }
        content.append("ET\n");
        String stream = content.toString();

        List<String> objects = List.of(
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                        + "/Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>",
                "<< /Length " + stream.length() + " >>\nstream\n" + stream + "endstream"
        );

        StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(pdf.length());
            pdf.append(i + 1).append(" 0 obj\n").append(objects.get(i)).append("\nendobj\n");
        }
        int xrefOffset = pdf.length();
        pdf.append("xref\n0 ").append(objects.size() + 1).append('\n');
        pdf.append("0000000000 65535 f \n");
        for (int offset : offsets) {
            pdf.append(String.format("%010d 00000 n \n", offset));
        }
        pdf.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R >>\n");
        pdf.append("startxref\n").append(xrefOffset).append("\n%%EOF\n");
        return pdf.toString().getBytes(StandardCharsets.US_ASCII);
    }

    static MultipartFile pdfFile(String filename, String heading, List<String> lines) {
        return new InMemoryFile(filename, "application/pdf", pdf(heading, lines));
    }

    private static List<String> wrap(List<String> lines, int width) {
        List<String> out = new ArrayList<>();
        for (String raw : lines) {
            String line = ascii(raw);
            if (line.isEmpty()) {
                out.add("");
                continue;
            }
            while (line.length() > width) {
                int cut = line.lastIndexOf(' ', width);
                if (cut <= 0) {
                    cut = width;
                }
                out.add(line.substring(0, cut).trim());
                line = line.substring(cut).trim();
            }
            out.add(line);
        }
        return out;
    }

    private static String ascii(String text) {
        return text == null ? "" : text.replaceAll("[^\\x20-\\x7E]", "-");
    }

    private static String escape(String text) {
        return ascii(text).replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    /** Minimal MultipartFile backed by a byte array, used to push generated files through StorageService. */
    static final class InMemoryFile implements MultipartFile {

        private final String filename;
        private final String contentType;
        private final byte[] bytes;

        InMemoryFile(String filename, String contentType, byte[] bytes) {
            this.filename = filename;
            this.contentType = contentType;
            this.bytes = bytes;
        }

        @Override
        public String getName() {
            return "file";
        }

        @Override
        public String getOriginalFilename() {
            return filename;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public boolean isEmpty() {
            return bytes.length == 0;
        }

        @Override
        public long getSize() {
            return bytes.length;
        }

        @Override
        public byte[] getBytes() {
            return bytes.clone();
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(bytes);
        }

        @Override
        public void transferTo(File dest) throws IOException {
            Files.write(dest.toPath(), bytes);
        }
    }
}
