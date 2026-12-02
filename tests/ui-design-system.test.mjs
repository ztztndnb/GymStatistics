import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";

const read = (path) => fs.readFileSync(new URL(`../${path}`, import.meta.url), "utf8");

test("GymDesignTheme applies globally to all screens without excluding settings, sync, or food", () => {
  const gymApp = read("app/src/main/java/com/gymstatistics/ui/GymApp.kt");
  assert.match(gymApp, /GymDesignTheme\s*\{/);
  assert.doesNotMatch(gymApp, /GymDesignTheme\(enabled\s*=/);
});

test("GymDesign defines complete light and dark neutral surface container tokens", () => {
  const design = read("app/src/main/java/com/gymstatistics/ui/GymDesign.kt");
  assert.match(design, /fun gymLightColorScheme\(\)/);
  assert.match(design, /fun gymDarkColorScheme\(\)/);
  assert.match(design, /surfaceContainerLowest\s*=/);
  assert.match(design, /surfaceContainer\s*=/);
  assert.match(design, /surfaceContainerHighest\s*=/);
  assert.match(design, /surfaceVariant\s*=/);
  assert.match(design, /fun gymCardColors\(\)/);
});

test("settings, sync, food report, and statistics body card use consistent neutral surface styling", () => {
  const settingsSync = read("app/src/main/java/com/gymstatistics/ui/SettingsSyncScreen.kt");
  const foodReport = read("app/src/main/java/com/gymstatistics/ui/FoodAnalysisReportComponents.kt");
  const bodyComp = read("app/src/main/java/com/gymstatistics/ui/BodyMeasurementsComponents.kt");
  const stats = read("app/src/main/java/com/gymstatistics/ui/StatisticsScreen.kt");

  assert.match(settingsSync, /colors = gymCardColors\(\)/);
  assert.match(settingsSync, /containerColor = MaterialTheme\.colorScheme\.surface/);
  assert.match(foodReport, /colors = gymCardColors\(\)/);
  assert.match(bodyComp, /Text\("身体变化", style = MaterialTheme\.typography\.titleMedium, fontWeight = FontWeight\.SemiBold\)/);
  assert.match(stats, /BodyChangesCard\(data\.bodyData, today, showDivider = true\)/);
});
