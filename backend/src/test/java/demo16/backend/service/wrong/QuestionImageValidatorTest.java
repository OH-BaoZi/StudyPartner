package demo16.backend.service.wrong;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;

class QuestionImageValidatorTest {
    QuestionImageValidator validator = new QuestionImageValidator();
    @Test void acceptsDecodedPngAndJpeg() throws Exception {
        for (String format : new String[]{"png", "jpeg"}) {
            var output = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(320, 120, BufferedImage.TYPE_INT_RGB), format, output);
            byte[] bytes = output.toByteArray();
            assertArrayEquals(bytes, validator.validate(new MockMultipartFile("file", "question." + format, "image/" + format, bytes)));
        }
    }
    @Test void rejectsSpoofedMimeEmptyTruncatedAndOversizedFilesBeforeModelCall() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(new MockMultipartFile("file", "q.png", "image/png", "not an image".getBytes())));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(new MockMultipartFile("file", "q.png", "text/plain", new byte[]{1})));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(new MockMultipartFile("file", new byte[0])));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(new MockMultipartFile("file", "q.png", "image/png", new byte[5*1024*1024+1])));
        var output = new ByteArrayOutputStream(); ImageIO.write(new BufferedImage(64,64,BufferedImage.TYPE_INT_RGB), "png", output);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(new MockMultipartFile("file", "q.jpg", "image/jpeg", output.toByteArray())));
        assertThrows(IllegalArgumentException.class, () -> validator.validate(new MockMultipartFile("file", "q.png", "image/png", java.util.Arrays.copyOf(output.toByteArray(), 30))));
    }
}
