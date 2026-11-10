package demo16.backend.service.RAG;

import demo16.backend.entity.LearningMaterial;
import demo16.backend.mapper.LearningMaterialMapper;
import demo16.backend.util.RedisUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RAG 检索链路单测：混合检索 RRF 融合、各路降级（向量↔关键词↔热门兜底）。
 */
@ExtendWith(MockitoExtension.class)
class RAGServiceImplTest {

    @Mock
    private LearningMaterialMapper learningMaterialMapper;

    @Mock
    private RedisUtil redisUtil;

    @Mock
    private VectorStore vectorStore;

    @Mock
    private EmbeddingService embeddingService;

    private RAGServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RAGServiceImpl();
        ReflectionTestUtils.setField(service, "learningMaterialMapper", learningMaterialMapper);
        ReflectionTestUtils.setField(service, "vectorStore", vectorStore);
        ReflectionTestUtils.setField(service, "embeddingService", embeddingService);
        ReflectionTestUtils.setField(service, "vectorRetrievalEnabled", true);
    }

    private LearningMaterial material(long id, String title) {
        LearningMaterial m = new LearningMaterial();
        m.setId(id);
        m.setIsPublished(true);
        m.setTitle(title);
        m.setContent("虚拟语气练习材料 " + id);
        return m;
    }

    @Test
    @DisplayName("混合检索：向量路与关键词路 RRF 融合，双路命中的材料排到前面")
    void hybridFusesBothLegs() throws Exception {
        when(embeddingService.embedStrict(anyString())).thenReturn(Collections.singletonList(0.1f));
        // 向量路名次：材料2 > 材料1
        when(vectorStore.search(anyList(), anyInt())).thenReturn(Arrays.asList(2L, 1L));
        when(learningMaterialMapper.selectBatchIds(anyList()))
                .thenReturn(Arrays.asList(material(1L, "虚拟语气一"), material(2L, "虚拟语气二")));
        // 关键词路命中材料1（向量路也命中 → 融合后应排第一）
        when(learningMaterialMapper.searchByKeyword(anyString(), anyInt()))
                .thenReturn(Collections.singletonList(material(1L, "虚拟语气一")));

        RetrievalResult result = service.retrieveWithTrace("虚拟语气怎么用", 5);

        assertEquals(RetrievalResult.MODE_HYBRID, result.getMode());
        // 向量路命中 {1,2}，关键词路命中 {1} → 融合去重后 2 条
        assertEquals(2, result.getMaterials().size());
        assertEquals(1L, result.getMaterials().get(0).getId().longValue());
        // 融合分数随引用透出
        assertTrue(result.getCitations().get(0).getScore() != null);
    }

    @Test
    @DisplayName("混合检索：关键词路未命中时退化为纯向量结果，且不再走热门兜底")
    void hybridFallsBackToPureVector() throws Exception {
        when(embeddingService.embedStrict(anyString())).thenReturn(Collections.singletonList(0.1f));
        when(vectorStore.search(anyList(), anyInt())).thenReturn(Collections.singletonList(2L));
        when(learningMaterialMapper.selectBatchIds(anyList()))
                .thenReturn(Collections.singletonList(material(2L, "虚拟语气二")));
        when(learningMaterialMapper.searchByKeyword(anyString(), anyInt()))
                .thenReturn(Collections.emptyList());

        RetrievalResult result = service.retrieveWithTrace("虚拟语气怎么用", 5);

        assertEquals(RetrievalResult.MODE_VECTOR, result.getMode());
        assertEquals(1, result.getMaterials().size());
        verify(learningMaterialMapper, never()).selectPublishedTop(anyInt());
    }

    @Test
    @DisplayName("向量库不可用时走纯关键词检索")
    void vectorFailureFallsBackToKeyword() throws Exception {
        when(embeddingService.embedStrict(anyString())).thenThrow(new RuntimeException("embedding down"));
        when(learningMaterialMapper.searchByKeyword(anyString(), anyInt()))
                .thenReturn(Collections.singletonList(material(3L, "定语从句")));

        RetrievalResult result = service.retrieveWithTrace("定语从句", 5);

        assertEquals(RetrievalResult.MODE_KEYWORD, result.getMode());
        assertEquals("EMBEDDING_UNAVAILABLE", result.getDegradationReason());
        assertEquals(3L, result.getMaterials().get(0).getId().longValue());
    }

    @Test
    @DisplayName("两路都未命中时热门资料仅作为推荐，不得成为证据")
    void bothMissFallsBackToPopular() {
        when(learningMaterialMapper.searchByKeyword(anyString(), anyInt()))
                .thenReturn(Collections.emptyList());
        LearningMaterial hot = material(9L, "四级高频词汇");
        when(learningMaterialMapper.selectPublishedTop(20)).thenReturn(Collections.singletonList(hot));

        RetrievalResult result = service.retrieveWithTrace("生僻查询词", 5);

        assertEquals(RetrievalResult.MODE_FALLBACK_POPULAR, result.getMode());
        assertTrue(result.getMaterials().isEmpty());
        assertTrue(result.getCitations().isEmpty());
        assertEquals(9L, result.getRecommendations().get(0).getId().longValue());
    }

    @Test
    @DisplayName("向量检索关闭时直接走关键词检索，不触发 Embedding")
    void vectorDisabledSkipsEmbedding() {
        ReflectionTestUtils.setField(service, "vectorRetrievalEnabled", false);
        when(learningMaterialMapper.searchByKeyword(anyString(), anyInt()))
                .thenReturn(Collections.singletonList(material(3L, "定语从句")));

        RetrievalResult result = service.retrieveWithTrace("定语从句", 5);

        assertEquals(RetrievalResult.MODE_KEYWORD, result.getMode());
        verify(vectorStore, never()).search(anyList(), anyInt());
    }

    @Test
    @DisplayName("向量回表后按向量库名次重排，而非数据库主键序")
    void vectorResultsKeepSearchRankOrder() throws Exception {
        when(embeddingService.embedStrict(anyString())).thenReturn(Collections.singletonList(0.1f));
        // 向量路名次：材料2 > 材料1；关键词路未命中 → 返回纯向量结果
        when(vectorStore.search(anyList(), anyInt())).thenReturn(Arrays.asList(2L, 1L));
        when(learningMaterialMapper.selectBatchIds(anyList()))
                .thenReturn(Arrays.asList(material(1L, "一"), material(2L, "二")));
        when(learningMaterialMapper.searchByKeyword(anyString(), anyInt()))
                .thenReturn(Collections.emptyList());

        RetrievalResult result = service.retrieveWithTrace("虚拟语气", 5);

        assertEquals(2L, result.getMaterials().get(0).getId().longValue());
        assertEquals(1L, result.getMaterials().get(1).getId().longValue());
    }

    @org.junit.jupiter.api.Test
    void keywordsContainChineseTermsButNoEnglishFragments() {
        @SuppressWarnings("unchecked")
        java.util.List<String> keywords = (java.util.List<String>) org.springframework.test.util.ReflectionTestUtils
                .invokeMethod(new RAGServiceImpl(), "extraKeywords", "虚拟语气 scanning however");
        org.junit.jupiter.api.Assertions.assertTrue(keywords.contains("虚拟"));
        org.junit.jupiter.api.Assertions.assertTrue(keywords.contains("语气"));
        org.junit.jupiter.api.Assertions.assertTrue(keywords.contains("scanning"));
        org.junit.jupiter.api.Assertions.assertFalse(keywords.contains("nn"));
        org.junit.jupiter.api.Assertions.assertFalse(keywords.contains("ca"));
    }
}
