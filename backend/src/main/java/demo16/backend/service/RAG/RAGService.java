package demo16.backend.service.RAG;

import demo16.backend.entity.LearningMaterial;

import java.util.List;

public interface RAGService {

    //根据问题内容检索相关学习资料 返回对应格式
    List<String> retrieveRelvantKnowledge(String content);

    //根绝问题内容检索相关学习资料 返回原始资料实体可以指定返回条数topk
    List<LearningMaterial> retrieveRelvantMaterials(String content,Integer topK);

    //根据向量检索相关学习资料
    List<LearningMaterial> retrieveByVector(String queryText, int topK);
}
