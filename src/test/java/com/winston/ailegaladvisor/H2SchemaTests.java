package com.winston.ailegaladvisor;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("test")
class H2SchemaTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void lawChunkTableExists() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM law_chunk", Integer.class);
        assertEquals(0, count);
    }
}
