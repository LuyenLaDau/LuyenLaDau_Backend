package com.luyenladau.integration.cloudinary;

import com.luyenladau.domain.evaluation.dto.CvPresignUploadResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;

@Slf4j
@Service
public class CloudinaryService {

    @Value("${cloudinary.cloud-name:}")
    private String cloudName;

    @Value("${cloudinary.api-key:}")
    private String apiKey;

    @Value("${cloudinary.api-secret:}")
    private String apiSecret;

    @Value("${cloudinary.folder:cv_evaluations}")
    private String folder;

    public boolean isConfigured() {
        return cloudName != null && !cloudName.isBlank()
                && apiKey != null && !apiKey.isBlank()
                && apiSecret != null && !apiSecret.isBlank();
    }

    public CvPresignUploadResponse generatePresignedUpload() {
        if (!isConfigured()) {
            log.warn("Cloudinary credentials are not fully configured in application.yml/.env");
            return CvPresignUploadResponse.builder()
                    .cloudName(cloudName != null ? cloudName : "")
                    .apiKey("")
                    .timestamp(System.currentTimeMillis() / 1000)
                    .signature("")
                    .folder(folder != null ? folder : "cv_evaluations")
                    .uploadUrl("")
                    .configured(false)
                    .build();
        }

        long timestamp = System.currentTimeMillis() / 1000;
        Map<String, Object> paramsToSign = new TreeMap<>();
        paramsToSign.put("folder", folder);
        paramsToSign.put("timestamp", timestamp);

        // Build string to sign: key1=val1&key2=val2... + apiSecret
        StringBuilder toSign = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, Object> entry : paramsToSign.entrySet()) {
            if (!first) {
                toSign.append("&");
            }
            toSign.append(entry.getKey()).append("=").append(entry.getValue());
            first = false;
        }
        toSign.append(apiSecret);

        String signature = sha1Hex(toSign.toString());
        String uploadUrl = String.format("https://api.cloudinary.com/v1_1/%s/auto/upload", cloudName);

        return CvPresignUploadResponse.builder()
                .cloudName(cloudName)
                .apiKey(apiKey)
                .timestamp(timestamp)
                .signature(signature)
                .folder(folder)
                .uploadUrl(uploadUrl)
                .configured(true)
                .build();
    }

    private String sha1Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("Lỗi khi tạo mã ký SHA-1 cho Cloudinary", e);
        }
    }
}
