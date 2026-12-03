package demo16.backend.service.RAG;

import demo16.backend.entity.LearningMaterial;
import demo16.backend.mapper.LearningMaterialMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * 纯 Java 本地向量库：**零外部依赖**，不需要 Docker / Milvus。
 *
 * <p>实现方式是内存暴力余弦相似度检索。对本项目的规模（数百至一千条资料，
 * 512 维）单次检索耗时在毫秒级，且数据常驻内存，无网络往返，实际比 Milvus 更快。
 *
 * <p>向量在应用启动完成后从 MySQL 拉取资料文本、调用 Embedding 服务生成，
 * 并缓存在内存中。若 Embedding 服务不可用，则保持空索引并回退到关键词检索。
 *
 * <p><b>与 Milvus 的分工</b>：
 * <pre>
 *   vector.store=local  → 本类（默认，适合开发与中小规模）
 *   vector.store=milvus → VectorService（需 Docker，适合大规模）
 * </pre>
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "vector.store", havingValue = "local", matchIfMissing = true)
public class LocalVectorStore implements VectorStore {

    /** materialId → 归一化后的向量。归一化后余弦相似度退化为点积，省去开方 */
    private volatile Map<Long, float[]> index = Map.of();

    private final EmbeddingService embeddingService;
    private final LearningMaterialMapper materialMapper;

    /** 启动时最多索引多少条资料，避免把整个题库都灌进内存 */
    @Value("${vector.local.max-materials:10000}")
    private int maxMaterials;

    @Value("${vector.local.embedding-batch-size:24}")
    private int embeddingBatchSize;

    /** 是否在启动时自动构建索引 */
    @Value("${vector.local.auto-build:true}")
    private boolean autoBuild;

    @Value("${rag.vector-min-score:0.35}")
    private double vectorMinScore;

    private final AtomicBoolean building = new AtomicBoolean(false);

    public LocalVectorStore(EmbeddingService embeddingService,
                            LearningMaterialMapper materialMapper) {
        this.embeddingService = embeddingService;
        this.materialMapper = materialMapper;
    }

    @Override
    public String implementationName() {
        return "local-in-memory";
    }

    /**
     * 应用启动完成后构建索引。
     *
     * <p>放在 ApplicationReadyEvent 而不是 CommandLineRunner：
     * 避免阻塞应用启动；索引构建失败不影响服务可用性（自动回退关键词检索）。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void buildIndexOnStartup() {
        if (!autoBuild) {
            log.info("本地向量库：auto-build=false，跳过启动构建");
            return;
        }
        if (!embeddingService.isAvailable()) {
            log.warn("本地向量库：Embedding 服务不可用，跳过索引构建。"
                    + "RAG 将继续使用关键词检索。请检查 embedding.* 配置。");
            return;
        }
        try {
            rebuild();
        } catch (Exception e) {
            log.error("本地向量库构建失败，RAG 将回退关键词检索：{}", e.getMessage(), e);
        }
    }

    /** 从数据库重新构建索引（可手动触发，用于资料更新后刷新） */
    public synchronized int rebuild() {
        if (!building.compareAndSet(false, true)) {
            log.warn("本地向量库正在构建中，跳过本次请求");
            return size();
        }
        try {
            List<LearningMaterial> materials = materialMapper.selectPublishedTop(maxMaterials);
            if (materials == null || materials.isEmpty()) {
                index = Map.of();
                log.warn("本地向量库：没有可索引的学习资料");
                return 0;
            }

            List<Long> ids = materials.stream()
                    .map(LearningMaterial::getId)
                    .collect(Collectors.toList());
            List<String> texts = materials.stream()
                    .map(m -> m.getTitle() + " "
                            + (m.getContent() != null ? m.getContent() : "") + " "
                            + (m.getTopic() != null ? m.getTopic() : ""))
                    .collect(Collectors.toList());

            log.info("本地向量库：开始向量化 {} 条学习资料…", texts.size());
            long start = System.currentTimeMillis();
            int batchSize = Math.max(1, embeddingBatchSize);
            Map<Long, float[]> next = new java.util.HashMap<>();
            for (int startIndex = 0; startIndex < texts.size(); startIndex += batchSize) {
                int endIndex = Math.min(startIndex + batchSize, texts.size());
                List<List<Float>> vectors = embeddingService.batchEmbedStrict(
                        texts.subList(startIndex, endIndex));
                next = validatedEntries(ids.subList(startIndex, endIndex), vectors, next);
            }
            index = Map.copyOf(next);
            int written = next.size();
            long cost = System.currentTimeMillis() - start;
            log.info("本地向量库构建完成：{} 条向量，耗时 {} ms（{}）",
                    written, cost, implementationName());
            return written;
        } catch (EmbeddingService.EmbeddingUnavailableException e) {
            log.error("本地向量库：Embedding 不可用，已中止（不会写入随机向量）：{}", e.getMessage());
            return size();
        } finally {
            building.set(false);
        }
    }

