package com.edu.aianalysis.module.internship.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.edu.aianalysis.common.PageResult;
import com.edu.aianalysis.module.internship.dto.ImportErrorQueryRequest;
import com.edu.aianalysis.module.internship.dto.InternshipImportErrorResponse;
import com.edu.aianalysis.module.internship.dto.InternshipImportResult;
import com.edu.aianalysis.module.internship.entity.InternshipImportError;
import com.edu.aianalysis.module.internship.mapper.InternshipImportErrorMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class InternshipImportErrorService {

    private final InternshipImportErrorMapper errorMapper;

    public void saveErrors(String batchId, String sourceFile, List<InternshipImportResult.ImportRowError> errors) {
        if (errors == null || errors.isEmpty()) {
            return;
        }
        for (InternshipImportResult.ImportRowError error : errors) {
            InternshipImportError entity = new InternshipImportError();
            entity.setImportBatchId(batchId);
            entity.setSourceFile(sourceFile);
            entity.setRowNum(error.getRowNum());
            entity.setStudentId(error.getStudentId());
            entity.setStudentName(error.getStudentName());
            entity.setErrorMessage(error.getMessage());
            errorMapper.insert(entity);
        }
    }

    public PageResult<InternshipImportErrorResponse> listPage(ImportErrorQueryRequest query) {
        int pageNum = query.getPageNum() != null && query.getPageNum() > 0 ? query.getPageNum() : 1;
        int pageSize = query.getPageSize() != null && query.getPageSize() > 0 ? query.getPageSize() : 20;
        pageSize = Math.min(pageSize, 200);

        LambdaQueryWrapper<InternshipImportError> wrapper = new LambdaQueryWrapper<>();
        if (notBlank(query.getBatchId())) {
            wrapper.eq(InternshipImportError::getImportBatchId, query.getBatchId());
        }
        if (notBlank(query.getStudentId())) {
            wrapper.like(InternshipImportError::getStudentId, query.getStudentId());
        }
        if (notBlank(query.getStudentName())) {
            wrapper.like(InternshipImportError::getStudentName, query.getStudentName());
        }
        wrapper.orderByDesc(InternshipImportError::getId);

        Page<InternshipImportError> page = new Page<>(pageNum, pageSize);
        errorMapper.selectPage(page, wrapper);

        List<InternshipImportErrorResponse> records = page.getRecords().stream()
                .map(this::toResponse)
                .toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    private InternshipImportErrorResponse toResponse(InternshipImportError entity) {
        InternshipImportErrorResponse response = new InternshipImportErrorResponse();
        BeanUtils.copyProperties(entity, response);
        return response;
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
