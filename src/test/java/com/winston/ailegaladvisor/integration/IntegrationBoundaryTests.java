package com.winston.ailegaladvisor.integration;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 集成层不得反向依赖业务模块类型。
 */
class IntegrationBoundaryTests {

    @Test
    void integrationSourcesDoNotImportModules() throws IOException {
        Path root = Path.of("src/main/java/com/winston/ailegaladvisor/integration");
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            files.filter(path -> path.toString().endsWith(".java")).forEach(path -> {
                try {
                    String source = Files.readString(path);
                    if (source.contains("import com.winston.ailegaladvisor.modules.")) {
                        offenders.add(root.relativize(path).toString());
                    }
                } catch (IOException ex) {
                    throw new RuntimeException(ex);
                }
            });
        }
        assertTrue(offenders.isEmpty(), "integration 反向依赖 modules: " + offenders);
    }
}
