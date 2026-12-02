import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";

const read = (path) => fs.readFileSync(new URL(`../${path}`, import.meta.url), "utf8");
const exists = (path) => fs.existsSync(new URL(`../${path}`, import.meta.url));
const lineCount = (path) => read(path).split(/\r?\n/).length;

test("large UI monoliths are split into focused feature modules", () => {
  const modules = [
    "app/src/main/java/com/gymstatistics/ui/HomeDayContent.kt",
    "app/src/main/java/com/gymstatistics/ui/DateNavigationBar.kt",
    "app/src/main/java/com/gymstatistics/ui/TrainingPlanScreen.kt",
    "app/src/main/java/com/gymstatistics/ui/SettingsSyncScreen.kt",
    "app/src/main/java/com/gymstatistics/ui/WorkoutEntryDialogs.kt",
    "app/src/main/java/com/gymstatistics/ui/HistoryScreen.kt",
    "app/src/main/java/com/gymstatistics/ui/FoodPhotoConfirmation.kt",
    "app/src/main/java/com/gymstatistics/ui/FoodAnalysisReportComponents.kt",
  ];
  for (const file of modules) {
    assert.equal(exists(file), true, `Expected modular UI file ${file}`);
  }
  assert.ok(lineCount("app/src/main/java/com/gymstatistics/ui/GymApp.kt") < 1000);
  assert.ok(lineCount("app/src/main/java/com/gymstatistics/ui/FoodAnalysisScreen.kt") < 1000);
});

test("navigation, week bar, body date, and workout mode persist across configuration changes", () => {
  const gymApp = read("app/src/main/java/com/gymstatistics/ui/GymApp.kt");
  assert.match(gymApp, /rememberSaveable\(stateSaver = AppNavigationStateSaver\)/);
  assert.match(gymApp, /rememberSaveable\(stateSaver = WeekNavigationSaver\)/);
  assert.match(gymApp, /rememberSaveable\(stateSaver = LocalDateSaver\)/);
  assert.match(gymApp, /viewModel\.workoutMode/);
  assert.match(gymApp, /viewModel::setWorkoutMode/);
  assert.equal(exists("app/src/main/java/com/gymstatistics/data/WorkoutPreferences.kt"), true);
});

test("GymViewModel isolates domain snapshot states while preserving compatible uiState", () => {
  const vm = read("app/src/main/java/com/gymstatistics/GymViewModel.kt");
  assert.match(vm, /data class SyncUiState\(/);
  assert.match(vm, /data class FoodAnalysisUiState\(/);
  assert.match(vm, /var workoutData by mutableStateOf/);
  assert.match(vm, /var syncState by mutableStateOf\(SyncUiState\(\)\)/);
  assert.match(vm, /var foodState by mutableStateOf\(FoodAnalysisUiState\(\)\)/);
  assert.match(vm, /val uiState: UiState/);
});
