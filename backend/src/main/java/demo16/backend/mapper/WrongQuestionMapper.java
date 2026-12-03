package demo16.backend.mapper;

import demo16.backend.entity.WrongQuestion;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface WrongQuestionMapper {

    /** 按学生+归一化题干查同题记录（用于 wrong_count 累加去重） */
    WrongQuestion selectByStudentAndStem(@Param("studentId") String studentId,
                                         @Param("stem") String stem);

    /** 不同录音可能有相同题干，听力按原材料和选项去重。 */
    WrongQuestion selectListeningByMaterial(@Param("studentId") String studentId,
                                             @Param("stem") String stem,
                                             @Param("options") String options,
                                             @Param("materialId") Long materialId);

    int insert(WrongQuestion wrongQuestion);

    int update(WrongQuestion wrongQuestion);

    /** 错题列表：status/knowledgeId 可空（空=不过滤），按创建时间倒序 */
    List<WrongQuestion> selectByStudent(@Param("studentId") String studentId,
                                        @Param("status") String status,
                                        @Param("knowledgeId") String knowledgeId,
                                        @Param("limit") int limit);

    /** 最近的未解决语法错题，只返回知识点与次数摘要供个性化出题使用。 */
    List<WrongQuestion> selectRecentUnresolvedGrammar(@Param("studentId") String studentId,
                                                       @Param("limit") int limit);

    /** 某知识点下的未解决错题（供 agent 工具 / 图谱节点详情） */
    List<WrongQuestion> selectUnresolvedByKnowledge(@Param("studentId") String studentId,
                                                    @Param("knowledgeId") String knowledgeId,
                                                    @Param("limit") int limit);

    WrongQuestion selectByIdAndStudentId(@Param("id") Long id, @Param("studentId") String studentId);

    int countUnresolved(@Param("studentId") String studentId);

    int countUnresolvedByKnowledge(@Param("studentId") String studentId,
                                   @Param("knowledgeId") String knowledgeId);

    /** 到期待重练的错题（due_at <= before 且未解决） */
    List<WrongQuestion> selectDue(@Param("studentId") String studentId,
                                  @Param("before") String before,
                                  @Param("limit") int limit);

    int countDue(@Param("studentId") String studentId,
                 @Param("before") String before);
}
