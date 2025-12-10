import { describe, it, expect } from "vitest"
import { readFileSync } from "node:fs"
import { resolve } from "node:path"
import { spawnSync } from "node:child_process"

const repoRoot = resolve(__dirname, "../../../../../")
const backendDir = resolve(repoRoot, "src/backend")
const frontendDir = resolve(repoRoot, "src/frontend")

const sortDeep = value => {
    if (Array.isArray(value)) {
        return value.map(sortDeep)
    }
    if (value && typeof value === "object") {
        return Object.keys(value).sort().reduce((acc, key) => {
            acc[key] = sortDeep(value[key])
            return acc
        }, {})
    }
    return value
}

describe("Java/JS serialization parity", () => {
    it("produces identical ShoppingList snapshots", () => {
        const gradle = spawnSync("./gradlew", [
            "test",
            "--tests",
            "sdle.shopping_list.CRDT.SerializationSnapshotTest",
        ], { cwd: backendDir, stdio: "inherit" })
        if (gradle.status !== 0) {
            throw new Error("Gradle snapshot generation failed")
        }

            const node = spawnSync("node", [
                "--loader",
                "ts-node/esm",
                "--experimental-specifier-resolution=node",
                "scripts/serializeShoppingList.mjs",
            ], {
            cwd: frontendDir,
            stdio: "inherit",
        })
        if (node.status !== 0) {
            throw new Error("JS snapshot generation failed")
        }

        const javaJson = JSON.parse(readFileSync(
            resolve(backendDir, "build/tmp/java-shopping-list.json"),
            "utf8"
        ))
        const jsJson = JSON.parse(readFileSync(
            resolve(frontendDir, "build/tmp/js-shopping-list.json"),
            "utf8"
        ))

        expect(sortDeep(jsJson)).toEqual(sortDeep(javaJson))
    }, 60000)
})
