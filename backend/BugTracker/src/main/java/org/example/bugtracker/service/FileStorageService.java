package org.example.bugtracker.service;

import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

@Service
public class FileStorageService {

    private final Path storagePath;

    public FileStorageService(
            @Value("${app.storage.path:uploads}") String path
    ) {
        this.storagePath = Path.of(path)
                .toAbsolutePath()
                .normalize();

        try {
            Files.createDirectories(storagePath);
        } catch (IOException e) {
            throw new UncheckedIOException(
                    "Failed to initialize file storage", e
            );
        }
    }

    public UUID storeFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File is empty");
        }

        UUID fileRef = UUID.randomUUID();
        Path target = storagePath.resolve(fileRef.toString());

        boolean created = false;

        try (InputStream input = file.getInputStream()) {
            try (OutputStream output = Files.newOutputStream(
                    target,
                    StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE
            )) {
                created = true;
                input.transferTo(output);
            }

            return fileRef;

        } catch (IOException e) {
            if (created) {
                try {
                    Files.deleteIfExists(target);
                } catch (IOException cleanupException) {
                    e.addSuppressed(cleanupException);
                }
            }

            throw new UncheckedIOException(
                    "Failed to store file", e
            );
        }
    }

    public Resource retrieveFile(UUID fileRef) {
        Path path = storagePath.resolve(fileRef.toString());

        Resource resource = new FileSystemResource(path);

        if (!resource.exists()) {
            throw new EntityNotFoundException("File not found");
        }

        if (!resource.isReadable()) {
            throw new UncheckedIOException(
                    new IOException("File is not readable")
            );
        }

        return resource;
    }

    public void removeFile(UUID fileRef) {
        Path path = storagePath.resolve(fileRef.toString());

        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            throw new UncheckedIOException(
                    "Failed to remove file", e
            );
        }
    }
}