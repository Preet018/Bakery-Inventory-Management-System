package com.bakery.inventory.service;

import com.bakery.inventory.exception.BadRequestException;
import com.bakery.inventory.exception.StorageException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.UUID;

@Service
public class ImageStorageServiceImpl implements ImageStorageService {
    private final Path uploadDirectory;

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024;

    public ImageStorageServiceImpl(@Value("${app.upload.dir:uploads/images/products}") String uploadDir) throws IOException {
        this.uploadDirectory = Paths.get(uploadDir).toAbsolutePath().normalize();

        Files.createDirectories(this.uploadDirectory);
    }

    @Override
    public String storeImage(MultipartFile file) throws IOException {
        validateImage(file);

        String extension = detectExtension(file);

        String generatedFilename = UUID.randomUUID() + extension;

        Path destination = uploadDirectory.resolve(generatedFilename).normalize();

        if (!destination.startsWith(uploadDirectory)) {
            throw new StorageException(
                    "Invalid image file path"
            );
        }

        Files.copy(file.getInputStream(), destination);

        return "/images/products/" + generatedFilename;
    }

    @Override
    public void deleteImage(String imagePath) throws IOException {
        if (imagePath == null || imagePath.isBlank()) {
            return;
        }

        String filename = Paths.get(imagePath).getFileName().toString();

        Path filePath = uploadDirectory.resolve(filename).normalize();

        if (!filePath.startsWith(uploadDirectory)) {
            throw new StorageException(
                    "Invalid image file path"
            );
        }

        Files.deleteIfExists(filePath);
    }

    private void validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException(
                    "Image file cannot be empty"
            );
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BadRequestException(
                    "Image file size cannot exceed 5 MB"
            );
        }

    }

    // The client's filename and Content-Type can lie, so the extension comes from the file's own signature bytes.
    private String detectExtension(MultipartFile file) throws IOException {
        byte[] header;

        try (InputStream inputStream = file.getInputStream()) {
            header = inputStream.readNBytes(12);
        }

        if (header.length >= 3
                && (header[0] & 0xFF) == 0xFF
                && (header[1] & 0xFF) == 0xD8
                && (header[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }

        if (header.length >= 8 && Arrays.equals(Arrays.copyOf(header, 8), PNG_SIGNATURE)) {
            return ".png";
        }

        if (header.length == 12
                && new String(header, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                && new String(header, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) {
            return ".webp";
        }

        throw new BadRequestException(
                "Only JPEG, PNG and WebP images are allowed"
        );
    }
}