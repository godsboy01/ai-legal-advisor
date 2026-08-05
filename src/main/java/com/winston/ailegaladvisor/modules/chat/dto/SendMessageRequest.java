package com.winston.ailegaladvisor.modules.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 发送消息请求。
 */
@Data
public class SendMessageRequest {

    @NotBlank(message = "消息内容不能为空")
    @Size(max = 8000, message = "消息过长")
    private String content;

    /** 工作台配置的厂商 ID；为空则用默认/yml 兜底 */
    private Long providerId;
}
