package com.luyenladau.domain.evaluation.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class CloudinaryCvStorageTest {
    @Test void uploadsOriginalAsAuthenticatedRawAsset() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.cloudinary.com/v1_1/test-cloud/raw/upload"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("authenticated")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("signature")))
                .andRespond(withSuccess("{\"secure_url\":\"https://res.cloudinary.com/test-cloud/raw/authenticated/cv.pdf\"}", MediaType.APPLICATION_JSON));
        var storage = new CloudinaryCvStorage(builder.build(), "test-cloud", "key", "secret", "cv_evaluations");
        assertTrue(storage.uploadTrial(UUID.randomUUID(), "cv.pdf", "%PDF-content".getBytes()).orElseThrow().contains("/authenticated/"));
        server.verify();
    }

    @Test void missingConfigurationDoesNotSendRequests() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var storage = new CloudinaryCvStorage(builder.build(), "", "", "", "cv_evaluations");
        assertTrue(storage.uploadTrial(UUID.randomUUID(), "cv.pdf", new byte[0]).isEmpty());
        server.verify();
    }
}
