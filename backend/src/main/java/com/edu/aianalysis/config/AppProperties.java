package com.edu.aianalysis.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String uploadDir = "./uploads/certificates";
    /** 可选：批量证书素材目录，按文件名与导入记录匹配 */
    private String certificateAssetsDir = "./uploads/certificate-assets";
    private String corsOrigins = "http://localhost:5173";
}
