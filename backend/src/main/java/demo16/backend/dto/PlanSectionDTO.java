package demo16.backend.dto;

import lombok.Data;

@Data
public class PlanSectionDTO {
    private String taskType;         //VOCABULARY/LISTENING/READING/SPEAKING/GRAMMAR
    private String sectionName;      //背单词/听力训练/阅读理解/口语陪练/语法练习
    private Integer totalCount;      //该分区任务总数
    private Integer completedCount;  //已完成数
    private Integer inProgressCount; //进行中数
    private Integer pendingCount;    //待开始数
    private Integer progress;        //完成进度 0-100
}