package com.edu.aianalysis.module.internship.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.edu.aianalysis.common.PageResult;
import com.edu.aianalysis.module.internship.dto.InternshipQueryRequest;
import com.edu.aianalysis.module.internship.dto.InternshipRecordResponse;
import com.edu.aianalysis.module.internship.entity.InternshipRecord;
import com.edu.aianalysis.module.internship.mapper.InternshipRecordMapper;
import com.edu.aianalysis.module.internship.util.GradeNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class InternshipRecordService {

    private final InternshipRecordMapper recordMapper;

    public PageResult<InternshipRecordResponse> listPage(InternshipQueryRequest query) {
        int pageNum = query.getPageNum() != null && query.getPageNum() > 0 ? query.getPageNum() : 1;
        int pageSize = query.getPageSize() != null && query.getPageSize() > 0 ? query.getPageSize() : 20;
        pageSize = Math.min(pageSize, 200);

        Page<InternshipRecord> page = new Page<>(pageNum, pageSize);
        recordMapper.selectPage(page, buildWrapper(query));

        List<InternshipRecordResponse> records = page.getRecords().stream()
                .map(this::toResponse)
                .toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public List<InternshipRecord> listEntities(InternshipQueryRequest query) {
        return recordMapper.selectList(buildWrapper(query));
    }

    LambdaQueryWrapper<InternshipRecord> buildWrapper(InternshipQueryRequest query) {
        LambdaQueryWrapper<InternshipRecord> wrapper = new LambdaQueryWrapper<>();
        if (notBlank(query.getSemester())) {
            wrapper.eq(InternshipRecord::getSemester, query.getSemester());
        }
        if (notBlank(query.getMajor())) {
            wrapper.eq(InternshipRecord::getMajor, query.getMajor());
        }
        if (notBlank(query.getGrade())) {
            List<String> variants = GradeNormalizer.matchVariants(query.getGrade());
            if (variants.isEmpty()) {
                wrapper.eq(InternshipRecord::getGrade, query.getGrade());
            } else {
                wrapper.in(InternshipRecord::getGrade, variants);
            }
        }
        if (notBlank(query.getInternshipType())) {
            wrapper.eq(InternshipRecord::getInternshipType, query.getInternshipType());
        }
        if (notBlank(query.getStudentName())) {
            wrapper.like(InternshipRecord::getStudentName, query.getStudentName());
        }
        if (notBlank(query.getStudentId())) {
            wrapper.like(InternshipRecord::getStudentId, query.getStudentId());
        }
        wrapper.orderByDesc(InternshipRecord::getId);
        return wrapper;
    }

    private InternshipRecordResponse toResponse(InternshipRecord record) {
        InternshipRecordResponse response = new InternshipRecordResponse();
        BeanUtils.copyProperties(record, response);
        if (record.getGrade() != null && !record.getGrade().isBlank()) {
            response.setGrade(GradeNormalizer.normalizeOptional(record.getGrade()));
        }
        return response;
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
