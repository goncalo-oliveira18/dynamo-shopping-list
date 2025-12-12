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
    private static final String HANDOFF_PREFIX = "__handoff__/"; // Add handoff prefix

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

    // Hinted Handoff Operations

    /**
     * Store a hinted handoff entry for a target node.
     * Format: __handoff__/targetNodeId:key -> value
     */
    public void putHintedHandoff(String targetNodeId, String key, String value) {
        String handoffKey = HANDOFF_PREFIX + targetNodeId + ":" + key;
        put(handoffKey, value);
    }

    /**
     * Get all hinted handoff entries for a specific target node.
     * Returns a map of original keys to their values.
     */
    public Map<String, String> getHintedHandoffForNode(String targetNodeId) {
        Map<String, String> result = new HashMap<>();
        String prefix = HANDOFF_PREFIX + targetNodeId + ":";
        
        try (RocksIterator it = db.newIterator()) {
            for (it.seek(encode(prefix)); it.isValid(); it.next()) {
                String fullKey = decode(it.key());
                if (!fullKey.startsWith(prefix)) break;
                
                // Extract original key (remove prefix)
                String originalKey = fullKey.substring(prefix.length());
                String value = decode(it.value());
                result.put(originalKey, value);
            }
        }
        
        return result;
    }

    /**
     * Retrieves ALL hinted handoff entries in a single scan.
     * Returns: Map<TargetNodeId, Map<OriginalKey, JsonValue>>
     */
    public Map<String, Map<String, String>> getAllHintedHandoffs() {
        Map<String, Map<String, String>> result = new HashMap<>();
        
        try (RocksIterator it = db.newIterator()) {
            // Start seeking at the prefix
            for (it.seek(encode(HANDOFF_PREFIX)); it.isValid(); it.next()) {
                String fullKey = decode(it.key());
                
                // Stop if we've moved past the handoff section
                if (!fullKey.startsWith(HANDOFF_PREFIX)) break;

                // Format is: __handoff__/targetNodeId:originalKey
                // Remove prefix
                String content = fullKey.substring(HANDOFF_PREFIX.length());
                
                // Split targetNodeId and originalKey
                int colonIndex = content.indexOf(':');
                if (colonIndex == -1) continue; // Malformed key, skip

                String targetNodeId = content.substring(0, colonIndex);
                String originalKey = content.substring(colonIndex + 1);
                String value = decode(it.value());

                // Group by TargetNodeId
                result.computeIfAbsent(targetNodeId, k -> new HashMap<>())
                      .put(originalKey, value);
            }
        }
        return result;
    }
    /**
     * Delete a specific hinted handoff entry.
     */
    public void deleteHintedHandoff(String targetNodeId, String key) {
        String handoffKey = HANDOFF_PREFIX + targetNodeId + ":" + key;
        delete(handoffKey);
    }

    /**
     * List all application keys (non-membership, non-handoff keys).
     */
    public List<String> listApplicationKeys() {
        List<String> appKeys = new ArrayList<>();
        try (RocksIterator it = db.newIterator()) {
            it.seekToFirst();
            while (it.isValid()) {
                String key = decode(it.key());
                // Only include keys that are NOT membership or handoff keys
                if (!key.startsWith(MEMBERSHIP_PREFIX) && !key.startsWith(HANDOFF_PREFIX)) {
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