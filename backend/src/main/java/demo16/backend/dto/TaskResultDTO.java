package demo16.backend.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class TaskResultDTO {
    private Long taskId;
    private String practiceId;
    private String taskType;
    private String taskTitle;
    private Object material;                        //学习材料（单词列表/文章/音频等）
    private List<Map<String, Object>> questions;    //题目
    private Integer estimatedMinutes;
    private String instruction;                     //学习指引
}
