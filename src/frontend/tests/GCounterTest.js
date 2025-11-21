import { GCounter } from "../js/GCounter.js";

function testGCounterOperations() {
    // Create two GCounter instances
    const counter1 = new GCounter("Node1");
    const counter2 = new GCounter("Node2");

    // Increment counters
    counter1.increment();
    counter1.increment();
    counter2.increment();

    // Assert values before merge
    console.log(counter1.getValue())
    if (counter1.getValue() != 2) return 1;
    if (counter2.getValue() != 1) return 2;

    // Merge counters
    counter1.merge(counter2);

    // Assert values after merge
    if (counter1.getValue() != 3) return 3;
    if (counter2.getValue() != 1) return 4;

    // Assert internal state
    if (counter1.toString() != "GCounter{counters={Node1=2, Node2=1}}") return 5;
    if (counter2.toString() != "GCounter{counters={Node2=1}}") return 6;
}



const div = document.createElement('div');
const result = testGCounterOperations();
if (result == 0) div.textContent = "Passed all GCounterTest tests";
else div.textContent = `Failed ${result} GCounterTest test`;
document.body.appendChild(div);
