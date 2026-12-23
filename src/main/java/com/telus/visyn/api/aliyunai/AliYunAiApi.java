package com.telus.visyn.api.aliyunai;


import cn.hutool.core.util.StrUtil;
import cn.hutool.http.ContentType;
import cn.hutool.http.Header;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.telus.visyn.api.aliyunai.model.CreateOutPaintingTaskRequest;
import com.telus.visyn.api.aliyunai.model.CreateOutPaintingTaskResponse;
import com.telus.visyn.api.aliyunai.model.GetOutPaintingTaskResponse;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 阿里云 AI 扩图接口
 */
@Slf4j
@Component
public class AliYunAiApi {

    private final ObjectMapper objectMapper;

    public AliYunAiApi(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    // 读取配置文件
    @Value("${aliYunAi.apiKey}")
    private String apiKey;

    // 创建任务地址
    public static final String CREATE_OUT_PAINTING_TASK_URL = "https://dashscope.aliyuncs.com/api/v1/services/aigc/image2image/out-painting";

    // 查询任务状态
    public static final String GET_OUT_PAINTING_TASK_URL = "https://dashscope.aliyuncs.com/api/v1/tasks/%s";

    /**
     * 创建任务
     *
     * @param createOutPaintingTaskRequest
     * @return
     */
    public CreateOutPaintingTaskResponse createOutPaintingTask(CreateOutPaintingTaskRequest createOutPaintingTaskRequest) {
        if (createOutPaintingTaskRequest == null) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "扩图参数为空");
        }
        String requestBody;
        try {
            requestBody = objectMapper.writeValueAsString(createOutPaintingTaskRequest);
        } catch (JsonProcessingException e) {
            log.error("序列化 AI 扩图请求失败", e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "AI 扩图请求构造失败");
        }
        // 发送请求
        HttpRequest httpRequest = HttpRequest.post(CREATE_OUT_PAINTING_TASK_URL)
                .header(Header.AUTHORIZATION, "Bearer " + apiKey)
                // 必须开启异步处理，设置为enable。
                .header("X-DashScope-Async", "enable")
                .header(Header.CONTENT_TYPE, ContentType.JSON.getValue())
                .body(requestBody);
        try (HttpResponse httpResponse = httpRequest.execute()) {
            if (!httpResponse.isOk()) {
                log.error("AI 扩图请求失败，httpStatus: {}, response: {}",
                        httpResponse.getStatus(), httpResponse.body());
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "AI 扩图失败");
            }
            CreateOutPaintingTaskResponse response;
            try {
                response = objectMapper.readValue(httpResponse.body(), CreateOutPaintingTaskResponse.class);
            } catch (JsonProcessingException e) {
                log.error("解析 AI 扩图响应失败，response: {}", httpResponse.body(), e);
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "AI 扩图响应解析失败");
            }
            String errorCode = response.getCode();
            if (StrUtil.isNotBlank(errorCode)) {
                String errorMessage = response.getMessage();
                log.error("AI 扩图失败，errorCode:{}, errorMessage:{}", errorCode, errorMessage);
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "AI 扩图接口响应异常");
            }
            return response;
        }
    }

    /**
     * 查询创建的任务
     *
     * @param taskId
     * @return
     */
    public GetOutPaintingTaskResponse getOutPaintingTask(String taskId) {
        if (StrUtil.isBlank(taskId)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "任务 id 不能为空");
        }
        try (HttpResponse httpResponse = HttpRequest.get(String.format(GET_OUT_PAINTING_TASK_URL, taskId))
                .header(Header.AUTHORIZATION, "Bearer " + apiKey)
                .execute()) {
            if (!httpResponse.isOk()) {
                log.error("查询 AI 扩图任务失败，httpStatus: {}, response: {}",
                        httpResponse.getStatus(), httpResponse.body());
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "获取任务失败");
            }
            try {
                return objectMapper.readValue(httpResponse.body(), GetOutPaintingTaskResponse.class);
            } catch (JsonProcessingException e) {
                log.error("解析 AI 扩图任务响应失败，response: {}", httpResponse.body(), e);
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "AI 扩图任务响应解析失败");
            }
        }
    }
}