    @Override
    public synchronized int upsert(List<Long> materialIds, List<List<Float>> vectors) {
        Map<Long, float[]> next = validatedEntries(materialIds, vectors, index);
        index = Map.copyOf(next);
        return materialIds.size();
    }

    private Map<Long, float[]> validatedEntries(List<Long> ids, List<List<Float>> vectors,
                                                 Map<Long, float[]> existing) {
        if (ids == null || vectors == null || ids.size() != vectors.size()) {
            throw new IllegalArgumentException("向量与资料条数不一致");
        }
        Map<Long, float[]> next = new java.util.HashMap<>(existing);
        int dimension = next.isEmpty() ? -1 : next.values().iterator().next().length;
        for (int i = 0; i < ids.size(); i++) {
            if (ids.get(i) == null) throw new IllegalArgumentException("资料 ID 为空");
            float[] value = normalize(vectors.get(i));
            if (dimension < 0) dimension = value.length;
            if (dimension != value.length) throw new IllegalArgumentException("向量维度不一致");
            next.put(ids.get(i), value);
        }
        return next;
    }

    @Override
    public List<Long> search(List<Float> queryVector, int topK) {
        if (queryVector == null || queryVector.isEmpty() || index.isEmpty()) {
            return List.of();
        }
        if (topK <= 0) {
            return List.of();
        }

        float[] query = normalize(queryVector);

        Map<Long, float[]> snapshot = index;
        if (!snapshot.isEmpty() && query.length != snapshot.values().iterator().next().length) {
            throw new IllegalArgumentException("查询向量与索引维度不一致");
        }
        // 暴力检索：对全部向量计算余弦相似度
        // 归一化后点积即余弦相似度，无需开方
        return snapshot.entrySet().stream()
                .map(e -> Map.entry(e.getKey(), dot(query, e.getValue())))
                .filter(entry -> entry.getValue() >= vectorMinScore)
                .sorted((a, b) -> Float.compare(b.getValue(), a.getValue()))
                .limit(topK)
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    @Override
    public int size() {
        return index.size();
    }

    @Override
    public synchronized void clear() {
        index = Map.of();
    }

    /** 校验有限数值和非零范数，再进行 L2 归一化。 */
    private float[] normalize(List<Float> v) {
        if (v == null || v.isEmpty()) throw new IllegalArgumentException("向量为空");
        float[] arr = new float[v.size()];
        double sum = 0.0;
        for (int i = 0; i < v.size(); i++) {
            if (v.get(i) == null || !Float.isFinite(v.get(i))) throw new IllegalArgumentException("向量数值无效");
            float f = v.get(i);
            arr[i] = f;
            sum += (double) f * f;
        }
        double norm = Math.sqrt(sum);
        if (norm <= 1e-8) throw new IllegalArgumentException("不接受零向量");
        if (norm > 1e-8) {
            for (int i = 0; i < arr.length; i++) {
                arr[i] = (float) (arr[i] / norm);
            }
        }
        return arr;
    }

    /** 点积（入参均已归一化，等价于余弦相似度） */
    private float dot(float[] a, float[] b) {
        if (a.length != b.length) throw new IllegalArgumentException("向量维度不一致");
        int len = a.length;
        float sum = 0f;
        for (int i = 0; i < len; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }
}
