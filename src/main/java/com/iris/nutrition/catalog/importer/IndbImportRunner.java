package com.iris.nutrition.catalog.importer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Runs the INDB import at startup when {@code iris.import.indb-file} is set:
 * <pre>./mvnw spring-boot:run -Dspring-boot.run.arguments=--iris.import.indb-file=data/INDB.xlsx</pre>
 * The app keeps running normally afterwards. Safe to repeat (upsert).
 */
@Component
@ConditionalOnProperty(name = "iris.import.indb-file")
public class IndbImportRunner implements ApplicationRunner {

    private final IndbImporter importer;
    private final Path file;

    public IndbImportRunner(IndbImporter importer, @Value("${iris.import.indb-file}") String file) {
        this.importer = importer;
        this.file = Path.of(file);
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("iris.import.indb-file does not exist: " + file.toAbsolutePath());
        }
        importer.importFile(file);
    }
}
