package com.winston.ailegaladvisor.modules.oplog.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记需要记录操作日志的接口方法。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OpLog {

    /**
     * 业务模块，如「认证」「咨询会话」。
     */
    String module();

    /**
     * 操作描述，如「登录」「流式发送消息」。
     */
    String action();

    /**
     * 是否记录请求参数（密码等敏感字段会脱敏）。
     */
    boolean recordParams() default true;
}
