package com.javaboard.service.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Uploaded files on the server's disk (banner images, post attachments): random names that say nothing about the
 * upload, writes that never leave a half-written file under the final name, and deletions tied to the transaction that
 * stops using a file.
 */
public final class LocalFiles {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Logger log = LoggerFactory.getLogger(LocalFiles.class);

    private LocalFiles() {
    }

    /**
     * 32 random lower-case hex characters, never beginning with "ad": the name ends up in addresses such as
     * {@code /site-images/<name>.png}, and ad blockers' filter lists hide addresses whose file begins that way.
     */
    public static String randomName() {
        var bytes = new byte[16];
        String name;
        do {
            RANDOM.nextBytes(bytes);
            name = HexFormat.of().formatHex(bytes);
        } while (name.startsWith("ad"));
        return name;
    }

    /** Writes an upload to {@code target} through a temporary file in the same folder. */
    public static void write(MultipartFile file, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "upload-", ".part");
        try {
            file.transferTo(temporary);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** Writes bytes made by the site to {@code target} through a temporary file in the same folder. */
    public static void write(byte[] content, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "upload-", ".part");
        try {
            Files.write(temporary, content);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** Deletes the files once the current transaction commits (at once outside one); missing files are fine. */
    public static void deleteAfterCommit(Path... files) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delete(files);
                }
            });
        } else {
            delete(files);
        }
    }

    /** Deletes files just written when the current transaction rolls back, so no file is left without its row. */
    public static void deleteOnRollback(Path... files) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        delete(files);
                    }
                }
            });
        }
    }

    public static void delete(Path... files) {
        for (var file : files) {
            if (file == null) {
                continue;
            }
            try {
                Files.deleteIfExists(file);
            } catch (IOException exception) {
                log.warn("Could not delete {}: {}", file.getFileName(), exception.toString());
            }
        }
    }
}
