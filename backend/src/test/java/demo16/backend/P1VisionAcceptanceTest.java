package demo16.backend;

import com.alibaba.fastjson2.*;
import demo16.backend.ai.client.VisionModelClient;
import demo16.backend.ai.usage.AiUsageAudit;
import demo16.backend.service.wrong.QuestionImageValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import java.nio.file.*;
import java.time.OffsetDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="P1_VISION_TESTS", matches="true")
@SpringBootTest(properties={"jwt.secret=p1-vision-only-32-byte-secret-value", "vector.local.auto-build=false"})
class P1VisionAcceptanceTest {
    @Autowired VisionModelClient vision;
    @Autowired QuestionImageValidator validator;
    @Value("${ai.vision.model}") String model;
    @Value("${ai.vision.provider}") String provider;
    @Test void plainImageOcrRetainsVisibleQuestionForDiagnosis() throws Exception {
        Path root=Path.of(System.getenv().getOrDefault("ACCEPTANCE_OUTPUT_DIR", "../docs/evidence/p1-2026-11-10"));
        Path output=root.resolve("ocr-raw.json");
        assertFalse(Files.exists(output), "请指定新输出目录，保留既有 OCR 证据");
        byte[] bytes=Files.readAllBytes(root.resolve("vision-samples/clear.png"));
        Map<String,Object> report=new LinkedHashMap<>();
        report.put("startedAt",OffsetDateTime.now().toString());report.put("provider",provider);report.put("model",model);
        report.put("synthetic",true);report.put("sample","clear");
        long start=System.nanoTime();
        try(var audit=AiUsageAudit.open()) {
            try {
                String text=vision.extractText(Base64.getEncoder().encodeToString(bytes),"image/png");
                report.put("text",text);
                report.put("passed",text.contains("If she ___ here, she would help us.")
                        && List.of("A. is","B. were","C. will be","D. has been").stream().allMatch(text::contains));
            } catch(Exception e) {
                report.put("passed",false);report.put("errorType",e.getClass().getSimpleName());report.put("message",e.getMessage());
            }
            report.put("attempts",audit.snapshot());
        }
        report.put("elapsedMs",(System.nanoTime()-start)/1_000_000);
        Files.writeString(output,JSON.toJSONString(report,JSONWriter.Feature.PrettyFormat));
        assertEquals(true,report.get("passed"),"诊断图片 OCR 未通过，见原始记录");
    }

    @Test void fourRealVisionSamplesRetainUnknownAnswersAndFailures() throws Exception {
        Path root=Path.of(System.getenv().getOrDefault("ACCEPTANCE_OUTPUT_DIR", "../docs/evidence/p1-2026-11-10"));
        assertFalse(Files.exists(root.resolve("vision-raw.json")), "请用 ACCEPTANCE_OUTPUT_DIR 指定新目录，保留既有证据");
        List<Map<String,Object>> rows=new ArrayList<>();
        Map<String,Object> report=new LinkedHashMap<>();
        report.put("startedAt", OffsetDateTime.now().toString());report.put("model",model);report.put("provider",provider);
        report.put("synthetic",true);report.put("note","4张固定合成教学图，均无印刷标准答案；不是准确率统计");report.put("samples",rows);
        for(String sample:List.of("clear","blurred","rotated","no-question")) {
            byte[] bytes=Files.readAllBytes(root.resolve("vision-samples/"+sample+".png"));
            Map<String,Object> row=new LinkedHashMap<>();row.put("sample",sample);
            row.put("sha256",demo16.backend.service.chat.OperationRequestService.hash(Base64.getEncoder().encodeToString(bytes)));
            long start=System.nanoTime();
            try (var audit = AiUsageAudit.open()) {
                try {
                    byte[] checked=validator.validate(new MockMultipartFile("file",sample+".png","image/png",bytes));
                    JSONObject draft=vision.recognizeQuestion(Base64.getEncoder().encodeToString(checked),"image/png");
                    row.put("success",true);row.put("draft",draft);
                    row.put("unknownAnswerPreserved",draft.get("correctAnswer")==null);
                } catch(Exception e) {
                    row.put("success",false);row.put("errorType",e.getClass().getSimpleName());row.put("message",e.getMessage());
                    row.put("recognitionRejected", e instanceof IllegalStateException
                            && "未能从图片中识别出题目，请拍得更清晰一些".equals(e.getMessage()));
                }
                row.put("attempts", audit.snapshot());
            }
            boolean readable=Set.of("clear","rotated").contains(sample);
            row.put("passed", readable
                    ? Boolean.TRUE.equals(row.get("success")) && Boolean.TRUE.equals(row.get("unknownAnswerPreserved"))
                        && "If she ___ here, she would help us.".equals(((JSONObject) row.get("draft")).getString("stem"))
                        && List.of("A. is", "B. were", "C. will be", "D. has been")
                            .equals(((JSONObject) row.get("draft")).get("options"))
                    : Boolean.TRUE.equals(row.get("recognitionRejected")));
            row.put("elapsedMs",(System.nanoTime()-start)/1_000_000);rows.add(row);
            Files.writeString(root.resolve("vision-raw.json"),JSON.toJSONString(report,JSONWriter.Feature.PrettyFormat));
            // 固定间隔后进行下一个样本；不重试或掩盖供应商限流。
            if (!"no-question".equals(sample)) Thread.sleep(3000);
        }
        for(Map<String,Object> row:rows) {
            assertEquals(true,row.get("passed"),"供应商错误不能当成识别拒绝通过；原始记录："+row.get("sample"));
        }
    }
}
