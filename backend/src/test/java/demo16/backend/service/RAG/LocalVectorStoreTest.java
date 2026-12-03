package demo16.backend.service.RAG;

import demo16.backend.mapper.LearningMaterialMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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

    @Test
    void invalidUpsertCannotPartiallyReplaceIndex() {
        LocalVectorStore store = new LocalVectorStore(mock(EmbeddingService.class), mock(LearningMaterialMapper.class));
        store.upsert(List.of(1L), List.of(List.of(1f, 0f)));
        assertThrows(IllegalArgumentException.class, () -> store.upsert(List.of(2L, 3L),
                List.of(List.of(0f, 1f), List.of(1f, 0f, 0f))));
        assertEquals(1, store.size());
        assertEquals(List.of(1L), store.search(List.of(1f, 0f), 5));
        assertThrows(IllegalArgumentException.class, () -> store.search(List.of(1f, 0f, 0f), 5));
        assertThrows(IllegalArgumentException.class, () -> store.upsert(List.of(2L), List.of(List.of(0f, 0f))));
        assertThrows(IllegalArgumentException.class, () -> store.upsert(List.of(2L), List.of(List.of(Float.NaN, 1f))));
        assertEquals(1, store.size());
    }

    @Test
    void failedRebuildPreservesPreviousIndexAndEmptyCorpusClearsIt() {
        EmbeddingService embedding = mock(EmbeddingService.class);
        LearningMaterialMapper mapper = mock(LearningMaterialMapper.class);
        LocalVectorStore store = new LocalVectorStore(embedding, mapper);
        store.upsert(List.of(1L), List.of(List.of(1f, 0f)));
        demo16.backend.entity.LearningMaterial material = new demo16.backend.entity.LearningMaterial();
        material.setId(2L); material.setTitle("新资料");
        when(mapper.selectPublishedTop(0)).thenReturn(List.of(material));
        when(embedding.batchEmbedStrict(any())).thenThrow(new EmbeddingService.EmbeddingUnavailableException("simulated"));
        assertEquals(1, store.rebuild());
        assertEquals(List.of(1L), store.search(List.of(1f, 0f), 5));
        when(mapper.selectPublishedTop(0)).thenReturn(List.of());
        assertEquals(0, store.rebuild());
        assertEquals(0, store.size());
    }

    @Test
    void rebuildEmbedsLargeMaterialSetsInConfiguredBatches() {
        EmbeddingService embedding = mock(EmbeddingService.class);
        LearningMaterialMapper mapper = mock(LearningMaterialMapper.class);
        LocalVectorStore store = new LocalVectorStore(embedding, mapper);
        ReflectionTestUtils.setField(store, "maxMaterials", 5);
        ReflectionTestUtils.setField(store, "embeddingBatchSize", 2);
        List<demo16.backend.entity.LearningMaterial> materials =
                java.util.stream.IntStream.rangeClosed(1, 5)
                        .mapToObj(id -> {
                            demo16.backend.entity.LearningMaterial material =
                                    new demo16.backend.entity.LearningMaterial();
                            material.setId((long) id);
                            material.setTitle("资料 " + id);
                            return material;
                        }).toList();
        when(mapper.selectPublishedTop(5)).thenReturn(materials);
        when(embedding.batchEmbedStrict(anyList())).thenAnswer(invocation ->
                ((List<String>) invocation.getArgument(0)).stream()
                        .map(text -> List.of(1f, 0f)).toList());

        assertEquals(5, store.rebuild());
        assertEquals(5, store.size());
        verify(embedding, times(3)).batchEmbedStrict(anyList());
        verify(embedding).batchEmbedStrict(argThat(batch -> batch.size() == 1));
    }

}
