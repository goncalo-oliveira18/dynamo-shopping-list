import { ORSet } from "../js/ORSet.js";

function testORSetOperations() {
    // Create two ORSet instances
    const orSet1 = new ORSet(1); // replica 1
    const orSet2 = new ORSet(2); // replica 2

    // Add elements
    orSet1.add("A");
    orSet1.add("B");
    orSet2.add("B");
    orSet2.add("C");

    // Remove elements
    orSet1.remove("A");
    orSet2.remove("B");

    // Assert values before merge
    let set = new Set();
    set.add("B");
    if (JSON.stringify(set) !== JSON.stringify(orSet1.getValues())) return 1;
    set = new Set();
    set.add("C");
    if (JSON.stringify(set) !== JSON.stringify(orSet2.getValues())) return 2;

    // Merge sets
    orSet1.merge(orSet2);

    // Assert values after merge
    set = new Set();
    set.add("B");
    set.add("C");
    if (JSON.stringify(set) !== JSON.stringify(orSet1.getValues())) return 3;
    set = new Set();
    set.add("C");
    if (JSON.stringify(set) !== JSON.stringify(orSet2.getValues())) return 4;

    return 0;
}



const div = document.createElement('div');
const result = testORSetOperations();
if (result == 0) div.textContent = "Passed all ORSetMerge tests";
else div.textContent = `Failed ${result} ORSetMerge test`;
document.body.appendChild(div);
