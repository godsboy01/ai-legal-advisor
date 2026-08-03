package com.winston.ailegaladvisor.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 限流配置（波次 C）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.rate-limit")
public class RateLimitProperties {

    /** 总开关；本地联调可关 */
    private boolean enabled = true;

    /** 每用户每分钟允许的 stream / send 次数 */
    private int streamPerUserPerMinute = 10;

    /** 每 IP 每分钟登录+注册合计次数 */
    private int authPerIpPerMinute = 20;
}
