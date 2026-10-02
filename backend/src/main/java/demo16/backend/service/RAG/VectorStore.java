package demo16.backend.service.RAG;

import java.util.List;

/**
 * 向量库抽象。
 *
 * <p>有两种实现，通过 {@code vector.store} 配置切换：
 * <ul>
 *   <li>{@code milvus} —— 基于 Milvus（Docker，适合大规模数据）</li>
 *   <li>{@code local}（默认）—— 纯 Java 内存向量库，零外部依赖</li>
 * </ul>
 *
 * <p>之所以抽象出接口：本地开发环境常常无法运行 Docker（镜像拉取需要外网），
 * 而本项目的向量规模（数百至一千条）用内存暴力检索完全够用且延迟更低。
 * 抽成接口后，两种实现可无缝切换，生产环境仍可上 Milvus。
 */
public interface VectorStore {

    /** 当前实现名称，用于日志与诊断 */
    String implementationName();

    /**
     * 写入或更新向量。
     *
     * @param materialIds 资料ID，与 vectors 一一对应
     * @param vectors     向量，维度必须与模型输出一致
     * @return 实际写入条数
     */
    int upsert(List<Long> materialIds, List<List<Float>> vectors);

    /**
     * 相似度检索。
     *
     * @param queryVector 查询向量
     * @param topK        返回条数
     * @return 按相似度降序排列的资料ID；无结果返回空列表
     */
    List<Long> search(List<Float> queryVector, int topK);

    /** 当前已索引的向量数量 */
    int size();

    /** 清空索引 */
    void clear();
}
