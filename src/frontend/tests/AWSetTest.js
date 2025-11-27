import { AWSet } from "../js/AWSet.js";

function testAddWinsSemantics() {
    // Create two replicas (each with its own replica ID)
    const awSet1 = new AWSet(1);
    const awSet2 = new AWSet(2);

    // Replica 1 adds X and Y
    awSet1.add("X");
    awSet1.add("Y");

    // Replica 2 adds Y and Z
    awSet2.add("Y");
    awSet2.add("Z");

    // Replica 1 removes X
    awSet1.remove("X");

    // Replica 2 removes Y (its own version)
    awSet2.remove("Y");

    // Before merge assertions
    let set = new Set();
    set.add("Y");
    if (JSON.stringify(set) !== JSON.stringify(awSet1.getValues())) return 1;
    set = new Set();
    set.add("Z");
    if (JSON.stringify(set) !== JSON.stringify(awSet2.getValues())) return 2;

    // Merge sets (simulating synchronization between replicas)
    awSet1.merge(awSet2);

    // After merge assertions
    set = new Set();
    set.add("Y");
    set.add("Z");
    if (JSON.stringify(set) !== JSON.stringify(awSet1.getValues())) return 3;
    set = new Set();
    set.add("Z");
    if (JSON.stringify(set) !== JSON.stringify(awSet2.getValues())) return 4;

    // Merge back to ensure convergence
    awSet2.merge(awSet1);

    // Final convergent state assertions
    set = new Set();
    set.add("Y");
    set.add("Z");
    if (JSON.stringify(set) !== JSON.stringify(awSet1.getValues())) return 5;
    if (JSON.stringify(set) !== JSON.stringify(awSet2.getValues())) return 6;

    return 0;
}


const div = document.createElement('div');
const result = testAddWinsSemantics();
if (result == 0) div.textContent = "Passed all AWSetMerge tests";
else div.textContent = `Failed ${result} AWSetMerge test`;
document.body.appendChild(div);
