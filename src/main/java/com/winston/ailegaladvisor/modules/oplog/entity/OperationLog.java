package com.winston.ailegaladvisor.modules.oplog.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作日志。
 */
@Data
@TableName("sys_operation_log")
public class OperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("user_id")
    private Long userId;

    private String username;

    private String module;

    private String action;

    private String method;

    private String path;

    private String ip;

    @TableField("request_params")
    private String requestParams;

    private Integer success;

    @TableField("error_msg")
    private String errorMsg;

    @TableField("cost_ms")
    private Long costMs;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
