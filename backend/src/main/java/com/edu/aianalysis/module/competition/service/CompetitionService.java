package com.edu.aianalysis.module.competition.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.edu.aianalysis.common.BusinessException;
import com.edu.aianalysis.common.PageResult;
import com.edu.aianalysis.config.AppProperties;
import com.edu.aianalysis.module.competition.dto.*;
import com.edu.aianalysis.module.competition.entity.CompetitionAward;
import com.edu.aianalysis.module.competition.mapper.CompetitionAwardMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CompetitionService {

    private final CompetitionAwardMapper awardMapper;
    private final CertificateRecognitionService recognitionService;
    private final CertificateCompareService compareService;
    private final AppProperties appProperties;

    public PageResult<AwardResponse> list(AwardQueryRequest query) {
        int pageNum = query.getPageNum() != null && query.getPageNum() > 0 ? query.getPageNum() : 1;
        int pageSize = query.getPageSize() != null && query.getPageSize() > 0 ? query.getPageSize() : 20;
        pageSize = Math.min(pageSize, 200);

        LambdaQueryWrapper<CompetitionAward> wrapper = buildListWrapper(query);
        wrapper.orderByDesc(CompetitionAward::getId);

        Page<CompetitionAward> page = new Page<>(pageNum, pageSize);
        awardMapper.selectPage(page, wrapper);

        List<AwardResponse> records = page.getRecords().stream().map(this::toResponse).toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    private LambdaQueryWrapper<CompetitionAward> buildListWrapper(AwardQueryRequest query) {
        LambdaQueryWrapper<CompetitionAward> wrapper = new LambdaQueryWrapper<>();
        if (notBlank(query.getYear())) {
            wrapper.eq(CompetitionAward::getYear, query.getYear());
        }
        if (notBlank(query.getStudentName())) {
            wrapper.like(CompetitionAward::getStudentName, query.getStudentName());
        }
        if (notBlank(query.getStudentId())) {
            wrapper.like(CompetitionAward::getStudentId, query.getStudentId());
        }
        if (notBlank(query.getCompetitionName())) {
            wrapper.like(CompetitionAward::getCompetitionName, query.getCompetitionName());
        }
        if (notBlank(query.getStatus())) {
            wrapper.eq(CompetitionAward::getStatus, query.getStatus());
        }
        return wrapper;
    }

    public AwardResponse getById(Long id) {
        return toResponse(requireAward(id));
    }

    public AwardResponse create(AwardCreateRequest request) {
        CompetitionAward award = new CompetitionAward();
        BeanUtils.copyProperties(request, award);
        award.setStatus("pending");
        if (award.getIsTeam() == null) {
            award.setIsTeam(false);
        }
        if (award.getIsMainMember() == null) {
            award.setIsMainMember(true);
        }
        awardMapper.insert(award);
        return toResponse(award);
    }

    public AwardResponse saveMaterial(Long id, MaterialSaveRequest request) {
        CompetitionAward award = requireAward(id);
        copyMaterial(award, request);
        awardMapper.updateById(award);
        return toResponse(award);
    }

    public AwardResponse uploadCertificate(Long id, MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择证明材料文件");
        }
        CompetitionAward award = requireAward(id);
        String path = recognitionService.saveCertificate(award, file);
        award.setCertificateFilePath(path);
        award.setCertificateFileName(file.getOriginalFilename());
        awardMapper.updateById(award);
        return toResponse(award);
    }

    public ResponseEntity<Resource> viewCertificate(Long id) {
        CompetitionAward award = requireAward(id);
        File file = resolveCertificateFile(award);
        if (file == null) {
            if (notBlank(award.getCertificateFileName())) {
                throw new BusinessException("仅导入了证书文件名，请重新上传证书文件或批量上传证书素材");
            }
            throw new BusinessException("暂无证明材料");
        }

        String fileName = award.getCertificateFileName() != null ? award.getCertificateFileName() : file.getName();
        MediaType mediaType = resolveMediaType(fileName);
        String encodedName = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + encodedName)
                .body(new FileSystemResource(file));
    }

    public CertificateBatchUploadResult batchUploadCertificates(MultipartFile[] files) throws IOException {
        if (files == null || files.length == 0) {
            throw new BusinessException("请选择证书文件");
        }
        if (files.length > 20) {
            throw new BusinessException("每次最多上传 20 张证书，请分批上传");
        }
        int totalFiles = 0;
        int matchedCount = 0;
        Set<Long> matchedAwardIds = new LinkedHashSet<>();
        List<String> unmatchedFiles = new ArrayList<>();

        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            totalFiles++;
            String name = normalizeFileName(file.getOriginalFilename());
            if (name == null || name.isBlank()) {
                unmatchedFiles.add("(无名文件)");
                continue;
            }

            List<CompetitionAward> awards = findAwardsByCertificateFileName(name);
            if (awards.isEmpty()) {
                unmatchedFiles.add(name);
                continue;
            }

            String savedPath = null;
            for (CompetitionAward award : awards) {
                if (savedPath == null) {
                    savedPath = recognitionService.saveCertificate(award, file);
                }
                award.setCertificateFilePath(savedPath);
                award.setCertificateFileName(name);
                awardMapper.updateById(award);
                matchedAwardIds.add(award.getId());
                matchedCount++;
            }
        }

        if (totalFiles == 0) {
            throw new BusinessException("请选择证书文件");
        }

        return CertificateBatchUploadResult.builder()
                .totalFiles(totalFiles)
                .matchedCount(matchedCount)
                .unmatchedCount(unmatchedFiles.size())
                .unmatchedFiles(unmatchedFiles)
                .matchedAwardIds(new ArrayList<>(matchedAwardIds))
                .build();
    }

    private List<CompetitionAward> findAwardsByCertificateFileName(String fileName) {
        String normalized = normalizeFileName(fileName);
        if (normalized == null || normalized.isBlank()) {
            return List.of();
        }
        List<CompetitionAward> direct = awardMapper.selectList(
                new LambdaQueryWrapper<CompetitionAward>()
                        .apply("LOWER(certificate_file_name) = {0}", normalized.toLowerCase()));
        if (!direct.isEmpty()) {
            return direct;
        }
        return awardMapper.selectList(
                new LambdaQueryWrapper<CompetitionAward>()
                        .isNotNull(CompetitionAward::getCertificateFileName)
                        .ne(CompetitionAward::getCertificateFileName, "")
                        .like(CompetitionAward::getCertificateFileName, normalized))
                .stream()
                .filter(a -> normalized.equalsIgnoreCase(normalizeFileName(a.getCertificateFileName())))
                .toList();
    }

    private String normalizeFileName(String name) {
        if (name == null) {
            return null;
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            return trimmed;
        }
        int slash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        return slash >= 0 ? trimmed.substring(slash + 1) : trimmed;
    }

    private File resolveCertificateFile(CompetitionAward award) {
        if (notBlank(award.getCertificateFilePath())) {
            File file = new File(award.getCertificateFilePath());
            if (file.exists() && file.isFile()) {
                return file;
            }
        }

        String fileName = award.getCertificateFileName();
        if (!notBlank(fileName)) {
            return null;
        }

        File fromAssets = new File(appProperties.getCertificateAssetsDir(), fileName);
        if (fromAssets.exists() && fromAssets.isFile()) {
            persistCertificatePath(award, fromAssets.getAbsolutePath());
            return fromAssets;
        }

        File fromUploadDir = findInUploadDir(fileName);
        if (fromUploadDir != null) {
            persistCertificatePath(award, fromUploadDir.getAbsolutePath());
            return fromUploadDir;
        }

        return null;
    }

    private File findInUploadDir(String fileName) {
        Path uploadDir = Path.of(appProperties.getUploadDir());
        if (!Files.isDirectory(uploadDir)) {
            return null;
        }
        try (var stream = Files.list(uploadDir)) {
            return stream
                    .filter(Files::isRegularFile)
                    .map(Path::toFile)
                    .filter(f -> f.getName().equals(fileName) || f.getName().endsWith("_" + fileName))
                    .findFirst()
                    .orElse(null);
        } catch (IOException ex) {
            return null;
        }
    }

    private void persistCertificatePath(CompetitionAward award, String path) {
        if (path.equals(award.getCertificateFilePath())) {
            return;
        }
        award.setCertificateFilePath(path);
        awardMapper.updateById(award);
    }

    private boolean isCertificateAvailable(CompetitionAward award) {
        return resolveCertificateFile(award) != null;
    }

    private MediaType resolveMediaType(String fileName) {
        String lower = fileName == null ? "" : fileName.toLowerCase();
        if (lower.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        }
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return MediaType.IMAGE_JPEG;
        }
        if (lower.endsWith(".pdf")) {
            return MediaType.APPLICATION_PDF;
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }

    public VerifyResponse recognize(Long id, MultipartFile file) throws Exception {
        CompetitionAward award = requireAward(id);

        if (file != null && !file.isEmpty()) {
            String path = recognitionService.saveCertificate(award, file);
            award.setCertificateFilePath(path);
            award.setCertificateFileName(file.getOriginalFilename());
            awardMapper.updateById(award);
        } else if (resolveCertificateFile(award) == null && award.getCertificateFileName() == null) {
            throw new BusinessException("请先上传证明材料");
        }

        return recognizeExisting(id);
    }

    public VerifyResponse recognizeExisting(Long id) {
        CompetitionAward award = requireAward(id);
        File certFile = resolveCertificateFile(award);
        if (certFile == null) {
            throw new BusinessException("请先上传证明材料");
        }

        var reused = recognitionService.tryReuseSiblingExtraction(award);
        VerifyResponse verify = reused.orElseGet(() ->
                recognitionService.recognize(award, certFile, award.getCertificateFileName()));
        award.setStatus(compareService.hasDiff(verify.getCompareItems()) ? "diff" : "passed");
        awardMapper.updateById(award);
        return verify;
    }

    public BatchRecognizeCandidatesResponse listRecognizeCandidates(BatchRecognizeRequest request) {
        BatchRecognizeRequest req = request != null ? request : new BatchRecognizeRequest();
        boolean skipRecognized = req.getSkipRecognized() == null || req.getSkipRecognized();

        LambdaQueryWrapper<CompetitionAward> wrapper = new LambdaQueryWrapper<>();
        if (req.getAwardIds() != null && !req.getAwardIds().isEmpty()) {
            wrapper.in(CompetitionAward::getId, req.getAwardIds());
        } else if (notBlank(req.getYear())) {
            wrapper.eq(CompetitionAward::getYear, req.getYear());
        }
        wrapper.orderByAsc(CompetitionAward::getId);

        List<Long> awardIds = new ArrayList<>();
        for (CompetitionAward award : awardMapper.selectList(wrapper)) {
            if (resolveCertificateFile(award) == null) {
                continue;
            }
            if (skipRecognized && recognitionService.hasExtraction(award.getId())) {
                continue;
            }
            awardIds.add(award.getId());
        }

        return BatchRecognizeCandidatesResponse.builder()
                .total(awardIds.size())
                .awardIds(awardIds)
                .build();
    }

    public VerifyResponse getVerify(Long id) {
        return recognitionService.getVerifyResult(id);
    }

    public AuditStatsResponse stats() {
        List<CompetitionAward> all = awardMapper.selectList(null);
        return AuditStatsResponse.builder()
                .pending(all.stream().filter(a -> "pending".equals(a.getStatus())).count())
                .diff(all.stream().filter(a -> "diff".equals(a.getStatus())).count())
                .passed(all.stream().filter(a -> "passed".equals(a.getStatus())).count())
                .total(all.size())
                .build();
    }

    public AwardResponse audit(Long id, AuditRequest request) {
        CompetitionAward award = requireAward(id);
        switch (request.getAction()) {
            case "approve" -> award.setStatus("passed");
            case "reject" -> award.setStatus("diff");
            default -> throw new BusinessException("不支持的审核动作: " + request.getAction());
        }
        if (notBlank(request.getRemark())) {
            award.setRemark(request.getRemark());
        }
        awardMapper.updateById(award);
        return toResponse(award);
    }

    private CompetitionAward requireAward(Long id) {
        CompetitionAward award = awardMapper.selectById(id);
        if (award == null) {
            throw new BusinessException("记录不存在");
        }
        return award;
    }

    private void copyMaterial(CompetitionAward award, MaterialSaveRequest request) {
        if (request.getYear() != null) award.setYear(request.getYear());
        if (request.getCompetitionName() != null) award.setCompetitionName(request.getCompetitionName());
        if (request.getCompetitionLevel() != null) award.setCompetitionLevel(request.getCompetitionLevel());
        if (request.getWorkName() != null) award.setWorkName(request.getWorkName());
        if (request.getAwardLevel() != null) award.setAwardLevel(request.getAwardLevel());
        if (request.getAwardSemester() != null) award.setAwardSemester(request.getAwardSemester());
        if (request.getAwardDate() != null) award.setAwardDate(request.getAwardDate());
        if (request.getRewardLevel() != null) award.setRewardLevel(request.getRewardLevel());
        if (request.getInnovationPractice() != null) award.setInnovationPractice(request.getInnovationPractice());
        if (request.getRemark() != null) award.setRemark(request.getRemark());
        if (request.getIsMainMember() != null) award.setIsMainMember(request.getIsMainMember());
    }

    private AwardResponse toResponse(CompetitionAward award) {
        AwardResponse response = new AwardResponse();
        BeanUtils.copyProperties(award, response);
        response.setCertificateAvailable(isCertificateAvailable(award));
        return response;
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
