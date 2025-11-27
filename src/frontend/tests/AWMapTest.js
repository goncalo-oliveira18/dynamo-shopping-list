import { AWMap } from "../js/AWMap.js";

function testAWMapMerge() {
    // Create two replicas (each with its own replica ID)
    const awMap1 = new AWMap(1); // replica 1
    const awMap2 = new AWMap(2); // replica 2

    // Add key-value pairs
    awMap1.add("Key1", "Value1");
    awMap1.add("Key2", "Value2");
    awMap2.add("Key2", "Value3");
    awMap2.add("Key3", "Value4");

    // Remove values
    awMap1.remove("Key1", "Value1");
    awMap2.remove("Key2", "Value3");

    // Before merge assertions
    let map = new Map();
    let set = new Set();
    set.add("Value2");
    map.set("Key2", set);
    if (JSON.stringify(map) !== JSON.stringify(awMap1.getAll())) return 1;

    map = new Map();
    set = new Set();
    set.add("Value4");
    map.set("Key3", set);
    if (JSON.stringify(map) !== JSON.stringify(awMap2.getAll())) return 2;

    // Merge maps
    awMap1.merge(awMap2);

    // After merge assertions
    map = new Map();
    set = new Set();
    set.add("Value2");
    map.set("Key2", set);
    set = new Set();
    set.add("Value4");
    map.set("Key3", set);
    if (JSON.stringify(map) !== JSON.stringify(awMap1.getAll())) return 3;

    map = new Map();
    set = new Set();
    set.add("Value4");
    map.set("Key3", set);
    if (JSON.stringify(map) !== JSON.stringify(awMap2.getAll())) return 4;

    return 0;
}

const div = document.createElement('div');
const result = testAWMapMerge();
if (result == 0) div.textContent = "Passed all AWMapMerge tests";
else div.textContent = `Failed ${result} AWMapMerge test`;
document.body.appendChild(div);
