package demo16.backend.service.wrong;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import java.io.ByteArrayInputStream;
import java.util.Set;

@Component
public class QuestionImageValidator {
    public byte[] validate(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("请上传错题图片");
        if (file.getSize() > 5 * 1024 * 1024) throw new IllegalArgumentException("图片不能超过5MB");
        String mime = file.getContentType();
        if (mime == null || !Set.of("image/jpeg", "image/png").contains(mime))
            throw new IllegalArgumentException("仅支持 JPEG 或 PNG 图片");
        try {
            byte[] bytes = file.getBytes();
            try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) throw new IllegalArgumentException("文件内容不是有效图片");
                ImageReader reader = readers.next();
                try {
                    reader.setInput(input);
                    String expected = mime.equals("image/png") ? "png" : "JPEG";
                    if (!expected.equalsIgnoreCase(reader.getFormatName())) throw new IllegalArgumentException("文件内容与声明的图片格式不一致");
                    int width = reader.getWidth(0), height = reader.getHeight(0);
                    if (width < 16 || height < 16 || (long) width * height > 16_000_000)
                        throw new IllegalArgumentException("图片尺寸无效或超过1600万像素，请裁剪后上传");
                    if (reader.read(0) == null) throw new IllegalArgumentException("图片内容损坏");
                } finally { reader.dispose(); }
            }
            return bytes;
        } catch (IllegalArgumentException e) { throw e; }
        catch (Exception e) { throw new IllegalArgumentException("无法读取图片，请使用有效的 JPEG 或 PNG 文件"); }
    }
}
