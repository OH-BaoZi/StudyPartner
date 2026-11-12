package demo16.backend.service.student;

import demo16.backend.common.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class AvatarStorageServiceTest {
    @TempDir Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"png", "jpeg"})
    void storesRealImagesAsSquarePngAndIgnoresClientFileName(String format) throws Exception {
        AvatarStorageService storage = new AvatarStorageService(directory.toString());
        String url = storage.store(image(format));
        assertTrue(url.matches("/api/student/avatars/[0-9a-f]{32}\\.png"));
        BufferedImage saved;
        try (var input = storage.load(fileName(url)).getInputStream()) {
            saved = ImageIO.read(input);
        }
        assertEquals(256, saved.getWidth());
        assertEquals(256, saved.getHeight());
        Color center = new Color(saved.getRGB(128, 128));
        assertTrue(center.getGreen() > 200 && center.getRed() < 30 && center.getBlue() < 30);
        try (var files = Files.list(directory)) { assertEquals(1, files.count()); }
    }

    @Test
    void rejectsFakeUnsupportedMismatchedEmptyAndOversizedFilesWithoutSaving() throws Exception {
        AvatarStorageService storage = new AvatarStorageService(directory.toString());
        assertThrows(IllegalArgumentException.class, () -> storage.store(null));
        assertThrows(IllegalArgumentException.class, () -> storage.store(new MockMultipartFile("file", new byte[0])));
        assertThrows(IllegalArgumentException.class, () -> storage.store(new MockMultipartFile("file", "fake.png", "image/png", "not an image".getBytes())));
        assertThrows(IllegalArgumentException.class, () -> storage.store(new MockMultipartFile("file", "script.svg", "image/svg+xml", "<svg/>".getBytes())));
        assertThrows(IllegalArgumentException.class, () -> storage.store(new MockMultipartFile("file", "fake.png", "image/png", image("jpeg").getBytes())));
        assertThrows(IllegalArgumentException.class, () -> storage.store(new MockMultipartFile("file", "large.png", "image/png", new byte[5 * 1024 * 1024 + 1])));
        try (var files = Files.list(directory)) { assertEquals(0, files.count()); }
    }

    @Test
    void rejectsExcessivePixelCountBeforeDecoding() throws Exception {
        byte[] png = image("png").getBytes();
        // 修改 PNG IHDR 宽高（无需分配巨图），尺寸检查应先于完整解码。
        java.nio.ByteBuffer.wrap(png, 16, 8).putInt(100_000).putInt(100_000);
        var crc = new java.util.zip.CRC32();
        crc.update(png, 12, 17);
        java.nio.ByteBuffer.wrap(png, 29, 4).putInt((int) crc.getValue());
        var storage = new AvatarStorageService(directory.toString());
        var error = assertThrows(IllegalArgumentException.class,
                () -> storage.store(new MockMultipartFile("file", "large.png", "image/png", png)));
        assertTrue(error.getMessage().contains("1600万像素"));
    }

    @Test
    void readingAndCleanupCannotEscapeAvatarDirectory() throws Exception {
        AvatarStorageService storage = new AvatarStorageService(directory.toString());
        Path unrelated = directory.resolve("keep.txt");
        Files.writeString(unrelated, "keep");
        assertThrows(ResourceNotFoundException.class, () -> storage.load("../keep.txt"));
        assertThrows(ResourceNotFoundException.class, () -> storage.load("0".repeat(32) + ".png"));
        storage.delete(AvatarStorageService.URL_PREFIX + "../keep.txt");
        storage.delete("https://example.test/keep.txt");
        assertTrue(Files.exists(unrelated));
        String url = storage.store(image("png"));
        storage.delete(url);
        storage.delete(url);
        assertThrows(ResourceNotFoundException.class, () -> storage.load(fileName(url)));
    }

    static String fileName(String url) { return url.substring(AvatarStorageService.URL_PREFIX.length()); }

    static MockMultipartFile image(String format) throws Exception {
        var image = new BufferedImage(96, 32, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.RED); graphics.fillRect(0, 0, 32, 32);
        graphics.setColor(Color.GREEN); graphics.fillRect(32, 0, 32, 32);
        graphics.setColor(Color.BLUE); graphics.fillRect(64, 0, 32, 32);
        graphics.dispose();
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, format, output);
        return new MockMultipartFile("file", "../../untrusted." + format, "image/" + format, output.toByteArray());
    }
}
