package demo16.backend.mapper;

import demo16.backend.entity.LearningMaterial;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface LearningMaterialMapper {

    //模糊检索（标题/内容/主题/标签包含关键词）
    List<LearningMaterial> searchByKeyword(@Param("keyword") String keyword, @Param("limit") int limit);

    //查询已发布的所有资料（按使用次数倒序，取前N条）
    List<LearningMaterial> selectPublishedTop(@Param("limit") int limit);

    //根据类型和难度查询材料
    List<LearningMaterial> selectByTypeAndDifficulty(@Param("materialType") String materialType,
                                                      @Param("difficulty") Integer difficulty,
                                                      @Param("limit") Integer limit);

    //增加使用次数
    int incrementUsageCount(@Param("id") Long id);

    //批量查询（根据ID列表）
    List<LearningMaterial> selectBatchIds(@Param("ids") List<Long> ids);

    //根据类型查询已发布的材料
    List<LearningMaterial> selectByType(@Param("materialType") String materialType);
}
