import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";

const read = (path) => fs.readFileSync(new URL(`../${path}`, import.meta.url), "utf8");

test("history and statistics screens expose action rename/merge and personal records (PR)", () => {
  const ops = read("app/src/main/java/com/gymstatistics/data/ActionOperations.kt");
  const history = read("app/src/main/java/com/gymstatistics/ui/HistoryScreen.kt");
  const stats = read("app/src/main/java/com/gymstatistics/ui/StatisticsScreen.kt");
  const vm = read("app/src/main/java/com/gymstatistics/GymViewModel.kt");

  assert.match(ops, /fun renameOrMergeAction\(/);
  assert.match(ops, /fun computeActionPrs\(/);
  assert.match(vm, /fun renameOrMergeAction\(fromName: String, toName: String\): String\?/);
  assert.match(history, /Text\("重命名\/合并"\)/);
  assert.match(history, /ActionPersonalRecordsCard/);
  assert.match(history, /RenameOrMergeActionDialog/);
  assert.match(stats, /computeExercisePrs\(/);
  assert.match(stats, /历史最佳 \(PR\)/);
});

test("full backup codec covers suppressedFatigue, nutritionFavorites, foodAnalyses, and CSV muscles/note", () => {
  const models = read("app/src/main/java/com/gymstatistics/data/Models.kt");
  const codec = read("app/src/main/java/com/gymstatistics/data/BackupCodec.kt");
  const settings = read("app/src/main/java/com/gymstatistics/ui/SettingsSyncScreen.kt");
  const dashboard = read("app/src/main/assets/dashboard.html");

  assert.match(models, /val suppressedFatigue: Set<String> = emptySet\(\)/);
  assert.match(models, /val nutritionFavorites: Set<String> = emptySet\(\)/);
  assert.match(models, /val foodAnalyses: List<FoodAnalysisRecord> = emptyList\(\)/);
  assert.match(codec, /date,exercise,data,unit,count,sets,muscles,note/);
  assert.match(settings, /本机备份与恢复/);
  assert.match(settings, /导出本机 JSON 备份/);
  assert.match(settings, /导出训练 CSV 表格/);
  assert.match(settings, /从本机文件恢复备份/);
  assert.match(settings, /ActivityResultContracts\.CreateDocument\("application\/json"\)/);
  assert.match(settings, /ActivityResultContracts\.CreateDocument\("text\/csv"\)/);
  assert.match(dashboard, /suppressedFatigue: pendingImport\.suppressedFatigue/);
  assert.match(dashboard, /nutritionFavorites: pendingImport\.nutritionFavorites/);
  assert.match(dashboard, /foodAnalyses: pendingImport\.foodAnalyses/);
});
