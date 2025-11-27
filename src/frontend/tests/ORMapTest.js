import { ORMap } from "../js/ORMap.js";

function testORMapOperations() {
    // Create two ORMap instances
    const orMap1 = new ORMap(1); // replica 1
    const orMap2 = new ORMap(2); // replica 2

    // Add key-value pairs
    orMap1.add("Key1", "Value1");
    orMap1.add("Key2", "Value2");
    orMap2.add("Key2", "Value3");
    orMap2.add("Key3", "Value4");

    // Remove values
    orMap1.remove("Key1", "Value1");
    orMap2.remove("Key2", "Value3");

    // Assert values before merge
    let map = new Map();
    let set = new Set();
    set.add("Value2");
    map.set("Key2", set);
    if (JSON.stringify(map) !== JSON.stringify(orMap1.getEntries())) return 1;

    map = new Map();
    set = new Set();
    set.add("Value4");
    map.set("Key3", set);
    if (JSON.stringify(map) !== JSON.stringify(orMap2.getEntries())) return 2;

    // Merge maps
    orMap1.merge(orMap2);

    // Assert values after merge
    map = new Map();
    set = new Set();
    set.add("Value2");
    map.set("Key2", set);
    set = new Set();
    set.add("Value4");
    map.set("Key3", set);
    if (JSON.stringify(map) !== JSON.stringify(orMap1.getEntries())) return 3;
    
    map = new Map();
    set = new Set();
    set.add("Value4");
    map.set("Key3", set);
    if (JSON.stringify(map) !== JSON.stringify(orMap2.getEntries())) return 4;

    return 0;
}


const div = document.createElement('div');
const result = testORMapOperations();
if (result == 0) div.textContent = "Passed all ORMapTest tests";
else div.textContent = `Failed ${result} ORMapTest test`;
document.body.appendChild(div);
