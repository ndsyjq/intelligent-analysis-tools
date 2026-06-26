package com.edu.aianalysis.module.competition.dto;

import lombok.Data;

import java.util.List;

@Data
public class BatchRecognizeRequest {

    /** 仅处理指定年度，空则全部 */
    private String year;
    /** 跳过已有识别结果的记录，默认 true */
    private Boolean skipRecognized = true;
    /** 仅处理指定记录 ID（如批量上传后仅识别本批关联的记录） */
    private List<Long> awardIds;
}
