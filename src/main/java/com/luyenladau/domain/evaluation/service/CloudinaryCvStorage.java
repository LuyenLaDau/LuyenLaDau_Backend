package com.luyenladau.domain.evaluation.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class CloudinaryCvStorage {
    private final RestClient client;
    private final String cloud, key, secret, folder;

    @Autowired
    public CloudinaryCvStorage(@Value("${cloudinary.cloud-name:}") String cloud,
            @Value("${cloudinary.api-key:}") String key, @Value("${cloudinary.api-secret:}") String secret,
            @Value("${cloudinary.folder:cv_evaluations}") String folder) {
        this(client(), cloud, key, secret, folder);
    }

    CloudinaryCvStorage(RestClient client, String cloud, String key, String secret, String folder) {
        this.client = client; this.cloud = cloud; this.key = key; this.secret = secret; this.folder = folder;
    }

    private static RestClient client() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000); factory.setReadTimeout(20000);
        return RestClient.builder().requestFactory(factory).build();
    }

    public Optional<String> uploadTrial(UUID id, String fileName, byte[] bytes) {
        if (cloud.isBlank() || key.isBlank() || secret.isBlank()) return Optional.empty();
        String extension = fileName.toLowerCase(Locale.ROOT).endsWith(".pdf") ? ".pdf" : ".docx";
        String publicId = folder + "/trials/" + id + extension;
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        String parameters = "overwrite=false&public_id=" + publicId + "&timestamp=" + timestamp + "&type=authenticated";
        String signature;
        try { signature = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1")
                .digest((parameters + secret).getBytes(StandardCharsets.UTF_8))); }
        catch (Exception error) { throw new IllegalStateException("Cannot sign document upload"); }
        var body = new LinkedMultiValueMap<String, Object>();
        body.add("file", new ByteArrayResource(bytes) { @Override public String getFilename() { return id + extension; } });
        body.add("public_id", publicId); body.add("timestamp", timestamp); body.add("type", "authenticated");
        body.add("overwrite", "false"); body.add("api_key", key); body.add("signature", signature);
        JsonNode response = client.post().uri("https://api.cloudinary.com/v1_1/{cloud}/raw/upload", cloud)
                .contentType(MediaType.MULTIPART_FORM_DATA).body(body).retrieve().body(JsonNode.class);
        String url = response == null ? "" : response.path("secure_url").asText();
        if (!url.startsWith("https://res.cloudinary.com/" + cloud + "/raw/authenticated/"))
            throw new IllegalStateException("Invalid document storage response");
        return Optional.of(url);
    }
}
