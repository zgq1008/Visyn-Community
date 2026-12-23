package com.telus.visyn.config;

import jakarta.servlet.ServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class HttpRequestWrapperFilterTest {

    private final HttpRequestWrapperFilter filter = new HttpRequestWrapperFilter();

    @Test
    void wrapsJsonRequestAndAllowsBodyToBeReadMoreThanOnce() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request.setContent("{\"spaceId\":6}".getBytes(StandardCharsets.UTF_8));
        AtomicReference<ServletRequest> filteredRequest = new AtomicReference<>();

        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> filteredRequest.set(req));

        assertThat(filteredRequest.get()).isInstanceOf(RequestWrapper.class);
        RequestWrapper wrapper = (RequestWrapper) filteredRequest.get();
        assertThat(wrapper.getReader().readLine()).isEqualTo("{\"spaceId\":6}");
        assertThat(wrapper.getReader().readLine()).isEqualTo("{\"spaceId\":6}");
    }

    @Test
    void wrapsJsonRequestWhenContentTypeContainsCharset() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContentType(MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8");
        request.setContent("{}".getBytes(StandardCharsets.UTF_8));
        AtomicReference<ServletRequest> filteredRequest = new AtomicReference<>();

        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> filteredRequest.set(req));

        assertThat(filteredRequest.get()).isInstanceOf(RequestWrapper.class);
    }

    @Test
    void leavesNonJsonRequestUnchanged() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContentType(MediaType.TEXT_PLAIN_VALUE);
        AtomicReference<ServletRequest> filteredRequest = new AtomicReference<>();

        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> filteredRequest.set(req));

        assertThat(filteredRequest.get()).isSameAs(request);
    }
}
