package demo16.backend.mapper;

import demo16.backend.entity.QuestionBank;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface QuestionBankMapper {

    QuestionBank selectCorrect(Long questionId);
    List<QuestionBank> selectByMaterial(Long materialId);

    //根据比例查询题目
    List<QuestionBank> selectByRatio(String examType,int easyCount,int mediumCount,int hardCount);
}
