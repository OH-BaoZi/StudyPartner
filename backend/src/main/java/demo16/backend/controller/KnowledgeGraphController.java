package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.dto.*;
import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.entity.StudentKnowledgeMastery;
import demo16.backend.service.KnowledgeGraphService;
import demo16.backend.service.KnowledgeMasteryService;
import demo16.backend.service.AI.KnowledgeGraphAI;
import demo16.backend.vo.knowledge.StudentMasteryVO;
import demo16.backend.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/knowledge-graph")
@RequiredArgsConstructor
public class KnowledgeGraphController {

    private final KnowledgeGraphService kgService;

    private final KnowledgeGraphAI knowledgeGraphAI;

    private final KnowledgeMasteryService masteryService;
    private final CurrentUser currentUser;

    /** 查询所有知识点 */
    @GetMapping("/all")
    public Result<List<KnowledgeGraph>> getAll() {
        return Result.success(kgService.getAll());
    }

    /** 按类型查询 */
    @GetMapping("/type/{type}")
    public Result<List<KnowledgeGraph>> getByType(@PathVariable String type) {
        return Result.success(kgService.getByType(type));
    }

    /** 根据知识点ID查询 */
    @GetMapping("/{knowledgeId}")
    public Result<KnowledgeGraph> getById(@PathVariable String knowledgeId) {
        return Result.success(kgService.getByKnowledgeId(knowledgeId));
    }

    /** 查询前置知识点 */
    @GetMapping("/{knowledgeId}/prerequisites")
    public Result<List<KnowledgeGraph>> getPrerequisites(@PathVariable String knowledgeId) {
        return Result.success(kgService.getPrerequisites(knowledgeId));
    }

    /** 查询后继知识点 */
    @GetMapping("/{knowledgeId}/successors")
    public Result<List<KnowledgeGraph>> getSuccessors(@PathVariable String knowledgeId) {
        return Result.success(kgService.getSuccessors(knowledgeId));
    }

    /** 关键词搜索 */
    @GetMapping("/search")
    public Result<List<KnowledgeGraph>> search(@RequestParam String keyword) {
        return Result.success(kgService.searchByKeyword(keyword));
    }

    /** 获取图谱可视化数据（传 studentId 时附带该学生的掌握度） */
    @GetMapping("/visualize")
    public Result<GraphVisualizeDTO> getVisualization(@RequestParam(required = false) String studentId) {
        studentId = currentUser.requiredStudentId();
        return Result.success(kgService.getGraphVisualizationData(studentId));
    }

    /** 查询学生的知识点掌握度列表 */
    @GetMapping("/mastery/{studentId}")
    public Result<List<StudentMasteryVO>> getMastery(@PathVariable String studentId) {
        studentId = currentUser.requiredStudentId();
        return Result.success(masteryService.getMasteryList(studentId).stream().map(StudentMasteryVO::from).toList());
    }

    /** 获取按类型分组的树 */
    @GetMapping("/tree")
    public Result<Map<String, List<KnowledgeGraph>>> getTree() {
        return Result.success(kgService.getKnowledgeTree());
    }

    /** 根据薄弱项推荐学习路径（核心智能接口） */
    @PostMapping("/recommend")
    public Result<LearningPathDTO> recommend(@RequestBody WeaknessAnalyzeDTO dto) {
        return Result.success(kgService.recommendLearningPath(null, dto.getWeaknesses()));
    }

    /** 获取两个知识点之间的学习路径 */
    @GetMapping("/path")
    public Result<List<KnowledgeGraph>> getPath(
            @RequestParam String from, @RequestParam String to) {
        return Result.success(kgService.getLearningPath(from, to));
    }

    /** 统计信息 */
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return Result.success(kgService.getStatistics());
    }

    /** 添加知识点 */
    @PostMapping("/add")
    public Result<KnowledgeGraph> add(@RequestBody KnowledgeGraph kg) {
        currentUser.requireAdmin();
        return Result.success(kgService.addKnowledge(kg));
    }

    /** 批量添加 */
    @PostMapping("/batch-add")
    public Result<Integer> batchAdd(@RequestBody List<KnowledgeGraph> list) {
        currentUser.requireAdmin();
        return Result.success(kgService.batchAddKnowledge(list));
    }

    /** 更新知识点 */
    @PutMapping("/update")
    public Result<KnowledgeGraph> update(@RequestBody KnowledgeGraph kg) {
        currentUser.requireAdmin();
        return Result.success(kgService.updateKnowledge(kg));
    }

    /** 删除知识点 */
    @DeleteMapping("/{knowledgeId}")
    public Result<Boolean> delete(@PathVariable String knowledgeId) {
        currentUser.requireAdmin();
        return Result.success(kgService.deleteKnowledge(knowledgeId));
    }

    // -------------------- AI 构建接口 --------------------

    /** AI 从题库抽取知识点 */
    @PostMapping("/ai/extract")
    public Result<Map<String, Object>> aiExtract() {
        currentUser.requireAdmin();
        log.info("AI抽取知识点（题库）");
        return Result.success(knowledgeGraphAI.extractFromQuestionBank());
    }

    /** AI 推断知识点关系（前驱/关联） */
    @PostMapping("/ai/relations")
    public Result<Map<String, Object>> aiRelations() {
        currentUser.requireAdmin();
        log.info("AI推断知识点关系");
        return Result.success(knowledgeGraphAI.buildRelations());
    }

    /** 将题目关联到图谱节点 */
    @PostMapping("/ai/link")
    public Result<Map<String, Object>> aiLink() {
        currentUser.requireAdmin();
        log.info("题目关联知识图谱");
        return Result.success(knowledgeGraphAI.linkQuestionsToGraph());
    }

    /** 一键全流程：抽取 -> 关系 -> 关联 */
    @PostMapping("/ai/sync")
    public Result<Map<String, Object>> aiSync() {
        currentUser.requireAdmin();
        log.info("知识图谱AI全流程同步");
        return Result.success(knowledgeGraphAI.syncAll());
    }
}
