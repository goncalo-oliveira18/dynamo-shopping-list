package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LWWRegisterTest {

    @Test
    void testLWWRegisterOperations() throws InterruptedException {
        // Create two LWWRegister instances
        LWWRegister<String> register1 = new LWWRegister<>("InitialValue1");
        LWWRegister<String> register2 = new LWWRegister<>("InitialValue2");

        // Assert initial values
        assertEquals("InitialValue1", register1.getValue(), "Register1 initial value mismatch");
        assertEquals("InitialValue2", register2.getValue(), "Register2 initial value mismatch");

        // Update values
        register1.set("UpdatedValue1");
        Thread.sleep(10); // Ensure a different timestamp
        register2.set("UpdatedValue2");

        // Assert updated values
        assertEquals("UpdatedValue1", register1.getValue(), "Register1 updated value mismatch");
        assertEquals("UpdatedValue2", register2.getValue(), "Register2 updated value mismatch");

        // Merge registers
        register1.merge(register2);

        // Assert values after merge
        assertEquals("UpdatedValue2", register1.getValue(), "Register1 value after merge mismatch");
        assertEquals("UpdatedValue2", register2.getValue(), "Register2 value should remain unchanged");

        // Assert timestamps
        Instant register1Timestamp = Instant.parse(register1.toString().split("timestamp=")[1].replace("}", ""));
        Instant register2Timestamp = Instant.parse(register2.toString().split("timestamp=")[1].replace("}", ""));
        assertEquals(register2Timestamp, register1Timestamp, "Register1 timestamp after merge mismatch");
    }
}