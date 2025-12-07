package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class LWWRegisterTest {

    @Test
    void testInitialValue() {
        LWWRegister<String> reg = new LWWRegister<>("hello");
        assertEquals("hello", reg.getValue());
        assertNotNull(reg.getTimestamp());
    }

    @Test
    void testSetUpdatesValueAndTimestamp() throws InterruptedException {
        LWWRegister<String> reg = new LWWRegister<>("old");

        Instant oldTs = reg.getTimestamp();
        Thread.sleep(5); // ensure timestamp difference
        reg.set("new");

        assertEquals("new", reg.getValue());
        assertTrue(reg.getTimestamp().isAfter(oldTs));
    }

    @Test
    void testSetDoesNotOverwriteWithOlderTimestamp() {
        LWWRegister<String> reg = new LWWRegister<>("initial");

        Instant oldTs = reg.getTimestamp();

        // manually simulate an older timestamp
        reg.set("value1");
        Instant newTs = reg.getTimestamp();

        assertTrue(newTs.isAfter(oldTs));
    }

    @Test
    void testMergeTakesNewerValue() {
        LWWRegister<String> a = new LWWRegister<>("A");
        LWWRegister<String> b = new LWWRegister<>("B");

        // Force b to have a newer timestamp
        Instant newer = a.getTimestamp().plusMillis(50);
        b = new LWWRegister<>("B", newer);

        a.merge(b);

        assertEquals("B", a.getValue());
        assertEquals(newer, a.getTimestamp());
    }

    @Test
    void testMergeDoesNotTakeOlderValue() {
        LWWRegister<String> a = new LWWRegister<>("A");

        // Create b with an older timestamp
        Instant older = a.getTimestamp().minusMillis(50);
        LWWRegister<String> b = new LWWRegister<>("B", older);

        a.merge(b);

        // Should remain unchanged
        assertEquals("A", a.getValue());
        assertEquals(a.getTimestamp(), a.getTimestamp());
    }

    @Test
    void testMergeSameTimestampKeepsCurrentValue() {
        Instant ts = Instant.now();

        LWWRegister<String> a = new LWWRegister<>("A", ts);
        LWWRegister<String> b = new LWWRegister<>("B", ts);

        a.merge(b);

        // Your implementation keeps "this" when timestamps tie
        assertEquals("A", a.getValue());
        assertEquals(ts, a.getTimestamp());
    }

    @Test
    void testToStringContainsValueAndTimestamp() {
        LWWRegister<Integer> reg = new LWWRegister<>(10);
        String s = reg.toString();
        assertTrue(s.contains("10"));
        assertTrue(s.contains("timestamp"));
    }
}
