package sdle.shopping_list.database;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.rocksdb.CompressionType;
import org.rocksdb.Options;
import org.rocksdb.RocksDB;
import org.rocksdb.RocksDBException;
import org.rocksdb.RocksIterator;

/**
 * Ultra-fast key-value store using RocksDB to store JSON strings.
 * Supports both application data and membership info (with prefixed keys).
 */
public class DatabaseManager {
    private static final String MEMBERSHIP_PREFIX = "__membership__/";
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

    // Generic KV Operations

    /** Store a JSON string by key */
    public void put(String key, String json) {
        try {
            db.put(encode(key), encode(json));
        } catch (RocksDBException e) {
            throw new RuntimeException("Failed to put key=" + key, e);
        }
    }

    /** Get a JSON string by key (null if not found) */
    public String get(String key) {
        try {
            byte[] value = db.get(encode(key));
            return value == null ? null : decode(value);
        } catch (RocksDBException e) {
            throw new RuntimeException("Failed to get key=" + key, e);
        }
    }

    /** Delete a key */
    public void delete(String key) {
        try {
            db.delete(encode(key));
        } catch (RocksDBException e) {
            throw new RuntimeException("Failed to delete key=" + key, e);
        }
    }

    /** Close DB (call on shutdown) */
    public void close() {
        db.close();
    }

    /**
     * List all application keys (non-membership keys).
     * Returns a list of all keys that don't start with the membership prefix.
     */
    public List<String> listApplicationKeys() {
        List<String> appKeys = new ArrayList<>();
        try (RocksIterator it = db.newIterator()) {
            it.seekToFirst();
            while (it.isValid()) {
                String key = decode(it.key());
                // Only include keys that are NOT membership keys
                if (!key.startsWith(MEMBERSHIP_PREFIX)) {
                    appKeys.add(key);
                }
                it.next();
            }
        }
        return appKeys;
    }

    // Membership Operations (stored with prefix "__membership__/")

    private String prefixedKey(String nodeId) {
        return MEMBERSHIP_PREFIX + nodeId;
    }

    /** Store or update a membership entry */
    public void putMembership(String nodeId, String json) {
        put(prefixedKey(nodeId), json);
    }

    /** Get membership entry for a node */
    public String getMembership(String nodeId) {
        return get(prefixedKey(nodeId));
    }

    /** Delete membership entry */
    public void deleteMembership(String nodeId) {
        delete(prefixedKey(nodeId));
    }

    /** List all membership entries as a Map<nodeId, JSON string> */
    public Map<String, String> listMembership() {
        Map<String, String> members = new HashMap<>();
        try (RocksIterator it = db.newIterator()) {
            for (it.seek(encode(MEMBERSHIP_PREFIX)); it.isValid(); it.next()) {
                String key = decode(it.key());
                if (!key.startsWith(MEMBERSHIP_PREFIX)) break;
                String nodeId = key.substring(MEMBERSHIP_PREFIX.length());
                members.put(nodeId, decode(it.value()));
            }
        }
        return members;
    }

    // Utility methods

    private byte[] encode(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private String decode(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }
}