package sdle.shopping_list.database;

import org.rocksdb.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

/**
 * Ultra-fast key-value store using RocksDB to store JSON strings.
 * Keys and values are UTF-8 encoded.
 */
public class DatabaseManager {
    private static final byte[] EMPTY = new byte[0];
    private final RocksDB db;

    static {
        RocksDB.loadLibrary();
    }

    public DatabaseManager(String path) {
        try (Options options = new Options()
                .setCreateIfMissing(true)
                .setCompressionType(CompressionType.LZ4_COMPRESSION)
                .setBottommostCompressionType(CompressionType.ZSTD_COMPRESSION)
                .setIncreaseParallelism(Runtime.getRuntime().availableProcessors())
                .setWriteBufferSize(64 * 1024 * 1024) // 64MB memtable
                .setMaxWriteBufferNumber(3)) {

            // Base directory for RocksDB data
            String baseDir = "data";
            String dbPath = baseDir + "/" + path;

            // Ensure the directory exists
            Files.createDirectories(Path.of(dbPath));

            db = RocksDB.open(options, dbPath);
        } catch (RocksDBException | IOException e) {
            throw new RuntimeException("Error opening RocksDB at path: " + path, e);
        }
    }

    /** Store a JSON string by key */
    public void put(String key, String json) {
        try {
            db.put(key.getBytes(StandardCharsets.UTF_8),
                    json.getBytes(StandardCharsets.UTF_8));
        } catch (RocksDBException e) {
            throw new RuntimeException("Failed to put key=" + key, e);
        }
    }

    /** Get a JSON string by key (null if not found) */
    public String get(String key) {
        try {
            byte[] value = db.get(key.getBytes(StandardCharsets.UTF_8));
            return value == null ? null : new String(value, StandardCharsets.UTF_8);
        } catch (RocksDBException e) {
            throw new RuntimeException("Failed to get key=" + key, e);
        }
    }

    /** Delete a key */
    public void delete(String key) {
        try {
            db.delete(key.getBytes(StandardCharsets.UTF_8));
        } catch (RocksDBException e) {
            throw new RuntimeException("Failed to delete key=" + key, e);
        }
    }

    /** Close DB (call on shutdown) */
    public void close() {
        db.close();
    }
}
