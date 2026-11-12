package demo16.backend.service.RAG;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * EmbeddingService 响应解析测试。
 *
 * <p>支持本地 Ollama 后，Embedding 响应有两种结构。这里锁定解析契约：
 * <ul>
 *   <li>OpenAI / 硅基流动：{@code {"data":[{"embedding":[...]}]}}</li>
 *   <li>Ollama 原生：{@code {"embeddings":[[...]]}}</li>
 * </ul>
 * 解析错会导致向量维度错乱或静默返回空——是必须测死的路径。
 */
class EmbeddingServiceTest {

    private final EmbeddingService service = new EmbeddingService();

    @Test
    @DisplayName("解析 OpenAI 兼容格式 data[].embedding")
    void parsesOpenAiFormat() {
        String json = """
                {"data":[
                  {"index":0,"embedding":[0.1,0.2,0.3]},
                  {"index":1,"embedding":[0.4,0.5,0.6]}
                ]}
                """;

        List<List<Float>> vectors = service.extractVectors(json);

        assertEquals(2, vectors.size());
        assertEquals(List.of(0.1f, 0.2f, 0.3f), vectors.get(0));
        assertEquals(List.of(0.4f, 0.5f, 0.6f), vectors.get(1));
    }

    @Test
    @DisplayName("OpenAI 格式按 index 排序，不依赖返回顺序")
    void sortsOpenAiFormatByIndex() {
        // 故意打乱顺序：index=1 在前
        String json = """
                {"data":[
                  {"index":1,"embedding":[9.0,9.0]},
                  {"index":0,"embedding":[1.0,1.0]}
                ]}
                """;

        List<List<Float>> vectors = service.extractVectors(json);

        assertEquals(List.of(1.0f, 1.0f), vectors.get(0), "index=0 应排在最前");
        assertEquals(List.of(9.0f, 9.0f), vectors.get(1));
    }

    @Test
    @DisplayName("解析 Ollama 原生格式 embeddings[][]")
    void parsesOllamaFormat() {
        String json = """
                {"model":"qllama/bge-small-zh-v1.5","embeddings":[[0.1,0.2,0.3],[0.4,0.5,0.6]]}
                """;

        List<List<Float>> vectors = service.extractVectors(json);

        assertEquals(2, vectors.size());
        assertEquals(List.of(0.1f, 0.2f, 0.3f), vectors.get(0));
        assertEquals(List.of(0.4f, 0.5f, 0.6f), vectors.get(1));
    }

    @Test
    @DisplayName("Ollama 单条输入也返回二维数组，解析后为 1 条")
    void parsesOllamaSingleInput() {
        // Ollama 的 /api/embed 即使 input 是字符串，也返回 [[...]]
        String json = """
                {"embeddings":[[0.5,0.6,0.7,0.8]]}
                """;

        List<List<Float>> vectors = service.extractVectors(json);

        assertEquals(1, vectors.size());
        assertEquals(4, vectors.get(0).size());
    }

    @Test
    @DisplayName("两种格式都不匹配时返回 null，不抛异常")
    void returnsNullForUnknownFormat() {
        assertNull(service.extractVectors("{}"));
        assertNull(service.extractVectors("{\"data\":[]}"));
        assertNull(service.extractVectors("{\"embeddings\":[]}"));
        assertNull(service.extractVectors("{\"error\":\"Unauthorized\"}"));
    }

    @Test
    @DisplayName("非法 JSON 不抛异常")
    void handlesMalformedJson() {
        assertNull(service.extractVectors("not-json{{{"));
        assertNull(service.extractVectors(null));
        assertNull(service.extractVectors(""));
    }

    @Test
    @DisplayName("向量维度保持原样，供上层校验与 VECTOR_DIM 是否一致")
    void preservesVectorDimension() {
        String json = """
                {"embeddings":[[1.0,2.0]]}
                """;
        assertEquals(2, service.extractVectors(json).get(0).size());

        // 384 维（bge-small-zh-v1.5 的实际维度）应被原样保留
        StringBuilder sb = new StringBuilder("{\"embeddings\":[[");
        for (int i = 0; i < 384; i++) {
            if (i > 0) sb.append(',');
            sb.append("0.01");
        }
        sb.append("]]}");
        assertTrue(service.extractVectors(sb.toString()).get(0).size() == 384);
    }

    private EmbeddingService connected(String body, int dimension) {
        EmbeddingService target = new EmbeddingService();
        var client = org.springframework.web.reactive.function.client.WebClient.builder()
                .exchangeFunction(request -> reactor.core.publisher.Mono.just(
                        org.springframework.web.reactive.function.client.ClientResponse
                                .create(org.springframework.http.HttpStatus.OK)
                                .header("Content-Type", "application/json").body(body).build())).build();
        org.springframework.test.util.ReflectionTestUtils.setField(target, "embeddingWebClient", client);
        org.springframework.test.util.ReflectionTestUtils.setField(target, "embeddingPath", "/api/embed");
        org.springframework.test.util.ReflectionTestUtils.setField(target, "embeddingModel", "test");
        org.springframework.test.util.ReflectionTestUtils.setField(target, "embeddingDimension", dimension);
        return target;
    }

    @Test
    void rejectsDimensionMismatchAndZeroVectorWithoutFallback() {
        for (String body : List.of("{\"embeddings\":[[1,2,3]]}", "{\"embeddings\":[[0,0]]}")) {
            EmbeddingService target = connected(body, 2);
            assertThrows(EmbeddingService.EmbeddingUnavailableException.class, () -> target.textToVector("grammar"));
        }
        assertEquals(List.of(1f, 2f), connected("{\"embeddings\":[[1,2]]}", 2).embedStrict("grammar"));
    }

    @Test
    @DisplayName("512 维模型需要显式配置，维度不符时单条和批量均给出诊断信息")
    void reportsConfiguredAndActualDimensionsForSingleAndBatchEmbeddings() {
        String body = "{\"embeddings\":[" + java.util.Collections.nCopies(512, 0.01f) + "]}";
        EmbeddingService target = connected(body, 384);
        org.springframework.test.util.ReflectionTestUtils.setField(
                target, "embeddingModel", "qllama/bge-small-zh-v1.5");

        var singleFailure = assertThrows(EmbeddingService.EmbeddingUnavailableException.class,
                () -> target.embedStrict("grammar"));
        var batchFailure = assertThrows(EmbeddingService.EmbeddingUnavailableException.class,
                () -> target.batchEmbedStrict(List.of("grammar")));
        assertEquals(singleFailure.getMessage(), batchFailure.getMessage());
        assertAll(
                () -> assertTrue(singleFailure.getMessage().contains("qllama/bge-small-zh-v1.5")),
                () -> assertTrue(singleFailure.getMessage().contains("embedding.dimension=384")),
                () -> assertTrue(singleFailure.getMessage().contains("实际=512")),
                () -> assertTrue(singleFailure.getMessage().contains("EMBEDDING_DIMENSION")));

        EmbeddingService configured = connected(body, 512);
        assertEquals(512, configured.embedStrict("grammar").size());
        assertEquals(512, configured.batchEmbedStrict(List.of("grammar")).get(0).size());
    }

    @Test
    void rejectsMissingVectorsAndBatchCountMismatch() {
        EmbeddingService target = connected("{\"embeddings\":[[1,2]]}", 2);
        assertThrows(EmbeddingService.EmbeddingUnavailableException.class,
                () -> target.batchTextToVector(List.of("a", "b")));
        assertThrows(EmbeddingService.EmbeddingUnavailableException.class,
                () -> connected("{\"error\":\"unavailable\"}", 2).textToVector("grammar"));
    }
}
