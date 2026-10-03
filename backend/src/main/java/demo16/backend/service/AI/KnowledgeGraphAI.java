package demo16.backend.service.AI;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.entity.QuestionBank;
import demo16.backend.mapper.QuestionBankMapper;
import demo16.backend.service.KnowledgeGraphService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 知识图谱 AI 构建服务
 * 职责：
 * 1. 从题库的 knowledgePoint 文本中抽取标准化知识点并入库
 * 2. 调用 AI 推断知识点间的前驱/关联关系，补全 prerequisites/successors/related/parentId
 * 3. 将题目通过 knowledge_point 文本关联到图谱节点
 */
@Slf4j
@Service
public class KnowledgeGraphAI {

    private static final int EXTRACT_BATCH_SIZE = 30;   // 每批抽取的知识点数
    private static final int RELATION_BATCH_SIZE = 25;  // 每批推断关系的知识点数
    private static final Set<String> VALID_TYPES = Set.of("GRAMMAR", "VOCABULARY", "SKILL", "STRATEGY");

    @Autowired
    private AIService aiService;

    @Autowired
    private KnowledgeGraphService kgService;

    @Autowired
    private QuestionBankMapper questionBankMapper;

    // ==================== 对外主流程 ====================

    /**
     * 全流程同步：抽取知识点 -> 推断关系 -> 关联题目
     */
    public Map<String, Object> syncAll() {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("extract", extractFromQuestionBank());
        report.put("relations", buildRelations());
        report.put("link", linkQuestionsToGraph());
        log.info("知识图谱全流程同步完成");
        return report;
    }

    /**
     * 第一步：从题库抽取知识点
     * 收集题目里所有 unique 的 knowledgePoint 文本，分批交给 AI 标准化
     * （归并同义名称、分类、评难度），去重后批量入库
     */
    public Map<String, Object> extractFromQuestionBank() {
        List<QuestionBank> questions = questionBankMapper.selectAll();
        if (questions.isEmpty()) {
            return summary(0, 0, 0, "题库中没有带知识点标签的题目");
        }

        // 收集去重后的原始知识点文本
        LinkedHashSet<String> rawPoints = questions.stream()
                .map(QuestionBank::getKnowledgePoint)
                .map(this::cleanName)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        // 已有节点索引（按名称），避免重复插入
        Map<String, KnowledgeGraph> existing = buildNameIndex(kgService.getAll());
        Map<String, Integer> typeSeq = initTypeSequence(existing.values());

        List<KnowledgeGraph> toInsert = new ArrayList<>();
        int failedBatches = 0;
        List<List<String>> batches = partition(new ArrayList<>(rawPoints), EXTRACT_BATCH_SIZE);

        for (List<String> batch : batches) {
            Map<String, Object> aiResult = aiService.callChatAPIStraight(buildExtractPrompt(batch));
            if (!Boolean.TRUE.equals(aiResult.get("success"))) {
                failedBatches++;
                continue;
            }
            List<KnowledgeGraph> parsed = parseExtractResult((String) aiResult.get("content"));
            for (KnowledgeGraph kg : parsed) {
                String name = cleanName(kg.getKnowledgeName());
                if (name.isEmpty() || existing.containsKey(name)) continue;
                kg.setKnowledgeName(name);
                kg.setKnowledgeId(nextKnowledgeId(typeSeq, kg.getKnowledgeType()));
                kg.setPrerequisites("[]");
                kg.setSuccessors("[]");
                kg.setRelated("[]");
                existing.put(name, kg);
                toInsert.add(kg);
            }
        }

        if (!toInsert.isEmpty()) {
            kgService.batchAddKnowledge(toInsert);
        }
        String message = String.format("题库共 %d 个原始知识点，AI 归并后新增 %d 个节点，%d 个已存在跳过，%d 批次调用失败",
                rawPoints.size(), toInsert.size(), rawPoints.size() - toInsert.size() - failedBatches * EXTRACT_BATCH_SIZE, failedBatches);
        log.info(message);
        return summary(rawPoints.size(), toInsert.size(), failedBatches, message);
    }

