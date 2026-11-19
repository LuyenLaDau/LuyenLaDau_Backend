package com.luyenladau.domain.interview.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class TranscriptionService {
    private final RestClient aiRestClient;

    public JsonNode transcribe(MultipartFile file, String language) {
        if (file.isEmpty() || file.getSize() > 10L * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Audio must contain 1 byte to 10 MiB");
        }
        if (!"vi".equals(language) && !"en".equals(language)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported interview language");
        }
        var parts = new LinkedMultiValueMap<String, Object>();
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentDisposition(ContentDisposition.formData().name("file").filename("recording.audio").build());
        parts.add("file", new HttpEntity<>(file.getResource(), headers));
        parts.add("language", language);
        try {
            var result = aiRestClient.post().uri("/stt/transcriptions")
                    .contentType(MediaType.MULTIPART_FORM_DATA).body(parts).retrieve().body(JsonNode.class);
            if (result == null || !result.path("text").isTextual()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid transcription response");
            }
            return result;
        } catch (RestClientResponseException error) {
            var status = error.getStatusCode().value();
            if (status == 429) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Transcription is busy; retry shortly");
            if (status == 422 || status == 413) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Unsupported audio or duration");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Speech transcription is unavailable; retry or type your answer");
        } catch (RestClientException error) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Speech transcription is unavailable; retry or type your answer");
        }
    }
}
