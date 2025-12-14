package sdle.shopping_list.database;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

import org.rocksdb.CompressionType;
import org.rocksdb.Options;
import org.rocksdb.RocksDB;
import org.rocksdb.RocksDBException;
import org.rocksdb.RocksIterator;

public class DatabaseManager {

    private static final String MEMBERSHIP_PREFIX = "__membership__/";
    private static final String HANDOFF_PREFIX = "__handoff__/";

    private final RocksDB db;
    private final Options options;

    // ReadWriteLock to handle the lifecycle safety
    private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock();
    private final Lock readLock = rwLock.readLock();
    private final Lock closeLock = rwLock.writeLock();

    private final AtomicBoolean isClosed = new AtomicBoolean(false);

    static {
        RocksDB.loadLibrary();
    }

    public DatabaseManager(String path) {
        this.options = new Options()
                .setCreateIfMissing(true)
                .setCompressionType(CompressionType.LZ4_COMPRESSION)
                .setBottommostCompressionType(CompressionType.ZSTD_COMPRESSION)
                .setIncreaseParallelism(Runtime.getRuntime().availableProcessors())
                .setWriteBufferSize(64 * 1024 * 1024)
                .setMaxWriteBufferNumber(3);
        try {
            String baseDir = "data";
            String dbPath = baseDir + "/" + path;
            Files.createDirectories(Path.of(dbPath));
            db = RocksDB.open(options, dbPath);
        } catch (RocksDBException | IOException e) {
            options.close();
            throw new RuntimeException("Error opening RocksDB at path: " + path, e);
        }
    }

    /**
     * Helper: Executes a runnable within a read lock. Prevents the DB from
     * closing while this runs.
     */
    private void withReadLock(Runnable action) {
        readLock.lock();
        try {
            if (isClosed.get()) {
                return; // Silent fail if already closed

            }
            action.run();
        } finally {
            readLock.unlock();
        }
    }