    /**
     * 第二步：推断知识点关系
     * 分批把知识点名称交给 AI，推断 PREREQUISITE / RELATED 边，
     * 合并进节点的 prerequisites/successors/related 字段并推导 parentId
     */
    public Map<String, Object> buildRelations() {
        List<KnowledgeGraph> all = kgService.getAll();
        if (all.isEmpty()) {
            return summary(0, 0, 0, "图谱为空，请先执行知识点抽取");
        }

        Map<String, KnowledgeGraph> byName = buildNameIndex(all);
        Map<String, KnowledgeGraph> byId = all.stream()
                .filter(k -> k.getKnowledgeId() != null)
                .collect(Collectors.toMap(KnowledgeGraph::getKnowledgeId, k -> k, (a, b) -> a));

        // 邻接表暂存，最后统一写回
        Map<String, LinkedHashSet<String>> prerequisitesMap = new HashMap<>();
        Map<String, LinkedHashSet<String>> successorsMap = new HashMap<>();
        Map<String, LinkedHashSet<String>> relatedMap = new HashMap<>();
        for (KnowledgeGraph kg : all) {
            String id = kg.getKnowledgeId();
            prerequisitesMap.put(id, new LinkedHashSet<>(parseIds(kg.getPrerequisites())));
            successorsMap.put(id, new LinkedHashSet<>(parseIds(kg.getSuccessors())));
            relatedMap.put(id, new LinkedHashSet<>(parseIds(kg.getRelated())));
        }

        List<String> names = new ArrayList<>(byName.keySet());
        int edgeCount = 0;
        int failedBatches = 0;

        for (List<String> batch : partition(names, RELATION_BATCH_SIZE)) {
            Map<String, Object> aiResult = aiService.callChatAPIStraight(buildRelationPrompt(batch));
            if (!Boolean.TRUE.equals(aiResult.get("success"))) {
                failedBatches++;
                continue;
            }
            JSONArray edges = parseEdges((String) aiResult.get("content"));
            for (int i = 0; i < edges.size(); i++) {
                JSONObject edge = edges.getJSONObject(i);
                String fromName = cleanName(edge.getString("from"));
                String toName = cleanName(edge.getString("to"));
                String relation = edge.getString("relation");

                KnowledgeGraph from = byName.get(fromName);
                KnowledgeGraph to = byName.get(toName);
                if (from == null || to == null || from.getKnowledgeId().equals(to.getKnowledgeId())) continue;

                if ("PREREQUISITE".equals(relation)) {
                    // from 是 to 的前置：前驱边 + 自动推导后继边
                    prerequisitesMap.get(to.getKnowledgeId()).add(from.getKnowledgeId());
                    successorsMap.get(from.getKnowledgeId()).add(to.getKnowledgeId());
                    edgeCount++;
                } else if ("RELATED".equals(relation)) {
                    // 关联边双向记录
                    relatedMap.get(from.getKnowledgeId()).add(to.getKnowledgeId());
                    relatedMap.get(to.getKnowledgeId()).add(from.getKnowledgeId());
                    edgeCount++;
                }
            }
        }

        // 写回数据库：更新关系字段 + 推导 parentId（唯一前驱即父节点）
        int updated = 0;
        for (KnowledgeGraph kg : all) {
            String id = kg.getKnowledgeId();
            kg.setPrerequisites(toJson(prerequisitesMap.get(id)));
            kg.setSuccessors(toJson(successorsMap.get(id)));
            kg.setRelated(toJson(relatedMap.get(id)));

            LinkedHashSet<String> pres = prerequisitesMap.get(id);
            if (pres.size() == 1) {
                String onlyPre = pres.iterator().next();
                if (byId.containsKey(onlyPre)) kg.setParentId(onlyPre);
            }
            kgService.updateKnowledge(kg);
            updated++;
        }

        String message = String.format("共 %d 个节点，AI 推断出 %d 条有效边，更新 %d 个节点，%d 批次调用失败",
                all.size(), edgeCount, updated, failedBatches);
        log.info(message);
        return summary(all.size(), edgeCount, failedBatches, message);
    }

