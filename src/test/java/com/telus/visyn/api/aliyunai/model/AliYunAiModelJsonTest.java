package com.telus.visyn.api.aliyunai.model;

import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class AliYunAiModelJsonTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void shouldSerializeCreateRequestWithDashScopeFieldNamesAndWithoutNulls() throws Exception {
        CreateOutPaintingTaskRequest request = new CreateOutPaintingTaskRequest();
        CreateOutPaintingTaskRequest.Input input = new CreateOutPaintingTaskRequest.Input();
        input.setImageUrl("https://example.com/image.png");
        request.setInput(input);

        CreateOutPaintingTaskRequest.Parameters parameters = new CreateOutPaintingTaskRequest.Parameters();
        parameters.setXScale(1.5F);
        parameters.setTopOffset(10);
        request.setParameters(parameters);

        String json = jsonMapper.writeValueAsString(request);

        assertThat(json)
                .contains("\"image_url\":\"https://example.com/image.png\"")
                .contains("\"x_scale\":1.5")
                .contains("\"top_offset\":10")
                .doesNotContain("imageUrl", "xScale", "topOffset", "\"angle\":null");
    }

    @Test
    void shouldAcceptCamelCaseParametersFromFrontend() throws Exception {
        String json = """
                {
                  "xScale": 1.5,
                  "yScale": 1.25,
                  "topOffset": 10,
                  "addWatermark": true
                }
                """;

        CreateOutPaintingTaskRequest.Parameters parameters =
                jsonMapper.readValue(json, CreateOutPaintingTaskRequest.Parameters.class);

        assertThat(parameters.getXScale()).isEqualTo(1.5F);
        assertThat(parameters.getYScale()).isEqualTo(1.25F);
        assertThat(parameters.getTopOffset()).isEqualTo(10);
        assertThat(parameters.getAddWatermark()).isTrue();
    }

    @Test
    void shouldDeserializeCreateTaskResponseWithDashScopeFieldNames() throws Exception {
        String json = """
                {
                  "output": {
                    "task_id": "task-123",
                    "task_status": "PENDING"
                  },
                  "request_id": "request-123"
                }
                """;

        CreateOutPaintingTaskResponse response =
                jsonMapper.readValue(json, CreateOutPaintingTaskResponse.class);

        assertThat(response.getOutput().getTaskId()).isEqualTo("task-123");
        assertThat(response.getOutput().getTaskStatus()).isEqualTo("PENDING");
        assertThat(response.getRequestId()).isEqualTo("request-123");
        assertThat(jsonMapper.writeValueAsString(response))
                .contains("\"taskId\":\"task-123\"")
                .doesNotContain("task_id");
    }

    @Test
    void shouldDeserializeQueryTaskResponseWithDashScopeFieldNames() throws Exception {
        String json = """
                {
                  "output": {
                    "task_id": "task-123",
                    "task_status": "SUCCEEDED",
                    "output_image_url": "https://example.com/output.png",
                    "task_metrics": {"total": 1, "succeeded": 1, "failed": 0}
                  },
                  "request_id": "request-123"
                }
                """;

        GetOutPaintingTaskResponse response =
                jsonMapper.readValue(json, GetOutPaintingTaskResponse.class);

        assertThat(response.getOutput().getTaskId()).isEqualTo("task-123");
        assertThat(response.getOutput().getTaskStatus()).isEqualTo("SUCCEEDED");
        assertThat(response.getOutput().getOutputImageUrl())
                .isEqualTo("https://example.com/output.png");
        assertThat(response.getOutput().getTaskMetrics().getSucceeded()).isEqualTo(1);
        assertThat(response.getRequestId()).isEqualTo("request-123");
    }
}
