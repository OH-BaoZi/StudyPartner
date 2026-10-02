package demo16.backend.config;

import demo16.backend.entity.LearningMaterial;
import demo16.backend.mapper.LearningMaterialMapper;
import demo16.backend.service.RAG.EmbeddingService;
import demo16.backend.service.RAG.VectorService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Milvus 向量库初始化。
 *
 * <p>仅在 {@code milvus.auto-init=true} 时启用。
 *
 * <p><b>关键安全约束</b>：初始化前必须先确认 Embedding 服务真实可用。
 * 若在 Embedding 不可用时继续写入，索引会被灌入哈希随机向量——检索仍能返回结果，
 * 但语义完全错误。因此这里采用**快速失败**策略：不可用就跳过初始化并给出明确提示，
 * 由 RAG 回退到关键词检索（关键词检索的召回质量可控，远好于语义错误的向量检索）。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "milvus.auto-init", havingValue = "true", matchIfMissing = false)
public class MilvusInitializer implements CommandLineRunner {

    @Autowired
    private VectorService vectorService;

    @Autowired
    private LearningMaterialMapper materialMapper;

    @Autowired
    private EmbeddingService embeddingService;

    @Override
    public void run(String... args) {
        log.info("========== 开始初始化 Milvus 向量数据库 ==========");

        // 前置检查：Embedding 不可用则拒绝初始化，避免污染索引
        if (!embeddingService.isAvailable()) {
            log.error("Embedding 服务不可用（请检查 embedding.api-key 配置），"
                    + "已跳过 Milvus 初始化。RAG 将继续使用关键词检索。");
            return;
        }

        try {
            vectorService.createCollection();
            log.info("Collection 创建完成");

            vectorService.createIndex();
            log.info("索引创建完成");

            List<LearningMaterial> materials = materialMapper.selectPublishedTop(1000);
            if (materials == null || materials.isEmpty()) {
                log.warn("没有找到学习材料，跳过向量初始化");
                return;
            }

            List<Long> ids = materials.stream()
                    .map(LearningMaterial::getId)
                    .collect(Collectors.toList());

            List<String> texts = materials.stream()
                    .map(m -> m.getTitle() + " " + (m.getContent() != null ? m.getContent() : "")
                            + " " + (m.getTopic() != null ? m.getTopic() : ""))
                    .collect(Collectors.toList());

            log.info("开始将 {} 条材料转为向量...", texts.size());
            // 使用严格版：失败即抛异常，绝不写入随机向量
            List<List<Float>> vectors = embeddingService.batchEmbedStrict(texts);

            vectorService.insertVerctors(ids, vectors);

            vectorService.loadCollection();

            log.info("========== Milvus 初始化完成：{} 条向量数据 ==========", materials.size());
        } catch (EmbeddingService.EmbeddingUnavailableException e) {
            log.error("Embedding 不可用，已中止向量写入（不会写入随机向量）：{}", e.getMessage());
        } catch (Exception e) {
            log.error("Milvus 初始化失败：{}", e.getMessage(), e);
        }
    }
}
