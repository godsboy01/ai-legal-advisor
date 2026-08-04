package com.winston.ailegaladvisor.modules.knowledge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.winston.ailegaladvisor.modules.knowledge.entity.LawChunkRecord;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface LawChunkMapper extends BaseMapper<LawChunkRecord> {
}
