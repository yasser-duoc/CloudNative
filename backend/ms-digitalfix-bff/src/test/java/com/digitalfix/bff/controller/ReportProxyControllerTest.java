package com.digitalfix.bff.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ReportProxyControllerTest {

    private MockRestServiceServer server;
    private ReportProxyController controller;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        controller = new ReportProxyController(builder.baseUrl("http://report").build());
    }

    @Test
    void forwardsPdfBytesAndBearerToken() {
        byte[] pdf = "%PDF-test".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        server.expect(requestTo("http://report/api/report/workorders/14/pdf"))
                .andExpect(header("Authorization", "Bearer access-token"))
                .andRespond(withSuccess(pdf, MediaType.APPLICATION_PDF));
        Jwt jwt = Jwt.withTokenValue("access-token")
                .header("alg", "none")
                .claim("sub", "user")
                .build();

        var response = controller.pdf(14L, jwt);

        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(response.getBody()).containsExactly(pdf);
        server.verify();
    }
}