    /**
     * 第三步：将题目关联到图谱节点
     * 匹配策略：精确名称 -> 文本包含；匹配成功写入 question_bank.knowledge_graph_id
     * knowledge_graph_id 列已由 studyhelper.sql 建表脚本提供（question_bank 表定义中包含该列），
     * 这里的 try-catch 仅作双保险：即使持久化失败也返回映射结果
     */
    public Map<String, Object> linkQuestionsToGraph() {
        List<KnowledgeGraph> all = kgService.getAll();
        List<QuestionBank> questions = questionBankMapper.selectAll();
        if (all.isEmpty() || questions.isEmpty()) {
            return summary(0, 0, 0, "图谱或题库为空");
        }

        // 按名称长度降序排列，优先精确长名匹配，避免"时态"抢先匹配"完成时态"
        List<KnowledgeGraph> sorted = all.stream()
                .filter(k -> k.getKnowledgeName() != null)
                .sorted((a, b) -> b.getKnowledgeName().length() - a.getKnowledgeName().length())
                .collect(Collectors.toList());

        Map<String, String> linked = new LinkedHashMap<>();   // questionId -> knowledgeId
        List<String> unmatched = new ArrayList<>();
        boolean persistFailed = false;

        for (QuestionBank q : questions) {
            String point = cleanName(q.getKnowledgePoint());
            String kgId = matchKnowledge(point, sorted);
            if (kgId == null) {
                unmatched.add(point + " (#" + q.getId() + ")");
                continue;
            }
            linked.put(String.valueOf(q.getId()), kgId);
            if (!persistFailed) {
                try {
                    questionBankMapper.updateKnowledgeGraphId(q.getId(), kgId);
                } catch (Exception e) {
                    persistFailed = true;
                    log.warn("题目关联持久化失败（可能缺少 knowledge_graph_id 列）：{}", e.getMessage());
                }
            }
        }

        Map<String, Object> report = summary(questions.size(), linked.size(), unmatched.size(),
                String.format("共 %d 题，成功关联 %d 题，未匹配 %d 题", questions.size(), linked.size(), unmatched.size()));
        report.put("linkedQuestions", linked);
        report.put("unmatched", unmatched);
        if (persistFailed) {
            report.put("warning", "映射结果已生成但未持久化：请检查 question_bank 表结构或数据库权限");
        }
        return report;
    }

    // ==================== Prompt 构建 ====================

