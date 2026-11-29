package com.whatsapp.service;

import com.whatsapp.exception.BadRequestException;
import com.whatsapp.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;

/**
 * Stores uploaded media files on the local filesystem with path-traversal and MIME-type checks.
 */
@Service
public class LocalStorageService implements StorageService {

    private static final Set<String> ALLOWED_EXACT_CONTENT_TYPES = Set.of(
            "application/pdf",
            "text/plain",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    );

    private final Path rootLocation;

    public LocalStorageService(@Value("${app.media.upload-dir:uploads}") String uploadDir) {
        this.rootLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.rootLocation);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize media upload directory", ex);
        }
    }

    @Override
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded file cannot be empty");
        }

        String contentType = file.getContentType();
        if (!isAllowedContentType(contentType)) {
            throw new BadRequestException("Unsupported file type: " + contentType);
        }

        String originalFilename = StringUtils.cleanPath(
                file.getOriginalFilename() != null ? file.getOriginalFilename() : "file");
        String extension = extractSafeExtension(originalFilename);
        String storedFilename = UUID.randomUUID() + extension;

        Path destinationFile = rootLocation.resolve(storedFilename).normalize();
        if (!destinationFile.startsWith(rootLocation)) {
            throw new BadRequestException("Invalid file path");
        }

        try (InputStream inputStream = file.getInputStream()) {
            Files.copy(inputStream, destinationFile, StandardCopyOption.REPLACE_EXISTING);
            return storedFilename;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store uploaded file", ex);
        }
    }

    @Override
    public Resource loadAsResource(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new ResourceNotFoundException("Media file not found");
        }

        Path file = rootLocation.resolve(filename).normalize();
        if (!file.startsWith(rootLocation)) {
            throw new BadRequestException("Invalid media file path");
        }

        try {
            Resource resource = new UrlResource(file.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }
            throw new ResourceNotFoundException("Media file not found: " + filename);
        } catch (MalformedURLException ex) {
            throw new ResourceNotFoundException("Media file not found: " + filename);
        }
    }

    private boolean isAllowedContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return false;
        }
        return contentType.startsWith("image/")
                || contentType.startsWith("video/")
                || contentType.startsWith("audio/")
                || ALLOWED_EXACT_CONTENT_TYPES.contains(contentType);
    }

    private String extractSafeExtension(String filename) {
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == filename.length() - 1) {
            return "";
        }
        String ext = filename.substring(dotIndex).toLowerCase();
        return ext.matches("^\\.[a-z0-9]{1,10}$") ? ext : "";
    }
}
