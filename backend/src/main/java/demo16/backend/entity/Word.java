package demo16.backend.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 单词库表
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Word {
    private Long id;
    private String word;
    private String phonetic;
    private String translation;
    private String partOfSpeech; // noun/verb/adj/adv...
    private String examples; // JSON类型
    private String synonyms; // JSON类型
    private String antonyms; // JSON类型
    private Integer difficulty; // 1-5
    private String category; // CET4/CET6/IELTS/TOEFL/K12
    private LocalDateTime createdAt;
}