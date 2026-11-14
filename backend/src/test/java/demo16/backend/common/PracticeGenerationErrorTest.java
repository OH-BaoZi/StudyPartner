package demo16.backend.common;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PracticeGenerationErrorTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new GenerationProbe())
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void generationFailureReturnsARetryableJsonResponseWithoutQuestions() throws Exception {
        mvc.perform(post("/api/learning/start"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(503))
                .andExpect(jsonPath("$.message").value("题目生成暂未通过校验，请重新生成"))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @RestController
    static class GenerationProbe {
        @PostMapping("/api/learning/start")
        void start() {
            throw new PracticeGenerationException("题目生成暂未通过校验，请重新生成");
        }
    }
}
