package demo16.backend.service.RAG;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.*;

/**
 * 嵌入向量服务
 * 调用外部 Embedding API 将文本转为向量
 */
@Slf4j
@Service
public class EmbeddingService {

    @Autowired
    @Qualifier("embeddingWebClient")
    private WebClient embeddingWebClient;

    @Value("${embedding.model:BAAI/bge-small-zh-v1.5}")
    private String embeddingModel;

    /**
     * Embedding 接口路径。
     *
     * <p>不同服务商的路径不同，因此做成可配：
     * <ul>
     *   <li>OpenAI 兼容（硅基流动等）：{@code /v1/embeddings}</li>
     *   <li>Ollama 原生：{@code /api/embed}</li>
     * </ul>
     * 响应解析同时兼容两种格式（OpenAI 的 {@code data[].embedding} 与
     * Ollama 的 {@code embeddings[][]}），因此换本地模型无需改代码。
     */
    @Value("${embedding.path:/v1/embeddings}")
    private String embeddingPath;

    /**
     * 向量维度。必须与 {@code VectorService.VECTOR_DIM} 保持一致。
     * 仅用于旧回退路径的向量长度，正常链路使用模型真实输出维度。
     */
    @Value("${embedding.dimension:512}")
    private int embeddingDimension;

    /**
     * 将文本转为向量
     * @param text 输入文本
     * @return 384维浮点向量
     */
    public List<Float> textToVector(String text) {
        if (text == null || text.trim().isEmpty()) {
            return getRandomVector(0);
        }
        try {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", embeddingModel);
            requestBody.put("input", text);

            log.debug("调用 Embedding API，模型：{}", embeddingModel);

            String response = embeddingWebClient.post()
                    .uri("/v1/embeddings")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(30))
                    .block();

            JSONObject jsonResponse = JSON.parseObject(response);
            JSONArray data = jsonResponse.getJSONArray("data");
            if (data != null && !data.isEmpty()) {
                JSONArray embedding = data.getJSONObject(0).getJSONArray("embedding");
                List<Float> vector = new ArrayList<>(embedding.size());
                for (int i = 0; i < embedding.size(); i++) {
                    vector.add(embedding.getFloat(i));
                }
                log.debug("Embedding 成功，向量维度：{}", vector.size());
                return vector;
            }
        } catch (Exception e) {
            log.warn("Embedding API 调用失败，回退到哈希向量：{}", e.getMessage());
        }
        // 回退：使用哈希种子确保相同文本生成相同向量
        return getRandomVector(text.hashCode());
    }

    /**
     * 探活：确认 Embedding API 真正可用。
     *
     * <p><b>为什么需要它</b>：{@link #textToVector} 与 {@link #batchTextToVector}
     * 在 API 失败时会**静默回退到哈希随机向量**。若在未配置 API Key 的情况下初始化向量库，
     * 索引里会灌满无意义的随机向量——检索仍能"返回结果"，但语义完全错误，
     * 属于**最危险的一类静默故障**。
     *
     * @return true 表示真实 embedding 可用
     */
    public boolean isAvailable() {
        try {
            embedStrict("健康检查");
            return true;
        } catch (Exception e) {
            log.warn("Embedding 不可用：{}", e.getMessage());
            return false;
        }
    }

    /**
     * 严格版单条向量化：**API 失败时抛异常，绝不回退到随机向量**。
     *
     * <p>用于向量库初始化与向量检索等依赖语义正确性的场景。
     * 宁可让调用方明确失败，也不能把随机向量写进索引。
     *
     * @throws EmbeddingUnavailableException Embedding 服务不可用
     */
    public List<Float> embedStrict(String text) {
        if (text == null || text.trim().isEmpty()) {
            throw new EmbeddingUnavailableException("待向量化文本为空");
        }
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", embeddingModel);
        requestBody.put("input", text);
        try {
            String response = embeddingWebClient.post()
                    .uri(embeddingPath)
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(30))
                    .block();

            List<Float> vector = extractFirstVector(response);
            if (vector == null || vector.isEmpty()) {
                throw new EmbeddingUnavailableException("Embedding 响应中没有向量数据");
            }
            return vector;
        } catch (EmbeddingUnavailableException e) {
            throw e;
        } catch (Exception e) {
            throw new EmbeddingUnavailableException("调用 Embedding 服务失败：" + e.getMessage(), e);
        }
    }

    /**
     * 严格版批量向量化：**API 失败时抛异常，绝不回退到随机向量**。
     *
     * @throws EmbeddingUnavailableException Embedding 服务不可用
     */
    public List<List<Float>> batchEmbedStrict(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> payload = new ArrayList<>(texts.size());
        for (String t : texts) {
            payload.add(t == null ? "" : t);
        }

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", embeddingModel);
        requestBody.put("input", payload);
        try {
            String response = embeddingWebClient.post()
                    .uri(embeddingPath)
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(60))
                    .block();

            List<List<Float>> vectors = extractVectors(response);
            if (vectors == null || vectors.isEmpty()) {
                throw new EmbeddingUnavailableException("批量 Embedding 响应中没有向量数据");
            }
            if (vectors.size() != texts.size()) {
                throw new EmbeddingUnavailableException(
                        "向量条数与输入不一致：期望 " + texts.size() + "，实际 " + vectors.size());
            }
            return vectors;
        } catch (EmbeddingUnavailableException e) {
            throw e;
        } catch (Exception e) {
            throw new EmbeddingUnavailableException("批量调用 Embedding 服务失败：" + e.getMessage(), e);
        }
    }

    /**
     * 批量提取向量，兼容两种响应结构：
     * <pre>
     * OpenAI / 硅基流动： { "data": [ { "embedding": [0.1, ...] }, ... ] }
     * Ollama 原生：      { "embeddings": [ [0.1, ...], ... ] }
     * </pre>
     * 向量顺序与输入顺序一致（Ollama 按输入顺序返回，OpenAI 按 index 排序）。
     */
    @SuppressWarnings("unchecked")
    List<List<Float>> extractVectors(String response) {
        JSONObject json;
        try {
            json = JSON.parseObject(response);
        } catch (Exception e) {
            // 返回体不是合法 JSON（如网关错误页）时不抛异常，交给调用方按"无向量"处理
            log.warn("Embedding 响应不是合法 JSON：{}", e.getMessage());
            return null;
        }
        if (json == null) {
            return null;
        }

        // 格式一：Ollama 原生 { "embeddings": [[...]] }
        JSONArray embeddings = json.getJSONArray("embeddings");
        if (embeddings != null && !embeddings.isEmpty()) {
            List<List<Float>> result = new ArrayList<>(embeddings.size());
            for (int i = 0; i < embeddings.size(); i++) {
                JSONArray row = embeddings.getJSONArray(i);
                if (row == null) {
                    continue;
                }
                List<Float> v = new ArrayList<>(row.size());
                for (int j = 0; j < row.size(); j++) {
                    v.add(row.getFloat(j));
                }
                result.add(v);
            }
            return result;
        }

        // 格式二：OpenAI 兼容 { "data": [ { "embedding": [...] } ] }
        JSONArray data = json.getJSONArray("data");
        if (data != null && !data.isEmpty()) {
            List<JSONObject> sorted = new ArrayList<>();
            for (int i = 0; i < data.size(); i++) {
                JSONObject o = data.getJSONObject(i);
                if (o != null) {
                    sorted.add(o);
                }
            }
            sorted.sort((a, b) -> Integer.compare(a.getIntValue("index"), b.getIntValue("index")));

            List<List<Float>> result = new ArrayList<>(sorted.size());
            for (JSONObject o : sorted) {
                JSONArray arr = o.getJSONArray("embedding");
                if (arr == null) {
                    continue;
                }
                List<Float> v = new ArrayList<>(arr.size());
                for (int j = 0; j < arr.size(); j++) {
                    v.add(arr.getFloat(j));
                }
                result.add(v);
            }
            return result;
        }

        return null;
    }

    /** 提取单条向量（复用批量解析，兼容两种响应格式） */
    private List<Float> extractFirstVector(String response) {
        List<List<Float>> vectors = extractVectors(response);
        if (vectors == null || vectors.isEmpty()) {
            return null;
        }
        return vectors.get(0);
    }

    /** Embedding 服务不可用。抛出它意味着"不能生成可信向量"，而非"重试即可"。 */
    public static class EmbeddingUnavailableException extends RuntimeException {
        public EmbeddingUnavailableException(String message) {
            super(message);
        }

        public EmbeddingUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * 批量将文本转为向量
     * @param texts 文本列表
     * @return 向量列表
     */
    public List<List<Float>> batchTextToVector(List<String> texts) {
        if (texts == null || texts.isEmpty()) return Collections.emptyList();

        // 过滤空文本
        List<String> validTexts = new ArrayList<>();
        for (String t : texts) {
            validTexts.add(t != null && !t.trim().isEmpty() ? t : "");
        }

        try {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", embeddingModel);
            requestBody.put("input", validTexts);

            log.debug("批量 Embedding，模型：{}，数量：{}", embeddingModel, validTexts.size());

            String response = embeddingWebClient.post()
                    .uri("/v1/embeddings")
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(60))
                    .block();

            JSONObject jsonResponse = JSON.parseObject(response);
            JSONArray data = jsonResponse.getJSONArray("data");
            if (data != null && !data.isEmpty()) {
                // 按 index 排序
                data.sort((a, b) -> Integer.compare(
                        ((JSONObject) a).getIntValue("index"),
                        ((JSONObject) b).getIntValue("index")));

                List<List<Float>> vectors = new ArrayList<>(data.size());
                for (int i = 0; i < data.size(); i++) {
                    JSONArray embedding = data.getJSONObject(i).getJSONArray("embedding");
                    List<Float> vector = new ArrayList<>(embedding.size());
                    for (int j = 0; j < embedding.size(); j++) {
                        vector.add(embedding.getFloat(j));
                    }
                    vectors.add(vector);
                }
                log.debug("批量 Embedding 成功，返回 {} 条向量", vectors.size());
                return vectors;
            }
        } catch (Exception e) {
            log.warn("批量 Embedding API 调用失败，回退到哈希向量：{}", e.getMessage());
        }
        // 回退
        List<List<Float>> fallback = new ArrayList<>(validTexts.size());
        for (String t : validTexts) {
            fallback.add(getRandomVector(t.hashCode()));
        }
        return fallback;
    }

    /**
     * 基于哈希种子生成确定性随机向量（回退方案）。
     *
     * <p><b>注意</b>：该向量**没有任何语义**，仅供不依赖语义正确性的旧链路兜底。
     * 向量库初始化与向量检索必须走 {@link #embedStrict} / {@link #batchEmbedStrict}，
     * 否则会把随机向量写进索引，造成"检索能返回结果但语义全错"的静默故障。
     *
     * <p>维度取 {@code embedding.dimension}，必须与 {@code VectorService.VECTOR_DIM} 一致。
     */
    private List<Float> getRandomVector(int seed) {
        int dim = embeddingDimension > 0 ? embeddingDimension : 512;
        List<Float> vector = new ArrayList<>(dim);
        Random random = new Random(seed);
        for (int i = 0; i < dim; i++) {
            vector.add(random.nextFloat());
        }
        return vector;
    }
}