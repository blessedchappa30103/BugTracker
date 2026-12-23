package org.example.bugtracker.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import tools.jackson.databind.json.JsonMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AttachmentValidatorTests {
    private static final int MAX_BYTES = 20 * 1024 * 1024;
    private final AttachmentValidator validator = new AttachmentValidator(
            JsonMapper.builder().build(), DataSize.ofBytes(MAX_BYTES)
    );

    @ParameterizedTest
    @MethodSource("allowedFormats")
    void acceptsAllowlistedContentAndDeterminesType(String name, byte[] bytes, String contentType) {
        assertThat(validator.validate(file(name, bytes))).isEqualTo(contentType);
    }

    static Stream<Arguments> allowedFormats() throws IOException {
        return Stream.of(
                Arguments.of("image.PNG", image("png"), "image/png"),
                Arguments.of("image.jpg", image("jpg"), "image/jpeg"),
                Arguments.of("image.jpeg", image("jpg"), "image/jpeg"),
                Arguments.of("image.gif", image("gif"), "image/gif"),
                Arguments.of("image.webp", Base64.getDecoder().decode(
                        "UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEADsD+JaQAA3AAAAAA"), "image/webp"),
                Arguments.of("document.pdf", text("%PDF-1.7\n%%EOF\n"), "application/pdf"),
                Arguments.of("text.txt", text("\ufeffПривет 😃\n"), "text/plain"),
                Arguments.of("text.log", text("debug\tOK\r\n"), "text/plain"),
                Arguments.of("text.csv", text("first,second\none,two"), "text/csv"),
                Arguments.of("data.json", text("\ufeff{\"text\":\"Привет 😃\"}"), "application/json"),
                Arguments.of("data.xml", text("\ufeff<report>Привет</report>"), "application/xml"),
                Arguments.of("archive.zip", zip(true), "application/zip"),
                Arguments.of("empty-archive.zip", zip(false), "application/zip"),
                Arguments.of("movie.mp4", HexFormat.of().parseHex("000000186674797069736f6d0000020069736f6d6d703431"), "video/mp4"),
                Arguments.of("movie.webm", HexFormat.of().parseHex("1a45dfa38b428681014282847765626d"), "video/webm")
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"file.exe", "file.msi", "file.dll", "file.bat", "file.cmd", "file.ps1",
            "file.sh", "file.jar", "file.apk", "file.html", "file.svg", "file", ".png", "screenshot.png.exe"})
    void rejectsUnlistedOrMissingExtension(String name) {
        assertThatThrownBy(() -> validator.validate(file(name, text("Synthetic fixture"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("extension is not allowed");
    }

    @Test
    void rejectsContentThatDoesNotMatchTheExtension() {
        rejected("renamed.png", new byte[]{'M', 'Z', 0, 0});
        rejected("malformed.txt", new byte[]{(byte) 0xc3, 0x28});
        rejected("binary.log", new byte[]{'a', 0, 'b'});
        rejected("malformed.json", text("[1,]"));
        rejected("two-roots.json", text("{} {}"));
        rejected("malformed.xml", text("<report>"));
        rejected("dtd.xml", text("<!DOCTYPE report><report/>"));
        rejected("vector.xml", text("<svg xmlns=\"http://www.w3.org/2000/svg\"/>"));
        rejected("invalid.zip", new byte[]{'P', 'K', 3, 4});
        rejected("non-webm.webm", HexFormat.of().parseHex("1a45dfa38b428681014282846d6b7620"));
        rejected("non-mp4.mp4", HexFormat.of().parseHex("00000010667479707174202000000200"));
    }

    @Test
    void checksFileSizeAndCountsNameInUtf16() {
        assertThatThrownBy(() -> validator.validate(file("empty.txt", new byte[0])))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("File is empty");
        byte[] maximum = new byte[MAX_BYTES];
        Arrays.fill(maximum, (byte) 'a');
        assertThat(validator.validate(file("maximum.txt", maximum))).isEqualTo("text/plain");
        assertThatThrownBy(() -> validator.validate(file("oversize.txt", new byte[MAX_BYTES + 1])))
                .isInstanceOf(MaxUploadSizeExceededException.class);
        assertThat(validator.validate(file("😀".repeat(125) + "ж.txt", text("valid")))).isEqualTo("text/plain");
        assertThatThrownBy(() -> validator.validate(file("😀".repeat(126) + ".txt", text("valid"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("255");
    }

    private void rejected(String name, byte[] bytes) {
        assertThatThrownBy(() -> validator.validate(file(name, bytes)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("content does not match");
    }

    private static MockMultipartFile file(String name, byte[] bytes) {
        return new MockMultipartFile("file", name, "application/octet-stream", bytes);
    }

    private static byte[] text(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] image(String format) throws IOException {
        var buffer = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), format, buffer);
        return buffer.toByteArray();
    }

    private static byte[] zip(boolean withEntry) throws IOException {
        var buffer = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(buffer)) {
            if (withEntry) {
                zip.putNextEntry(new ZipEntry("sample.log"));
                zip.write(text("QA fixture"));
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
    }
}
