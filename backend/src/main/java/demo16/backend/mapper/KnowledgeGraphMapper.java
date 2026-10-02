package demo16.backend.mapper;

import demo16.backend.entity.KnowledgeGraph;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface KnowledgeGraphMapper {

    int insert(KnowledgeGraph kg);

    int batchInsert(@Param("list") List<KnowledgeGraph> list);

    KnowledgeGraph selectByKnowledgeId(@Param("knowledgeId") String knowledgeId);

    List<KnowledgeGraph> selectByType(@Param("knowledgeType") String knowledgeType);

    List<KnowledgeGraph> selectByParentId(@Param("parentId") String parentId);

    List<KnowledgeGraph> selectAll();

    List<KnowledgeGraph> selectByDifficultyRange(@Param("min") Integer min,
                                                 @Param("max") Integer max);

    int update(KnowledgeGraph kg);

    int deleteByKnowledgeId(@Param("knowledgeId") String knowledgeId);

    List<KnowledgeGraph> searchByKeyword(@Param("keyword") String keyword);

    List<Map<String, Object>> countByType();
}