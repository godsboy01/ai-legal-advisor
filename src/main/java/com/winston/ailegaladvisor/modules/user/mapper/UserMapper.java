package com.winston.ailegaladvisor.modules.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.winston.ailegaladvisor.modules.user.entity.User;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统用户 Mapper。
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {
}
