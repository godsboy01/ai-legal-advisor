package com.winston.ailegaladvisor.modules.chat.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 创建会话请求。
 */
@Data
public class SessionCreateRequest {

    @Size(max = 128, message = "标题长度不能超过128")
    private String title;
}
