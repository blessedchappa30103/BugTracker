package org.example.bugtracker.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

@Component
class AttachmentValidator {
    private static final int HEADER_LIMIT = 4096;
    private static final Map<String, String> CONTENT_TYPES = Map.ofEntries(
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("webp", "image/webp"),
            Map.entry("gif", "image/gif"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("txt", "text/plain"),
            Map.entry("log", "text/plain"),
            Map.entry("csv", "text/csv"),
            Map.entry("json", "application/json"),
            Map.entry("xml", "application/xml"),
            Map.entry("zip", "application/zip"),
            Map.entry("mp4", "video/mp4"),
            Map.entry("webm", "video/webm")
    );
    private static final Set<String> MP4_BRANDS = Set.of(
            "isom", "iso2", "iso3", "iso4", "iso5", "iso6", "iso7", "iso8", "iso9",
            "mp41", "mp42", "avc1", "M4V ", "dash", "MSNV"
    );

    private final ObjectMapper objectMapper;
    private final long maxBytes;

    AttachmentValidator(ObjectMapper objectMapper,
                        @Value("${spring.servlet.multipart.max-file-size}") DataSize maxFileSize) {
        this.objectMapper = objectMapper;
        this.maxBytes = maxFileSize.toBytes();
    }

    String validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File is empty");
        }
        if (file.getSize() > maxBytes) {
            throw new MaxUploadSizeExceededException(maxBytes);
        }
        String fileName = file.getOriginalFilename();
        if (fileName == null || fileName.isBlank() || fileName.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid attachment file name");
        }
        if (fileName.length() > 255) {
            throw new IllegalArgumentException("Attachment file name must not exceed 255 characters");
        }
        int dot = fileName.lastIndexOf('.');
        String extension = dot > 0 ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        String contentType = CONTENT_TYPES.get(extension);
        if (contentType == null) {
            throw new IllegalArgumentException("Attachment file extension is not allowed");
        }
        try {
            if (matchesFormat(file, extension)) {
                return contentType;
            }
        } catch (CharacterCodingException | ZipException | JacksonException | XMLStreamException e) {
            throw invalidContent(extension);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read attachment", e);
        }
        throw invalidContent(extension);
    }

    private boolean matchesFormat(MultipartFile file, String extension) throws IOException, XMLStreamException {
        if (extension.equals("txt") || extension.equals("log") || extension.equals("csv")
                || extension.equals("json") || extension.equals("xml")) {
            try (Reader reader = openUtf8(file)) {
                return switch (extension) {
                    case "json" -> isJson(reader);
                    case "xml" -> isXml(reader);
                    default -> isText(reader);
                };
            }
        }
        byte[] bytes;
        try (var input = file.getInputStream()) {
            bytes = input.readNBytes(HEADER_LIMIT);
        }
        String header = new String(bytes, StandardCharsets.ISO_8859_1);
        ByteBuffer data = ByteBuffer.wrap(bytes);
        return switch (extension) {
            case "png" -> bytes.length >= 33 && header.startsWith("\u0089PNG\r\n\u001a\n")
                    && data.getInt(8) == 13 && header.startsWith("IHDR", 12)
                    && data.getInt(16) > 0 && data.getInt(20) > 0;
            case "jpg", "jpeg" -> bytes.length >= 4 && header.startsWith("\u00ff\u00d8\u00ff");
            case "gif" -> bytes.length >= 13 && (header.startsWith("GIF87a") || header.startsWith("GIF89a"))
                    && data.order(ByteOrder.LITTLE_ENDIAN).getShort(6) != 0 && data.getShort(8) != 0;
            case "webp" -> bytes.length >= 21 && header.startsWith("RIFF") && header.startsWith("WEBP", 8)
                    && (header.startsWith("VP8 ", 12) || header.startsWith("VP8L", 12) || header.startsWith("VP8X", 12))
                    && Integer.toUnsignedLong(data.order(ByteOrder.LITTLE_ENDIAN).getInt(4)) + 8 == file.getSize();
            case "pdf" -> bytes.length >= 9 && (header.startsWith("%PDF-2.0")
                    || header.startsWith("%PDF-1.") && header.charAt(7) >= '0' && header.charAt(7) <= '7')
                    && (header.charAt(8) == '\n' || header.charAt(8) == '\r');
            case "zip" -> (header.startsWith("PK\u0003\u0004") || header.startsWith("PK\u0005\u0006"))
                    && isZip(file, header);
            case "mp4" -> isMp4(data, header);
            case "webm" -> isWebm(data);
            default -> false;
        };
    }

    private Reader openUtf8(MultipartFile file) throws IOException {
        BufferedInputStream input = new BufferedInputStream(file.getInputStream());
        try {
            input.mark(3);
            if (input.read() != 0xef || input.read() != 0xbb || input.read() != 0xbf) {
                input.reset();
            }
            return new InputStreamReader(input, StandardCharsets.UTF_8.newDecoder());
        } catch (IOException e) {
            input.close();
            throw e;
        }
    }

    private boolean isText(Reader reader) throws IOException {
        char[] buffer = new char[4096];
        boolean hasText = false;
        for (int count; (count = reader.read(buffer)) != -1;) {
            hasText = true;
            for (int i = 0; i < count; i++) {
                char ch = buffer[i];
                if (Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t') {
                    return false;
                }
            }
        }
        return hasText;
    }

    private boolean isJson(Reader reader) {
        try (var parser = objectMapper.createParser(reader)) {
            if (parser.nextToken() == null) {
                return false;
            }
            parser.skipChildren();
            return parser.nextToken() == null;
        }
    }

    private boolean isXml(Reader reader) throws XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        var parser = factory.createXMLStreamReader(reader);
        try {
            boolean rootSeen = false;
            while (parser.hasNext()) {
                int event = parser.next();
                if (event == XMLStreamConstants.DTD) {
                    return false;
                }
                if (!rootSeen && event == XMLStreamConstants.START_ELEMENT) {
                    String root = parser.getLocalName();
                    if (root.equalsIgnoreCase("svg") || root.equalsIgnoreCase("html")) {
                        return false;
                    }
                    rootSeen = true;
                }
            }
            return rootSeen;
        } finally {
            parser.close();
        }
    }

    private boolean isZip(MultipartFile file, String header) throws IOException {
        // ZipFile needs a seekable file to read the central directory.
        var temporary = Files.createTempFile("bugtracker-zip-", ".tmp");
        try {
            try (var input = file.getInputStream(); var output = Files.newOutputStream(temporary)) {
                input.transferTo(output);
            }
            try (var zip = new ZipFile(temporary.toFile())) {
                return zip.size() == 0 ? header.startsWith("PK\u0005\u0006") : header.startsWith("PK\u0003\u0004");
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private boolean isMp4(ByteBuffer data, String header) {
        // shortcut: inspect the leading boxes only, extend the scan if valid upload samples require it.
        for (int start = 0; start + 8 <= data.limit();) {
            int size = data.getInt(start);
            if (size < 8 || size > data.limit() - start) {
                return false;
            }
            if (header.startsWith("ftyp", start + 4)) {
                if (size < 16 || size % 4 != 0) {
                    return false;
                }
                if (MP4_BRANDS.contains(header.substring(start + 8, start + 12))) {
                    return true;
                }
                for (int brand = start + 16; brand < start + size; brand += 4) {
                    if (MP4_BRANDS.contains(header.substring(brand, brand + 4))) {
                        return true;
                    }
                }
                return false;
            }
            start += size;
        }
        return false;
    }

    private boolean isWebm(ByteBuffer data) {
        if (data.remaining() < 5 || data.getInt() != 0x1a45dfa3) {
            return false;
        }
        long length = readEbmlInteger(data, false);
        if (length < 0 || length > data.remaining()) {
            return false;
        }
        data.limit(data.position() + (int) length);
        while (data.hasRemaining()) {
            long id = readEbmlInteger(data, true);
            long size = readEbmlInteger(data, false);
            if (id < 0 || size < 0 || size > data.remaining()) {
                return false;
            }
            if (id == 0x4282) {
                return size == 4 && data.getInt() == 0x7765626d;
            }
            data.position(data.position() + (int) size);
        }
        return false;
    }

    private long readEbmlInteger(ByteBuffer data, boolean keepMarker) {
        if (!data.hasRemaining()) {
            return -1;
        }
        int first = Byte.toUnsignedInt(data.get());
        if (first == 0) {
            return -1;
        }
        int extra = Integer.numberOfLeadingZeros(first) - 24;
        if (extra > data.remaining() || keepMarker && extra >= 4) {
            return -1;
        }
        int marker = 0x80 >>> extra;
        long value = keepMarker ? first : first & (marker - 1);
        for (int i = 0; i < extra; i++) {
            value = (value << 8) | Byte.toUnsignedInt(data.get());
        }
        return !keepMarker && value == (1L << (7 * (extra + 1))) - 1 ? -1 : value;
    }

    private IllegalArgumentException invalidContent(String extension) {
        return new IllegalArgumentException("Attachment content does not match the ." + extension + " format");
    }
}
