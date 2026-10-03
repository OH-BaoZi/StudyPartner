package demo16.backend.service.RAG;

import demo16.backend.dto.RagCitationDTO;
import demo16.backend.entity.LearningMaterial;
import demo16.backend.mapper.LearningMaterialMapper;
import demo16.backend.util.RedisUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@Slf4j
public class RAGServiceImpl implements RAGService {

    private static final String CACHE_PREFIX = "rag:material:";
    private static final long CACHE_EXPIRE_MINUTES = 60;
    private static final int DEFAULT_TOP_K = 5;
    private static final int CANDIDATE_LIMIT = 20;

    @Autowired
    private LearningMaterialMapper learningMaterialMapper;

    @Autowired
    private RedisUtil redisUtil;

    //中英文常用停用词
    private static final Set<String> STOP_WORDS = new HashSet<String>(Arrays.asList(
            "的", "了", "是", "在", "我", "有", "和", "就", "不", "人", "都", "一", "一个", "上", "也", "很", "到", "说", "要", "去", "你", "会", "着", "没有", "看", "好", "自己", "这", "那", "什么", "怎么", "如何", "吗", "呢", "啊", "吧",
            "the", "a", "an", "is", "are", "was", "were", "be", "been", "being", "to", "of", "in", "on", "at", "for", "with", "by", "and", "or", "but", "i", "you", "he", "she", "it", "we", "they", "this", "that", "what", "how", "do", "does", "did", "can", "could", "would", "should"
    ));
    /**
     * 向量库实现，由 {@code vector.store} 决定：
     * {@code local}（默认，纯内存，无需 Docker）或 {@code milvus}。
     * 抽成接口后本地开发无需任何外部向量服务。
     */
    @Autowired(required = false)
    private VectorStore vectorStore;

    @Autowired
    private EmbeddingService embeddingService;

    /**
     * 是否优先使用向量检索。
     *
     * <p>开启后先走向量语义检索；未命中或不可用时回退到关键词检索，
     * 因此即使向量库不可用也不会导致功能失效。
     */
    @Value("${rag.vector-retrieval-enabled:true}")
    private boolean vectorRetrievalEnabled;


    @Override
    public List<String> retrieveRelvantKnowledge(String content) {
        List<LearningMaterial> materials = retrieveRelvantMaterials(content, DEFAULT_TOP_K);
        if (materials == null || materials.isEmpty()) {
            return new ArrayList<>();
        }
        return materials.stream()
                .map(this::formatMaterial)
                .filter(s -> s != null && !s.isEmpty())
                .collect(Collectors.toList());
    }

    @Override
    public List<LearningMaterial> retrieveRelvantMaterials(String content, Integer topK) {
        return retrieveWithTrace(content, topK).getMaterials();
    }

