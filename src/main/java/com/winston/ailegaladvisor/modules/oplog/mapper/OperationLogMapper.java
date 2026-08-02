package com.winston.ailegaladvisor.modules.oplog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.winston.ailegaladvisor.modules.oplog.entity.OperationLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 操作日志 Mapper。
 */
@Mapper
public interface OperationLogMapper extends BaseMapper<OperationLog> {
}
