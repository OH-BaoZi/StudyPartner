package demo16.backend.service.RAG;

import demo16.backend.dto.RagCitationDTO;
import demo16.backend.entity.LearningMaterial;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 一次带过程信息的 RAG 检索结果。
 *
 * <p>在返回材料之外，还记录「这次结果是哪条路径产生的」——
 * 向量语义检索、关键词检索，还是未命中后的热门资料兜底。
 * 检索过程对用户可见（引用来源卡片 + 检索模式标注），兜底不再伪装成精准命中。
 */
@Data
public class RetrievalResult {

    /** 向量+关键词双路召回 RRF 融合命中 */
    public static final String MODE_HYBRID = "HYBRID";
    /** 向量语义检索命中 */
    public static final String MODE_VECTOR = "VECTOR";
    /** 关键词检索命中 */
    public static final String MODE_KEYWORD = "KEYWORD";
    /** 关键词未命中，仅提供不可引用的热门推荐 */
    public static final String MODE_FALLBACK_POPULAR = "FALLBACK_POPULAR";
    /** 无结果（入参为空或检索失败） */
    public static final String MODE_EMPTY = "EMPTY";

    /** 本次检索实际走的模式，取值见上方 MODE_* 常量 */
    private String mode = MODE_EMPTY;

    /** 当前请求降级原因；固定代码，不回传供应商错误或密钥。 */
    private String degradationReason;

    /** 关键词检索路径实际使用的关键词（向量命中时为空） */
    private List<String> keywords = new ArrayList<>();

    /** 命中的材料（与 citations 一一对应，供不需要元数据的旧调用方使用） */
    private List<LearningMaterial> materials = new ArrayList<>();

    /** 带引用元数据的材料列表 */
    private List<RagCitationDTO> citations = new ArrayList<>();

    /** 推荐资料，不属于检索证据，不得生成引用。 */
    private List<LearningMaterial> recommendations = new ArrayList<>();

    public boolean isEmpty() {
        return materials == null || materials.isEmpty();
    }
}
