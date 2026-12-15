package com.erp.api.modules.files;

import java.io.IOException;
import java.io.InputStream;

public interface FileStorage {
    String save(InputStream content) throws IOException;
    InputStream open(String key) throws IOException;
    void delete(String key);
}
