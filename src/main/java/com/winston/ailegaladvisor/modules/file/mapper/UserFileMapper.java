package com.winston.ailegaladvisor.modules.file.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.winston.ailegaladvisor.modules.file.entity.UserFile;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserFileMapper extends BaseMapper<UserFile> {
}
