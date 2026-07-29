package com.winston.ailegaladvisor.controller;

import com.winston.ailegaladvisor.entity.User;
import com.winston.ailegaladvisor.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户测试接口，用于验证 MyBatis-Plus 与数据源联通。
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserMapper userMapper;

    @GetMapping
    public List<User> list() {
        return userMapper.selectList(null);
    }

    @PostMapping
    public User create(@RequestBody User user) {
        LocalDateTime now = LocalDateTime.now();
        user.setId(null);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);
        return user;
    }
}
