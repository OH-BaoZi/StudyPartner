package demo16.backend.mapper;

import demo16.backend.entity.QuestionBank;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface QuestionBankMapper {

    QuestionBank selectCorrect(Long questionId);

    //根据比例查询题目
    List<QuestionBank> selectByRatio(String examType,int easyCount,int mediumCount,int hardCount);

    //查询全部题目（供知识图谱AI抽取知识点使用）
    List<QuestionBank> selectAll();

    //将题目关联到知识图谱节点（需先执行 ALTER TABLE question_bank ADD COLUMN knowledge_graph_id VARCHAR(64) NULL）
    int updateKnowledgeGraphId(@Param("id") Long id, @Param("kgId") String kgId);
}
