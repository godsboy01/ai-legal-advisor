package com.winston.ailegaladvisor.modules.llmconfig.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.winston.ailegaladvisor.modules.llmconfig.entity.UserLlmPreference;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserLlmPreferenceMapper extends BaseMapper<UserLlmPreference> {
}
