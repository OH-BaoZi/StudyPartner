package demo16.backend.dto;

import lombok.Data;

@Data
public class TaskQueryDTO {
    private Long planId;
    private String taskType;    //分区类型
    private Integer weekNumber; //可选：按周过滤
    private Integer dayNumber;  //可选：按日过滤
    private String status;      //可选：按状态过滤 PENDING/IN_PROGRESS/COMPLETED
}