    public void put(String key, String json) {
        readLock.lock();
        try {
            if (isClosed.get()) {
                return;
            }
            db.put(encode(key), encode(json));
        } catch (RocksDBException e) {
            throw new RuntimeException("Failed to put key=" + key, e);
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Get a JSON string by key (null if not found)
     */
    public String get(String key) {
        readLock.lock();
        try {
            if (isClosed.get()) {
                return null;
            }
            byte[] value = db.get(encode(key));
            return value == null ? null : decode(value);
        } catch (RocksDBException e) {
            throw new RuntimeException("Failed to get key=" + key, e);
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Delete a key
     */
    public void delete(String key) {
        readLock.lock();
        try {
            if (isClosed.get()) {
                return;
            }
            db.delete(encode(key));
        } catch (RocksDBException e) {
            throw new RuntimeException("Failed to delete key=" + key, e);
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Close DB (call on shutdown) Closing the DB acquires the WRITE LOCK. This
     * blocks until all current readers (get/put/iterators) are finished.
     */
    public void close() {
        if (isClosed.compareAndSet(false, true)) {
            closeLock.lock(); // block here until all background threads are done
            try {
                System.out.println("[DB] Closing database...");
                if (db != null) {
                    db.close();
                }
                if (options != null) {
                    options.close();
                }
            } finally {
                closeLock.unlock();
            }
        }
    }

    public Map<String, String> listMembership() {
        readLock.lock();
        try {
            if (isClosed.get()) {
                return new HashMap<>();
            }
            Map<String, String> members = new HashMap<>();

            try (RocksIterator it = db.newIterator()) {
                for (it.seek(encode(MEMBERSHIP_PREFIX)); it.isValid(); it.next()) {
                    // Check interrupt status in case the loop is huge
                    if (Thread.currentThread().isInterrupted()) {
                        break;
                    }

                    String key = decode(it.key());
                    if (!key.startsWith(MEMBERSHIP_PREFIX)) {
                        break;
                    }

                    String nodeId = key.substring(MEMBERSHIP_PREFIX.length());
                    members.put(nodeId, decode(it.value()));
                }
            }
            return members;
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Get all hinted handoff entries for a specific target node. Returns a map
     * of original keys to their values.
     */
    public Map<String, String> getHintedHandoffForNode(String targetNodeId) {
        readLock.lock();
        try {
            if (isClosed.get()) {
                return new HashMap<>();
            }
            Map<String, String> result = new HashMap<>();
            String prefix = HANDOFF_PREFIX + targetNodeId + ":";

            try (RocksIterator it = db.newIterator()) {
                for (it.seek(encode(prefix)); it.isValid(); it.next()) {
                    if (Thread.currentThread().isInterrupted()) {
                        break;
                    }

                    String fullKey = decode(it.key());
                    if (!fullKey.startsWith(prefix)) {
                        break;
                    }

                    String originalKey = fullKey.substring(prefix.length());
                    result.put(originalKey, decode(it.value()));
                }
            }
            return result;
        } finally {
            readLock.unlock();
        }
    }

    /**
     * Retrieves ALL hinted handoff entries in a single scan. Returns:
     * Map<TargetNodeId, Map<OriginalKey, JsonValue>>
     */
    public Map<String, Map<String, String>> getAllHintedHandoffs() {
        readLock.lock();
        try {
            if (isClosed.get()) {
                return new HashMap<>();
            }
            Map<String, Map<String, String>> result = new HashMap<>();

            try (RocksIterator it = db.newIterator()) {
                for (it.seek(encode(HANDOFF_PREFIX)); it.isValid(); it.next()) {
                    if (Thread.currentThread().isInterrupted()) {
                        break;
                    }

                    String fullKey = decode(it.key());
                    if (!fullKey.startsWith(HANDOFF_PREFIX)) {
                        break;
                    }

                    String content = fullKey.substring(HANDOFF_PREFIX.length());
                    int colonIndex = content.indexOf(':');
                    if (colonIndex == -1) {
                        continue;
                    }

                    String targetNodeId = content.substring(0, colonIndex);
                    String originalKey = content.substring(colonIndex + 1);

                    result.computeIfAbsent(targetNodeId, k -> new HashMap<>())
                            .put(originalKey, decode(it.value()));
                }
            }
            return result;
        } finally {
            readLock.unlock();
        }
    }

    /**
     * List all application keys (non-membership, non-handoff keys).
     */
    public List<String> listApplicationKeys() {
        readLock.lock();
        try {
            if (isClosed.get()) {
                return new ArrayList<>();
            }
            List<String> appKeys = new ArrayList<>();
            try (RocksIterator it = db.newIterator()) {
                it.seekToFirst();
                while (it.isValid()) {
                    if (Thread.currentThread().isInterrupted()) {
                        break;
                    }

                    String key = decode(it.key());
                    if (!key.startsWith(MEMBERSHIP_PREFIX) && !key.startsWith(HANDOFF_PREFIX)) {
                        appKeys.add(key);
                    }
                    it.next();
                }
            }
            return appKeys;
        } finally {
            readLock.unlock();
        }
    }

    public void putHintedHandoff(String targetNodeId, String key, String value) {
        String handoffKey = HANDOFF_PREFIX + targetNodeId + ":" + key;
        put(handoffKey, value);
    }

    public void deleteHintedHandoff(String targetNodeId, String key) {
        String handoffKey = HANDOFF_PREFIX + targetNodeId + ":" + key;
        delete(handoffKey);
    }

    public void putMembership(String nodeId, String json) {
        put(prefixedKey(nodeId), json);
    }

    public String getMembership(String nodeId) {
        return get(prefixedKey(nodeId));
    }

    public void deleteMembership(String nodeId) {
        delete(prefixedKey(nodeId));
    }

    // Membership Operations (stored with prefix "__membership__/")
    private String prefixedKey(String nodeId) {
        return MEMBERSHIP_PREFIX + nodeId;
    }

    private byte[] encode(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private String decode(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }
}