    private String buildExtractPrompt(List<String> points) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是一名英语教学专家，负责维护英语知识图谱。请将下面这些来自题库的原始知识点标签进行标准化处理。\n\n");
        sb.append("【原始知识点】\n");
        for (String p : points) {
            sb.append("- ").append(p).append("\n");
        }
        sb.append("\n【处理要求】\n");
        sb.append("1. 归并同义表达：如\"一般过去式\"和\"一般过去时\"合并为一个标准名称\n");
        sb.append("2. 为每个知识点分类，type 只能是：GRAMMAR（语法）/ VOCABULARY（词汇）/ SKILL（题型技巧）/ STRATEGY（备考策略）\n");
        sb.append("3. 难度 difficulty 取 1-5，estimatedHours 为预计学习小时数（0.5-30）\n");
        sb.append("4. description 用一句话中文说明该知识点\n");
        sb.append("5. 输出数量可以少于输入（同义合并），但不要发明输入中没有的知识点\n");
        sb.append("6. 严格输出 JSON 数组，不要任何额外文字\n\n");
        sb.append("【输出格式】\n");
        sb.append("[\n");
        sb.append("  {\"name\": \"一般过去时\", \"type\": \"GRAMMAR\", \"difficulty\": 2, \"estimatedHours\": 1.5, \"description\": \"表示过去发生的动作或状态的基本时态\"}\n");
        sb.append("]\n");
        return sb.toString();
    }

    private String buildRelationPrompt(List<String> points) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是一名英语教学专家，负责构建英语知识图谱的依赖关系。请分析以下知识点之间的学习顺序关系和关联关系。\n\n");
        sb.append("【知识点】\n");
        for (String p : points) {
            sb.append("- ").append(p).append("\n");
        }
        sb.append("\n【关系类型】\n");
        sb.append("- PREREQUISITE：必须先学 from 才能学 to（如：一般现在时 -> 一般过去时）\n");
        sb.append("- RELATED：内容相关但无先后顺序（如：被动语态 <-> 时态）\n\n");
        sb.append("【要求】\n");
        sb.append("1. from 和 to 必须严格使用上面列表中的原始名称\n");
        sb.append("2. 只输出确定性高的关系，宁缺毋滥\n");
        sb.append("3. 严格输出 JSON，不要任何额外文字\n\n");
        sb.append("【输出格式】\n");
        sb.append("{\"edges\": [\n");
        sb.append("  {\"from\": \"一般现在时\", \"to\": \"一般过去时\", \"relation\": \"PREREQUISITE\"},\n");
        sb.append("  {\"from\": \"被动语态\", \"to\": \"时态\", \"relation\": \"RELATED\"}\n");
        sb.append("]}\n");
        return sb.toString();
    }

    // ==================== 解析 ====================

    private List<KnowledgeGraph> parseExtractResult(String content) {
        List<KnowledgeGraph> result = new ArrayList<>();
        try {
            JSONArray arr = JSON.parseArray(stripMarkdown(content));
            for (int i = 0; i < arr.size(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                KnowledgeGraph kg = new KnowledgeGraph();
                kg.setKnowledgeName(obj.getString("name"));

                String type = obj.getString("type");
                kg.setKnowledgeType(VALID_TYPES.contains(type) ? type : "SKILL");

                Integer difficulty = obj.getInteger("difficulty");
                kg.setDifficulty(difficulty == null ? 3 : Math.max(1, Math.min(5, difficulty)));

                BigDecimal hours = obj.getBigDecimal("estimatedHours");
                kg.setEstimatedHours(hours == null ? BigDecimal.ONE : hours);

                kg.setDescription(obj.getString("description"));
                if (kg.getKnowledgeName() != null) {
                    result.add(kg);
                }
            }
        } catch (Exception e) {
            log.error("解析AI知识点抽取结果失败: {}", e.getMessage());
        }
        return result;
    }

    private JSONArray parseEdges(String content) {
        try {
            JSONObject obj = JSON.parseObject(stripMarkdown(content));
            JSONArray edges = obj.getJSONArray("edges");
            return edges != null ? edges : new JSONArray();
        } catch (Exception e) {
            log.error("解析AI关系推断结果失败: {}", e.getMessage());
            return new JSONArray();
        }
    }

    private String stripMarkdown(String content) {
        return content.replace("```json", "").replace("```", "").trim();
    }

    // ==================== 工具方法 ====================

    private String cleanName(String raw) {
        if (raw == null) return "";
        return raw.replace("知识点：", "").replace("知识点:", "")
                .replace("（", "(").split("\\(")[0]
                .trim();
    }

    private Map<String, KnowledgeGraph> buildNameIndex(List<KnowledgeGraph> nodes) {
        return nodes.stream()
                .filter(k -> k.getKnowledgeName() != null)
                .collect(Collectors.toMap(k -> k.getKnowledgeName(), k -> k, (a, b) -> a,
                        LinkedHashMap::new));
    }

    /** 从现有节点解析每种类型已用的最大序号，保证新生成的 knowledgeId 不冲突 */
    private Map<String, Integer> initTypeSequence(Collection<KnowledgeGraph> nodes) {
        Map<String, Integer> seq = new HashMap<>();
        for (String type : VALID_TYPES) {
            seq.put(type, 0);
        }
        for (KnowledgeGraph kg : nodes) {
            String id = kg.getKnowledgeId();
            if (id == null || kg.getKnowledgeType() == null) continue;
            int idx = id.lastIndexOf('_');
            if (idx > 0 && id.length() > idx + 1) {
                try {
                    int n = Integer.parseInt(id.substring(idx + 1));
                    seq.merge(kg.getKnowledgeType(), n, Math::max);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return seq;
    }

    private String nextKnowledgeId(Map<String, Integer> typeSeq, String type) {
        String safeType = VALID_TYPES.contains(type) ? type : "SKILL";
        int next = typeSeq.merge(safeType, 1, Integer::sum);
        return String.format("KG_%s_%03d", safeType, next);
    }

    private List<String> parseIds(String json) {
        if (json == null || json.isBlank() || "[]".equals(json.trim())) return new ArrayList<>();
        try {
            return JSON.parseArray(json).toJavaList(String.class);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private String toJson(Set<String> set) {
        return JSON.toJSONString(set == null ? List.of() : new ArrayList<>(set));
    }

    /** 匹配策略：精确名称优先，其次双向文本包含 */
    private String matchKnowledge(String point, List<KnowledgeGraph> sorted) {
        if (point.isEmpty()) return null;
        for (KnowledgeGraph kg : sorted) {
            if (kg.getKnowledgeName().equals(point)) return kg.getKnowledgeId();
        }
        for (KnowledgeGraph kg : sorted) {
            String name = kg.getKnowledgeName();
            if (point.contains(name) || name.contains(point)) return kg.getKnowledgeId();
        }
        return null;
    }

    private <T> List<List<T>> partition(List<T> list, int size) {
        List<List<T>> parts = new ArrayList<>();
        for (int i = 0; i < list.size(); i += size) {
            parts.add(list.subList(i, Math.min(i + size, list.size())));
        }
        return parts;
    }

    private Map<String, Object> summary(int total, int success, int failed, String message) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("total", total);
        map.put("success", success);
        map.put("failed", failed);
        map.put("message", message);
        return map;
    }
}