    @Override
    public RetrievalResult retrieveWithTrace(String content, Integer topK) {
        RetrievalResult result = new RetrievalResult();
        if (content == null || content.trim().isEmpty()) {
            return result;
        }
        int k = (topK == null || topK <= 0) ? DEFAULT_TOP_K : topK;

        String cacheKey = buildCacheKey(content, k);

        //1、 先查 Redis 缓存。旧版本缓存的是 List<LearningMaterial>，instanceof 不匹配时按未命中处理
        try{
            Object cached = redisUtil.get(cacheKey);
            if (cached instanceof RetrievalResult && !((RetrievalResult) cached).isEmpty()) {
                log.info("RAG缓存已命中：cacheKey={}", cacheKey);
                return (RetrievalResult) cached;
            }
        }catch (Exception e){
            log.warn("RAG读取缓存失败，继续检索：{}", e.getMessage());
        }

        //2、优先向量检索（语义检索）；失败或未命中则继续走关键词检索
        if (vectorRetrievalEnabled && vectorStore != null) {
            try {
                List<LearningMaterial> vectorHits = retrieveByVector(content, k);
                if (vectorHits != null && !vectorHits.isEmpty()) {
                    log.debug("向量检索命中 {} 条（{}）", vectorHits.size(), vectorStore.implementationName());
                    result.setMode(RetrievalResult.MODE_VECTOR);
                    result.setMaterials(new ArrayList<>(vectorHits));
                    result.setCitations(toCitations(vectorHits, null));
                    cacheResult(cacheKey, result);
                    return result;
                }
                log.debug("向量检索未命中，回退关键词检索");
            } catch (Exception e) {
                log.warn("向量检索异常，回退关键词检索：{}", e.getMessage());
            }
        }

        //3、关键词检索
        List<String> keywords = extraKeywords(content);
        log.debug("RAG 检索关键词：{}", keywords);
        if (!keywords.isEmpty()) {
            //4、多关键词检索 + 候选去重
            List<LearningMaterial> candidates = new ArrayList<>();
            Set<Long> addedIds = new HashSet<>();
            for (String keyword : keywords) {
                if (keyword.length()<2) continue;
                try{
                    List<LearningMaterial> hits = learningMaterialMapper.searchByKeyword(keyword, CANDIDATE_LIMIT);
                    for (LearningMaterial m : hits) {
                        if (m !=null && m.getId() !=null && addedIds.add(m.getId())){
                            candidates.add(m);
                        }
                    }
                }catch (Exception e){
                    log.warn("关键词检索失败：{} - {}", keyword, e.getMessage());
                }
            }

            // 5. 相关性打分排序 + 截取 topK
            if (!candidates.isEmpty()) {
                Map<Long, Double> scores = scoreByRelevance(candidates, keywords);
                List<LearningMaterial> ranked = sortedByScore(candidates, scores);
                List<LearningMaterial> top = ranked.size() > k
                        ? new ArrayList<>(ranked.subList(0, k))
                        : ranked;
                result.setMode(RetrievalResult.MODE_KEYWORD);
                result.setKeywords(keywords);
                result.setMaterials(top);
                result.setCitations(toCitations(top, scores));
                cacheResult(cacheKey, result);
                log.info("RAG 关键词检索完成，返回 {} 条学习资料", top.size());
                return result;
            }
        }

        //6、兜底：关键词未命中时选取热门资料（仍按相关性排序后截取 topK）
        try {
            List<LearningMaterial> candidates = learningMaterialMapper.selectPublishedTop(CANDIDATE_LIMIT);
            if (candidates != null && !candidates.isEmpty()) {
                Map<Long, Double> scores = scoreByRelevance(candidates, keywords);
                List<LearningMaterial> ranked = sortedByScore(candidates, scores);
                List<LearningMaterial> top = ranked.size() > k
                        ? new ArrayList<>(ranked.subList(0, k))
                        : ranked;
                result.setMode(RetrievalResult.MODE_FALLBACK_POPULAR);
                result.setKeywords(keywords);
                result.setMaterials(top);
                result.setCitations(toCitations(top, null));
                cacheResult(cacheKey, result);
                log.info("RAG 关键词未命中，兜底返回 {} 条热门资料", top.size());
            }
        } catch (Exception e) {
            log.error("RAG 获取热门资料失败：{}", e.getMessage());
        }
        return result;
    }

    /** 把材料转成带引用元数据的条目；score 映射不到时为 null */
    private List<RagCitationDTO> toCitations(List<LearningMaterial> materials, Map<Long, Double> scores) {
        List<RagCitationDTO> citations = new ArrayList<>();
        if (materials == null) {
            return citations;
        }
        for (LearningMaterial m : materials) {
            if (m == null) {
                continue;
            }
            RagCitationDTO c = new RagCitationDTO();
            c.setId(m.getId());
            c.setTitle(m.getTitle());
            c.setMaterialType(m.getMaterialType());
            c.setTopic(m.getTopic());
            c.setDifficulty(m.getDifficulty());
            c.setSource(m.getSource());
            c.setSourceUrl(m.getSourceUrl());
            c.setSnippet(truncateSnippet(m.getContent()));
            if (scores != null && m.getId() != null) {
                c.setScore(scores.get(m.getId()));
            }
            citations.add(c);
        }
        return citations;
    }

    /** 引用摘录截断，与 formatMaterial 的 250 字口径一致 */
    private String truncateSnippet(String content) {
        if (content == null) {
            return null;
        }
        String trimmed = content.trim();
        return trimmed.length() <= 250 ? trimmed : trimmed.substring(0, 250) + "...";
    }

    /** 统一的缓存写入，失败不影响主流程（Redis 不可用时降级为不缓存） */
    private void cacheResult(String cacheKey, RetrievalResult result) {
        if (cacheKey == null || result == null || result.isEmpty()) {
            return;
        }
        try {
            redisUtil.set(cacheKey, result, CACHE_EXPIRE_MINUTES, TimeUnit.MINUTES);
        } catch (Exception e) {
            log.warn("RAG 写入缓存失败：{}", e.getMessage());
        }
    }

    //构建缓存key
    private String buildCacheKey(String content, int topK){
        String trimmed = content.trim();
        if (trimmed.length() > 200) trimmed = trimmed.substring(0,200);
        return CACHE_PREFIX + topK + ":" + Integer.toHexString(trimmed.hashCode());
    }

