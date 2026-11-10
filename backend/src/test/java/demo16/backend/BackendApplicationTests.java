package demo16.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"jwt.secret=unit-test-only-32-byte-secret-value", "vector.local.auto-build=false"})
class BackendApplicationTests {

    @Test
    void contextLoads() {
    }

}
