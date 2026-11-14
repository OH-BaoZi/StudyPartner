package demo16.backend.service.learning;

import demo16.backend.entity.KnowledgeGraph;
import demo16.backend.mapper.KnowledgeGraphMapper;
import demo16.backend.util.KnowledgeNodeMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
@RequiredArgsConstructor
public class QuestionKnowledgeService {
    private final KnowledgeGraphMapper graph;

    public KnowledgeGraph resolve(String hint, String type) {
        List<KnowledgeGraph> all = graph.selectAll();
        List<KnowledgeGraph> candidates = all.stream().filter(k -> compatible(k, type)).toList();
        if (hint != null) {
            var exact = candidates.stream().filter(k -> hint.equals(k.getKnowledgeId()) || hint.equals(k.getKnowledgeName())).findFirst();
            if (exact.isPresent()) return exact.get();
            List<KnowledgeGraph> matched = KnowledgeNodeMatcher.matchNodes(candidates, List.of(hint));
            if (!matched.isEmpty()) return matched.get(0);
        }
        String broad = switch (Objects.toString(type, "")) {
            case "LISTENING" -> "听力技巧"; case "READING" -> "阅读理解技巧";
            case "VOCABULARY" -> "四级核心词汇"; case "SPEAKING" -> "口语表达";
            case "WRITING", "TRANSLATION" -> "写作技巧"; default -> null;
        };
        return broad == null ? null : candidates.stream().filter(k -> broad.equals(k.getKnowledgeName())).findFirst().orElse(null);
    }

    private boolean compatible(KnowledgeGraph node, String type) {
        if (type == null) return true;
        return switch (type) {
            case "GRAMMAR" -> type.equals(node.getKnowledgeType());
            case "VOCABULARY" -> type.equals(node.getKnowledgeType()) || "名词复数".equals(node.getKnowledgeName()) || "词形变化".equals(node.getKnowledgeName());
            case "LISTENING" -> node.getKnowledgeName().contains("听力");
            case "READING" -> node.getKnowledgeName().contains("阅读") || node.getKnowledgeName().contains("选词填空");
            case "SPEAKING" -> node.getKnowledgeName().contains("口语");
            case "WRITING", "TRANSLATION" -> node.getKnowledgeName().contains("写作");
            default -> true;
        };
    }
}
