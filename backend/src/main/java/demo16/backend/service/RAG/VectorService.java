package demo16.backend.service.RAG;

import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.*;
import io.milvus.param.IndexType;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.RpcStatus;
import io.milvus.param.collection.CreateCollectionParam;
import io.milvus.param.collection.DropCollectionParam;
import io.milvus.param.collection.FieldType;
import io.milvus.param.collection.LoadCollectionParam;
import io.milvus.param.dml.InsertParam;
import io.milvus.param.dml.SearchParam;
import io.milvus.param.index.CreateIndexParam;
import io.milvus.response.SearchResultsWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.*;

@Slf4j
@Service
@ConditionalOnProperty(name = "vector.store", havingValue = "milvus")
public class VectorService implements VectorStore {

    @Autowired
    private MilvusServiceClient milvusClient;

    private static final String COLLECTION_NAME = "learning_materials";

    @Value("${rag.vector-min-score:0.35}")
    private double vectorMinScore;

    /**
     * 向量维度。
     *
     * <p><b>必须与实际 Embedding 模型的输出维度严格一致</b>，否则插入 Milvus 会报维度不匹配。
     * 当前取值依据：
     * <ul>
     *   <li>本地 Ollama {@code qllama/bge-small-zh-v1.5} → 实测 <b>512</b> 维</li>
     *   <li>云端 {@code BAAI/bge-small-zh-v1.5}（硅基流动）→ 384 维</li>
     * </ul>
     * <b>切换 Embedding 提供方时必须同步修改此常量，并删除已存在的 Milvus 集合重建</b>
     * （集合的维度在创建时固化，无法事后修改）：
     * <pre>
     *   docker exec -it milvus-standalone milvus-utils  # 或直接用 Milvus CLI
     *   drop collection learning_materials
     * </pre>
     * 修改后重启应用，MilvusInitializer 会自动重建集合并重新灌入向量。
     */
    private static final int VECTOR_DIM = 384;

    //创建集合
    public void createCollection() {
        // material_id 直接作为主键，无需 autoID
        FieldType fieldType1 = FieldType.newBuilder()
                .withName("material_id")
                .withDataType(DataType.Int64)
                .withPrimaryKey(true)
                .withAutoID(false)
                .build();

        FieldType fieldType2 = FieldType.newBuilder()
                .withName("embedding")
                .withDataType(DataType.FloatVector)
                .withDimension(VECTOR_DIM)
                .build();

        CreateCollectionParam collectionParam = CreateCollectionParam.newBuilder()
                .withCollectionName(COLLECTION_NAME)
                .withDescription("学习材料向量检索")
                .withShardsNum(2)
                .addFieldType(fieldType1)
                .addFieldType(fieldType2)
                .build();

        R<RpcStatus> resp = milvusClient.createCollection(collectionParam);
        if (resp.getStatus() != R.Status.Success.getCode()) {
            log.error("创建集合失败：{}", resp.getMessage());
        }else{
            log.info("创建集合成功：{}", COLLECTION_NAME);
        }
    }

    //创建索引（IVF_FLAT 加速检索）
    public void createIndex() {
        CreateIndexParam indexParam = CreateIndexParam.newBuilder()
                .withCollectionName(COLLECTION_NAME)
                .withFieldName("embedding")
                .withIndexType(IndexType.IVF_FLAT)
                .withMetricType(MetricType.IP)
                .withExtraParam("{\"nlist\":128}")
                .withSyncMode(Boolean.FALSE)
                .build();

        R<RpcStatus> resp = milvusClient.createIndex(indexParam);
        if (resp.getStatus() == R.Status.Success.getCode()) {
            log.info("索引创建成功");
        } else {
            log.warn("索引创建（可能已存在）：{}", resp.getMessage());
        }
    }

