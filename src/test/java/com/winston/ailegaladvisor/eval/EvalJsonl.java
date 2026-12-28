package com.winston.ailegaladvisor.eval;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 读取 classpath 下的 JSONL 评测集。
 */
public final class EvalJsonl {

    private EvalJsonl() {
    }

    public static List<JSONObject> load(String classpath) {
        InputStream stream = Thread.currentThread().getContextClassLoader().getResourceAsStream(classpath);
        if (stream == null) {
            throw new IllegalStateException("找不到评测集: " + classpath);
        }
        List<JSONObject> rows = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            int lineNo = 0;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                try {
                    rows.add(JSONUtil.parseObj(trimmed));
                } catch (Exception ex) {
                    throw new IllegalStateException("评测集解析失败 " + classpath + ":" + lineNo, ex);
                }
            }
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("评测集读取失败: " + classpath, ex);
        }
        if (rows.isEmpty()) {
            throw new IllegalStateException("评测集为空: " + classpath);
        }
        return rows;
    }

    public static String readUtf8(String classpath) {
        InputStream stream = Thread.currentThread().getContextClassLoader().getResourceAsStream(classpath);
        if (stream == null) {
            throw new IllegalStateException("找不到材料: " + classpath);
        }
        try (stream) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("材料读取失败: " + classpath, ex);
        }
    }
}
