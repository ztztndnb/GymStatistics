import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";

const read = (path) => fs.readFileSync(new URL(`../${path}`, import.meta.url), "utf8");
const exists = (path) => fs.existsSync(new URL(`../${path}`, import.meta.url));

test("unused root template source src/Main.java is removed", () => {
  assert.equal(exists("src/Main.java"), false);
});

test("GitHub Actions CI runs Node tests and Android JVM unit tests", () => {
  assert.equal(exists(".github/workflows/ci.yml"), true);
  const workflow = read(".github/workflows/ci.yml");
  assert.match(workflow, /node --test tests\/\*\.test\.mjs/);
  assert.match(workflow, /\.\/gradlew testDebugUnitTest/);
});