    //加载集合到内存
    public void loadCollection() {
        LoadCollectionParam loadParam = LoadCollectionParam.newBuilder()
                .withCollectionName(COLLECTION_NAME)
                .build();

        R<RpcStatus> resp = milvusClient.loadCollection(loadParam);
        if (resp.getStatus() == R.Status.Success.getCode()) {
            log.info("集合加载成功");
        } else {
            log.warn("集合加载失败：{}", resp.getMessage());
        }
    }

    //插入向量
    public void insertVerctors(List<Long> materialIds, List<List<Float>> vectors){
        List<InsertParam.Field> fields = new ArrayList<>();
        fields.add(new InsertParam.Field("material_id", materialIds));
        fields.add(new InsertParam.Field("embedding", vectors));

        InsertParam insertParam = InsertParam.newBuilder()
                .withCollectionName(COLLECTION_NAME)
                .withFields(fields).build();

        R<MutationResult> response = milvusClient.insert(insertParam);
        if (response.getStatus() == R.Status.Success.getCode()) {
            log.info("插入向量成功: {}条", materialIds.size());
        } else {
            log.error("插入向量失败: {}", response.getMessage());
        }
    }

    //向量检索
    public List<Long> searchSimilarMaterials(List<Float> queryVector, int topK) {
        SearchParam searchParam = SearchParam.newBuilder()
                .withCollectionName(COLLECTION_NAME)
                .withMetricType(MetricType.IP)
                .withTopK(topK)
                .withVectors(Collections.singletonList(queryVector))
                .withVectorFieldName("embedding")
                .build();

        R<SearchResults> response = milvusClient.search(searchParam);
        if (response.getStatus() != R.Status.Success.getCode()) {
            log.error("向量检索失败: {}", response.getMessage());
            return Collections.emptyList();
        }

        List<Long> materialIds = new ArrayList<>();
        SearchResultsWrapper wrapper = new SearchResultsWrapper(response.getData().getResults());
        // material_id 是主键，直接通过 IDScore 获取
        List<SearchResultsWrapper.IDScore> scores = wrapper.getIDScore(0);
        if (scores != null) {
            for (SearchResultsWrapper.IDScore score : scores) {
                if (score.getScore() >= vectorMinScore) {
                    materialIds.add(score.getLongID());
                }
            }
        }
        log.debug("向量检索结果: {} 条", materialIds.size());
        return materialIds;
    }

    // ==================== VectorStore 接口实现 ====================

    @Override
    public String implementationName() {
        return "milvus";
    }

    /** 接口适配：写入向量（失败时返回 0，由调用方决定是否降级） */
    @Override
    public int upsert(List<Long> materialIds, List<List<Float>> vectors) {
        if (materialIds == null || vectors == null || materialIds.isEmpty()) {
            return 0;
        }
        try {
            insertVerctors(materialIds, vectors);
            return materialIds.size();
        } catch (Exception e) {
            log.error("Milvus 写入向量失败：{}", e.getMessage(), e);
            return 0;
        }
    }

    /** 接口适配：相似度检索（失败时返回空列表，触发上层回退关键词检索） */
    @Override
    public List<Long> search(List<Float> queryVector, int topK) {
        try {
            return searchSimilarMaterials(queryVector, topK);
        } catch (Exception e) {
            log.error("Milvus 检索失败：{}", e.getMessage(), e);
            return Collections.emptyList();
        }
    }

    /** Milvus 不提供轻量计数，返回 -1 表示未知（避免为此发一次 describe 请求） */
    @Override
    public int size() {
        return -1;
    }

    @Override
    public void clear() {
        DropCollectionParam dropParam = DropCollectionParam.newBuilder()
                .withCollectionName(COLLECTION_NAME)
                .build();
        try {
            R<RpcStatus> resp = milvusClient.dropCollection(dropParam);
            if (resp.getStatus() == R.Status.Success.getCode()) {
                log.info("已删除集合：{}", COLLECTION_NAME);
            } else {
                log.warn("删除集合失败：{}", resp.getMessage());
            }
        } catch (Exception e) {
            log.error("删除集合异常：{}", e.getMessage(), e);
        }
    }
}
