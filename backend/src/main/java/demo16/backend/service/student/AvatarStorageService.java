package demo16.backend.service.student;

import demo16.backend.common.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.UUID;

/** 头像只保存经过解码、裁切和重新编码的 PNG，不使用客户端文件名。 */
@Slf4j
@Service
public class AvatarStorageService {
    public static final String URL_PREFIX = "/api/student/avatars/";
    private static final String FILE_NAME_PATTERN = "[0-9a-f]{32}\\.png";
    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024;
    private static final int AVATAR_SIZE = 256;
    private final Path directory;

    public AvatarStorageService(@Value("${app.avatar.storage-dir:./uploads/avatars}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    public String store(MultipartFile file) {
        BufferedImage original = readImage(file);
        BufferedImage avatar = new BufferedImage(AVATAR_SIZE, AVATAR_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = avatar.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            int side = Math.min(original.getWidth(), original.getHeight());
            int x = (original.getWidth() - side) / 2;
            int y = (original.getHeight() - side) / 2;
            graphics.drawImage(original, 0, 0, AVATAR_SIZE, AVATAR_SIZE, x, y, x + side, y + side, null);
        } finally {
            graphics.dispose();
            original.flush();
        }

        String fileName = UUID.randomUUID().toString().replace("-", "") + ".png";
        Path target = directory.resolve(fileName);
        try (var output = new ByteArrayOutputStream()) {
            if (!ImageIO.write(avatar, "png", output)) throw new IOException("PNG encoder unavailable");
            Files.createDirectories(directory);
            Files.write(target, output.toByteArray(), StandardOpenOption.CREATE_NEW);
            return URL_PREFIX + fileName;
        } catch (IOException e) {
            delete(URL_PREFIX + fileName);
            throw new IllegalStateException("头像保存失败", e);
        } finally {
            avatar.flush();
        }
    }

    private BufferedImage readImage(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("请选择头像图片");
        if (file.getSize() > MAX_FILE_SIZE) throw new IllegalArgumentException("头像图片不能超过5MB");
        String mime = file.getContentType();
        if (mime == null || !Set.of("image/jpeg", "image/png").contains(mime)) {
            throw new IllegalArgumentException("头像仅支持 JPG 或 PNG 图片");
        }
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(file.getBytes()))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("文件内容不是有效图片");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                String expected = mime.equals("image/png") ? "png" : "JPEG";
                if (!expected.equalsIgnoreCase(reader.getFormatName())) {
                    throw new IllegalArgumentException("文件内容与声明的图片格式不一致");
                }
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 16 || height < 16 || (long) width * height > 16_000_000) {
                    throw new IllegalArgumentException("图片尺寸无效或超过1600万像素，请裁剪后上传");
                }
                BufferedImage image = reader.read(0);
                if (image == null) throw new IllegalArgumentException("图片内容损坏");
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (IOException e) {
            throw new IllegalArgumentException("无法读取图片，请使用有效的 JPG 或 PNG 文件");
        }
    }

    public Resource load(String fileName) {
        if (fileName == null || !fileName.matches(FILE_NAME_PATTERN)) {
            throw new ResourceNotFoundException("头像不存在");
        }
        Path target = directory.resolve(fileName);
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new ResourceNotFoundException("头像不存在");
        }
        return new FileSystemResource(target);
    }

    /** 仅清理本服务生成的文件；清理失败不把已经提交的修改报告为失败。 */
    public void delete(String url) {
        if (url == null || !url.startsWith(URL_PREFIX)) return;
        String fileName = url.substring(URL_PREFIX.length());
        if (!fileName.matches(FILE_NAME_PATTERN)) return;
        try {
            Files.deleteIfExists(directory.resolve(fileName));
        } catch (IOException e) {
            log.warn("清理头像文件失败: {}", fileName, e);
        }
    }
}
