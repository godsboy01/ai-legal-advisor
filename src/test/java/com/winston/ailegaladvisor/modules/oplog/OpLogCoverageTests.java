package com.winston.ailegaladvisor.modules.oplog;

import com.winston.ailegaladvisor.modules.oplog.annotation.OpLog;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 所有对外 REST 接口方法必须标注 {@link OpLog}。
 */
class OpLogCoverageTests {

    private static final List<Class<?>> CONTROLLERS = List.of(
            com.winston.ailegaladvisor.modules.auth.controller.AuthController.class,
            com.winston.ailegaladvisor.modules.chat.controller.ChatController.class,
            com.winston.ailegaladvisor.modules.file.controller.FileController.class,
            com.winston.ailegaladvisor.modules.knowledge.controller.LawKnowledgeController.class,
            com.winston.ailegaladvisor.modules.llmconfig.controller.LlmProviderController.class,
            com.winston.ailegaladvisor.modules.llmconfig.controller.LlmPreferenceController.class,
            com.winston.ailegaladvisor.modules.oplog.controller.OperationLogController.class,
            com.winston.ailegaladvisor.modules.user.controller.UserController.class
    );

    @Test
    void everyMappedControllerMethodHasOpLog() {
        List<String> missing = new ArrayList<>();
        for (Class<?> controller : CONTROLLERS) {
            assertTrue(controller.isAnnotationPresent(RestController.class), controller.getName());
            for (Method method : controller.getDeclaredMethods()) {
                if (!isMapped(method)) {
                    continue;
                }
                if (!method.isAnnotationPresent(OpLog.class)) {
                    missing.add(controller.getSimpleName() + "#" + method.getName());
                }
            }
        }
        assertTrue(missing.isEmpty(), "缺少 @OpLog: " + missing);
    }

    private static boolean isMapped(Method method) {
        return method.isAnnotationPresent(GetMapping.class)
                || method.isAnnotationPresent(PostMapping.class)
                || method.isAnnotationPresent(PutMapping.class)
                || method.isAnnotationPresent(DeleteMapping.class)
                || method.isAnnotationPresent(PatchMapping.class)
                || method.isAnnotationPresent(RequestMapping.class);
    }
}
