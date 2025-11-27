import { LWWRegister } from "../js/LWWRegister.js";

function testLWWRegisterOperations() {
    // Create two LWWRegister instances
    const register1 = new LWWRegister("InitialValue1");
    const register2 = new LWWRegister("InitialValue2");

    // Assert initial values
    if (register1.getValue() != "InitialValue1") return 1;
    if (register2.getValue() != "InitialValue2") return 2;

    // Update values
    for (let i = 0; i < 10000000; i++) {}
    register1.set("UpdatedValue1");
    //Thread.sleep(10); // Ensure a different timestamp
    for (let i = 0; i < 10000000; i++) {}
    register2.set("UpdatedValue2");

    // Assert updated values
    //console.log(register1.getValue())
    if (register1.getValue() != "UpdatedValue1") return 3;
    if (register2.getValue() != "UpdatedValue2") return 4;

    // Merge registers
    register1.merge(register2);

    // Assert values after merge
    if (register1.getValue() != "UpdatedValue2") return 5;
    if (register2.getValue() != "UpdatedValue2") return 6;

    // Assert timestamps
    /*
    Instant register1Timestamp = Instant.parse(register1.toString().split("timestamp=")[1].replace("}", ""));
    Instant register2Timestamp = Instant.parse(register2.toString().split("timestamp=")[1].replace("}", ""));
    assertEquals(register2Timestamp, register1Timestamp, "Register1 timestamp after merge mismatch");
    */

    return 0;
}


const div = document.createElement('div');
const result = testLWWRegisterOperations();
if (result == 0) div.textContent = "Passed all LWWRegisterTest tests";
else div.textContent = `Failed ${result} LWWRegisterTest test`;
document.body.appendChild(div);
