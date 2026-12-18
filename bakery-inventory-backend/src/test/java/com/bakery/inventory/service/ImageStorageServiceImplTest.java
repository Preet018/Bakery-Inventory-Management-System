package com.bakery.inventory.service;

import com.bakery.inventory.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ImageStorageServiceImplTest {

    @TempDir
    Path uploadDir;

    private static final byte[] PNG_BYTES = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 0};

    @Test
    void storeImage_shouldUseExtensionFromFileBytesNotFilename() throws Exception {
        ImageStorageServiceImpl service = new ImageStorageServiceImpl(uploadDir.toString());

        MockMultipartFile file = new MockMultipartFile("images", "photo.jpg", "image/jpeg", PNG_BYTES);

        String path = service.storeImage(file);

        assertTrue(path.endsWith(".png"));
        assertTrue(Files.exists(uploadDir.resolve(Path.of(path).getFileName())));
    }

    @Test
    void storeImage_shouldRejectNonImageDisguisedAsImage() throws Exception {
        ImageStorageServiceImpl service = new ImageStorageServiceImpl(uploadDir.toString());

        MockMultipartFile file = new MockMultipartFile(
                "images", "evil.png", "image/png", "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8));

        assertThrows(BadRequestException.class, () -> service.storeImage(file));

        try (var files = Files.list(uploadDir)) {
            assertEquals(0, files.count());
        }
    }
}
