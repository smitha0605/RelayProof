package com.relayproof.evidence;

import com.relayproof.evidence.service.PrivateFileStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;


import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PrivateFileStorageTests {

    @TempDir
    Path tempDirectory;

    private PrivateFileStorage storage;

    @BeforeEach
    void setUp() {
        EvidenceProperties properties = new EvidenceProperties();
        properties.setStoragePath(tempDirectory.resolve("private-evidence"));
        storage = new PrivateFileStorage(properties);
    }

    @Test
    void storesAndReadsContentsUsingGeneratedKey() {
        String key = UUID.randomUUID().toString();
        byte[] content = "private evidence".getBytes(java.nio.charset.StandardCharsets.UTF_8);

        storage.store(key, content);

        assertArrayEquals(content, storage.read(key));
    }

    @Test
    void duplicateStorageKeyDoesNotDeleteExistingEvidence() throws Exception {
        String key = UUID.randomUUID().toString();
        byte[] original = {1, 2, 3};
        storage.store(key, original);

        assertThrows(ResponseStatusException.class, () -> storage.store(key, new byte[]{4}));

        assertArrayEquals(original, storage.read(key));
    }

    @Test
    void rejectsNonUuidStorageReferences() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> storage.read("..\\outside")
        );

        assertEquals(500, exception.getStatusCode().value());
    }
}
