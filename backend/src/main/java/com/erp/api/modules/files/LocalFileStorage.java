package com.erp.api.modules.files;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
public class LocalFileStorage implements FileStorage {
    private final Path root;

    public LocalFileStorage(@Value("${erp.files.root:App_Data/files}") String rootDir) {
        this.root = Path.of(rootDir).toAbsolutePath().normalize();
    }

    private Path pathOf(String key) {
        if (key == null || !key.matches("[0-9a-fA-F]{32}")) {
            throw new IllegalArgumentException("Invalid storage key.");
        }
        return root.resolve(key.toLowerCase());
    }

    @Override
    public String save(InputStream content) throws IOException {
        Files.createDirectories(root);
        String key = UUID.randomUUID().toString().replace("-", "");
        Files.copy(content, pathOf(key), StandardCopyOption.REPLACE_EXISTING);
        return key;
    }

    @Override
    public InputStream open(String key) throws IOException {
        return Files.newInputStream(pathOf(key));
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(pathOf(key));
        } catch (IOException ignored) {
        }
    }
}
