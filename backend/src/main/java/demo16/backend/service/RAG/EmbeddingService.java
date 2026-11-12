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
     * 向量维度。必须与所用模型的实际输出及向量索引维度保持一致。
     * 真实响应必须与配置维度一致；不接受伪造向量或静默截断。
     */
    @Value("${embedding.dimension:384}")
    private int embeddingDimension;

    /**
     * 将文本转为向量
     * @param text 输入文本
     * @return 与配置维度一致的真实浮点向量
     */
    public List<Float> textToVector(String text) {
        return embedStrict(text);
    }

    /** 探活只使用真实 Embedding。 */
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
            validateVector(vector);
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
            for (List<Float> vector : vectors) validateVector(vector);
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
        return batchEmbedStrict(texts);
    }

    private void validateVector(List<Float> vector) {
        if (vector.size() != embeddingDimension) {
            throw new EmbeddingUnavailableException(
                    "Embedding 维度与配置不一致：模型=" + embeddingModel
                            + "，配置 embedding.dimension=" + embeddingDimension
                            + "，实际=" + vector.size()
                            + "；请将 EMBEDDING_DIMENSION 设为模型实际维度，并核对向量索引维度");
        }
        double norm = 0;
        for (Float value : vector) {
            if (value == null || !Float.isFinite(value)) {
                throw new EmbeddingUnavailableException("Embedding 包含无效数值");
            }
            norm += (double) value * value;
        }
        if (norm < 1e-16) throw new EmbeddingUnavailableException("Embedding 为零向量");
    }
}
