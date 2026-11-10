package demo16.backend.service;

import demo16.backend.agent.AgentContext;
import demo16.backend.agent.AgentOrchestrator;
import demo16.backend.dto.ChatResponseDTO;
import demo16.backend.service.impl.ChatServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChatCitationsTest {
    @Test
    void repeatedMaterialRetainsEveryOriginalCitationNumber() {
        AgentContext context = new AgentContext("student", "session");
        context.record("search_materials", 1, true, "first search");
        context.attachDetailToLastInvocation(Map.of("citations", List.of(
                Map.of("index", 1, "id", 10L, "title", "M10", "snippet", "first excerpt"))));
        context.record("search_materials", 1, true, "second search");
        context.attachDetailToLastInvocation(Map.of("citations", List.of(
                Map.of("index", 2, "id", 10L, "title", "M10", "snippet", "second excerpt"),
                Map.of("index", 3, "id", 11L, "title", "M11", "snippet", "third excerpt"),
                Map.of("index", 3, "id", 12L),
                Map.of("index", 0, "id", 13L))));
        List<ChatResponseDTO.CitationItem> citations = ReflectionTestUtils.invokeMethod(
                new ChatServiceImpl(), "aggregateCitations",
                AgentOrchestrator.AgentResult.success("facts [1][2][3]", context, 2));
        assertEquals(List.of(1, 2, 3), citations.stream().map(ChatResponseDTO.CitationItem::getIndex).toList());
        assertEquals(List.of(10L, 10L, 11L), citations.stream().map(ChatResponseDTO.CitationItem::getId).toList());
        assertEquals(List.of("first excerpt", "second excerpt", "third excerpt"),
                citations.stream().map(ChatResponseDTO.CitationItem::getSnippet).toList());
    }
}
