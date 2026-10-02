package demo16.backend.dto;

import demo16.backend.entity.LearningPlan;
import lombok.Data;

import java.util.List;

@Data
public class PlanOverviewDTO {
    private LearningPlan plan;             //计划基本信息
    private List<PlanSectionDTO> sections; //各分区统计
    private Integer totalTasks;
    private Integer completedTasks;
    private Integer overallProgress;       //整体进度
}