    //提取关键词 中文+英文 + 停用词过滤
    private List<String> extraKeywords(String content){
        Set<String> keywords = new LinkedHashSet<>();
        String lower = content.toLowerCase();

        // 1) 英文/数字单词
        String[] tokens = lower.split("[\\s\\p{Punct}]+");
        for (String token : tokens) {
            String t = token.trim();
            if (t.length() >= 2 && !STOP_WORDS.contains(t)) {
                keywords.add(t);
            }
        }

        // 2) 中文 bigram（两个字一组）
        String stripped = content.replaceAll("[\\p{P}\\p{Z}]", "");
        for (int i = 0; i < stripped.length() - 1; i++) {
            String bigram = stripped.substring(i, i + 2).toLowerCase();
            if (bigram.length() == 2
                    && !STOP_WORDS.contains(bigram)
                    && bigram.matches("[\\p{L}]+")) {
                keywords.add(bigram);
            }
        }

        return new ArrayList<>(keywords);
    }

    //多维度打分：标题5 / 主题3 / 标签3 / 内容1 + 使用次数热度；分数随引用一起透出
    private Map<Long, Double> scoreByRelevance(List<LearningMaterial> candidates, List<String> keywords) {
        Map<Long, Double> scores = new HashMap<>();
        for (LearningMaterial m : candidates) {
            double score = 0.0;
            String title = safeLower(m.getTitle());
            String topic = safeLower(m.getTopic());
            String content = safeLower(m.getContent());
            String tags = safeLower(m.getTags());

            for (String kw : keywords) {
                String k = kw.toLowerCase();
                if (title.contains(k)) score += 5.0;
                if (topic.contains(k)) score += 3.0;
                if (tags.contains(k)) score += 3.0;
                if (content.contains(k)) score += 1.0;
            }

            //热度加权
            if (m.getUsageCount() != null) {
                score += Math.log1p(m.getUsageCount()) * 0.5;
            }
            if (m.getViewCount() != null) {
                score += Math.log1p(m.getViewCount()) * 0.2;
            }

            scores.put(m.getId(), score);
        }
        return scores;
    }

    private List<LearningMaterial> sortedByScore(List<LearningMaterial> candidates, Map<Long, Double> scores) {
        return candidates.stream()
                .sorted((a, b) -> Double.compare(
                        scores.getOrDefault(b.getId(), 0.0),
                        scores.getOrDefault(a.getId(), 0.0)))
                .collect(Collectors.toList());
    }

    //将LearningMaterial 格式化为知识片段字符串
    private String formatMaterial(LearningMaterial m) {
        if (m == null) return "";
        StringBuilder sb = new StringBuilder();
        if (m.getTitle() != null && !m.getTitle().isEmpty()) {
            sb.append("【").append(m.getTitle()).append("】");
        }
        if (m.getTopic() != null && !m.getTopic().isEmpty()) {
            sb.append("（主题：").append(m.getTopic()).append("）");
        }
        if (m.getContent() != null && !m.getContent().isEmpty()) {
            String snippet = m.getContent().length() > 250
                    ? m.getContent().substring(0, 250) + "..."
                    : m.getContent();
            sb.append("\n").append(snippet);
        }
        return sb.toString().trim();
    }

    private String safeLower(String s) {
        return s == null ? "" : s.toLowerCase();
    }

    //向量检索方法
    public List<LearningMaterial> retrieveByVector(String queryText , int topK){
        // 检查向量存储是否可用；由外层统一负责回退到关键词检索，避免递归调用。
        if (vectorStore == null) {
            log.warn("向量存储未启用，使用关键词检索替代");
            return Collections.emptyList();
        }

        //1、文本转向量（严格版：Embedding 不可用时抛异常，绝不用随机向量去查库）
        List<Float> queryVector;
        try {
            queryVector = embeddingService.embedStrict(queryText);
        } catch (Exception e) {
            log.warn("Embedding 不可用，向量检索回退到关键词检索：{}", e.getMessage());
            return Collections.emptyList();
        }

        //2、Milvus向量检索
        List<Long> materialIds;
        try {
            materialIds = vectorStore.search(queryVector, topK);
        } catch (Exception e) {
            log.warn("向量检索失败，回退到关键词检索：{}", e.getMessage());
            return Collections.emptyList();
        }

        //3、根据ID查询材料情况
        if (materialIds == null || materialIds.isEmpty()) {
            // 向量库无命中时仍给关键词检索一次机会，避免直接返回空
            return Collections.emptyList();
        }
        return learningMaterialMapper.selectBatchIds(materialIds);
    }
}
