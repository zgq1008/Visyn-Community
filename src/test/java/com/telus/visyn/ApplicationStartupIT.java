package com.telus.visyn;

import com.google.cloud.vision.v1.ImageAnnotatorClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 显式执行：mvn -Dtest=ApplicationStartupIT test。
 * 验证实际应用启动和 OpenAPI HTTP 接口；只替代需要云端凭证的 Vision 客户端。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ApplicationStartupIT {

    @MockitoBean
    private ImageAnnotatorClient imageAnnotatorClient;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private Environment environment;

    @Test
    void applicationAndOpenApiShouldStart() {
        // TestRestTemplate 的根地址已经包含 server.servlet.context-path。
        var response = restTemplate.getForEntity("/v3/api-docs", String.class);
        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().contains("\"openapi\""));
        assertTrue(environment.getProperty("visyn.websocket.allowed-origins", "")
                .contains("http://localhost:15173"));
    }
}
