import { PNCounter } from "../js/PNCounter.js";

function testPNCounterOperations() {
    // Create two PNCounter instances
    const pnCounter1 = new PNCounter("Node1");
    const pnCounter2 = new PNCounter("Node2");

    // Perform operations on pnCounter1
    pnCounter1.increment(1);
    pnCounter1.increment(1);
    pnCounter1.decrement(1);

    // Perform operations on pnCounter2
    pnCounter2.increment(1);
    pnCounter2.decrement(1);
    pnCounter2.decrement(1);

    // Assert values before merge
    if (pnCounter1.getValue() != 1) return 1;
    if (pnCounter2.getValue() != -1) return 2;

    // Merge counters
    pnCounter1.merge(pnCounter2);

    // Assert values after merge
    if (pnCounter1.getValue() != 0) return 3;
    if (pnCounter2.getValue() != -1) return 4;

    // Assert internal state
    /*
    assertEquals("PNCounter{positiveCounter=GCounter{counters={Node1=2, Node2=1}}, negativeCounter=GCounter{counters={Node1=1, Node2=2}}, value=0}",
            pnCounter1.toString(), "PNCounter1 internal state mismatch");
    assertEquals("PNCounter{positiveCounter=GCounter{counters={Node2=1}}, negativeCounter=GCounter{counters={Node2=2}}, value=-1}",
            pnCounter2.toString(), "PNCounter2 internal state mismatch");
    */

    return 0;
}


const div = document.createElement('div');
const result = testPNCounterOperations();
if (result == 0) div.textContent = "Passed all PNCounter tests";
else div.textContent = `Failed ${result} PNCounter test`;
document.body.appendChild(div);
