package demo16.backend.mapper;

import demo16.backend.entity.Word;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface WordMapper {

    //查找随机单词供与测试
    List<Word> selectRandomByCategory(@Param("category") String category, @Param("limit") int limit);

    Word selectById(@Param("id") Long id);

    Word selectByWord(@Param("word") String word);
}
