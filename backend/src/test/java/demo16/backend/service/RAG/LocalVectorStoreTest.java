package demo16.backend.service.RAG;

import demo16.backend.mapper.LearningMaterialMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class LocalVectorStoreTest {

    @Test
    void excludesResultsBelowConfiguredSimilarityThreshold() {
        LocalVectorStore store = new LocalVectorStore(
                mock(EmbeddingService.class), mock(LearningMaterialMapper.class));
        ReflectionTestUtils.setField(store, "vectorMinScore", 0.8d);
        store.upsert(
                List.of(1L, 2L),
                List.of(List.of(1.0f, 0.0f), List.of(0.5f, 0.866f)));

        assertEquals(List.of(1L), store.search(List.of(1.0f, 0.0f), 5));
    }
}
