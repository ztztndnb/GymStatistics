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

test("workout entry uses ModalBottomSheet with remembered unit chips and clearable search field", () => {
  const design = read("app/src/main/java/com/gymstatistics/ui/GymDesign.kt");
  const entry = read("app/src/main/java/com/gymstatistics/ui/WorkoutEntryDialogs.kt");
  const plan = read("app/src/main/java/com/gymstatistics/ui/TrainingPlanScreen.kt");
  const prefs = read("app/src/main/java/com/gymstatistics/data/WorkoutPreferences.kt");
  const vm = read("app/src/main/java/com/gymstatistics/GymViewModel.kt");

  assert.match(design, /contentDescription = "清空搜索"/);
  assert.match(design, /fun GymUnitFilterChip\(/);
  assert.match(entry, /ModalBottomSheet\(/);
  assert.match(entry, /GymUnitFilterChip\(/);
  assert.match(entry, /defaultUnit = viewModel\.lastWorkoutUnit/);
  assert.match(plan, /GymUnitFilterChip\(/);
  assert.match(plan, /defaultUnit = viewModel\.lastWorkoutUnit/);
  assert.match(prefs, /fun getLastUnit\(\): String/);
  assert.match(prefs, /fun setLastUnit\(unit: String\)/);
  assert.match(vm, /var lastWorkoutUnit by mutableStateOf\(workoutPrefs\.getLastUnit\(\)\)/);
});

test("statistics and body line charts support tap and horizontal drag point inspection", () => {
  const chart = read("app/src/main/java/com/gymstatistics/ui/InteractiveLineChart.kt");
  const stats = read("app/src/main/java/com/gymstatistics/ui/StatisticsScreen.kt");
  const body = read("app/src/main/java/com/gymstatistics/ui/BodyMeasurementsComponents.kt");

  assert.match(chart, /fun chartPointXPositions\(/);
  assert.match(chart, /fun nearestChartPointIndex\(/);
  assert.match(chart, /detectTapGestures/);
  assert.match(chart, /detectHorizontalDragGestures/);
  assert.match(chart, /Brush\.verticalGradient\(/);
  assert.match(chart, /点击或拖动查看数值/);
  assert.match(stats, /InteractiveLineChart\(/);
  assert.match(body, /InteractiveLineChart\(/);
});

test("home screen shows week trained-day dots, tonal record button, total sets, and plan progress", () => {
  const gymApp = read("app/src/main/java/com/gymstatistics/ui/GymApp.kt");
  const dateNav = read("app/src/main/java/com/gymstatistics/ui/DateNavigationBar.kt");
  const homeDay = read("app/src/main/java/com/gymstatistics/ui/HomeDayContent.kt");

  assert.match(gymApp, /trainedDateKeys\(workoutData\.sessions\)/);
  assert.match(gymApp, /FilledTonalButton\(/);
  assert.match(dateNav, /trainedDates: Set<String> = emptySet\(\)/);
  assert.match(homeDay, /fun formatDayTrainingSubtitle\(/);
  assert.match(homeDay, /LinearProgressIndicator\(/);
  assert.match(homeDay, /已完成 \$completedCount \/ \$totalPlanned/);
});

test("training plan day editor uses side-by-side add actions and multi-weekday copy dialog", () => {
  const planUi = read("app/src/main/java/com/gymstatistics/ui/TrainingPlanScreen.kt");
  const planModel = read("app/src/main/java/com/gymstatistics/data/TrainingPlan.kt");
  const vm = read("app/src/main/java/com/gymstatistics/GymViewModel.kt");

  assert.match(planModel, /fun copyPlanDayToWeekdays\(/);
  assert.match(vm, /fun copyTrainingPlanDayToWeekdays\(/);
  assert.match(planUi, /FilledTonalButton\([\s\S]*Text\("添加动作"/);
  assert.match(planUi, /OutlinedButton\([\s\S]*Text\("从历史动作选择"/);
  assert.match(planUi, /复制到其他天…/);
  assert.match(planUi, /private fun CopyPlanDayDialog\(/);
});

test("empty states use unified GymEmptyState and action rows show PR badge and latest preview", () => {
  const design = read("app/src/main/java/com/gymstatistics/ui/GymDesign.kt");
  const homeDay = read("app/src/main/java/com/gymstatistics/ui/HomeDayContent.kt");
  const gymApp = read("app/src/main/java/com/gymstatistics/ui/GymApp.kt");
  const history = read("app/src/main/java/com/gymstatistics/ui/HistoryScreen.kt");
  const foodReport = read("app/src/main/java/com/gymstatistics/ui/FoodAnalysisReportComponents.kt");

  assert.match(design, /internal fun GymEmptyState\(/);
  assert.match(homeDay, /GymEmptyState\([\s\S]*这一天没有训练记录/);
  assert.match(homeDay, /GymEmptyState\([\s\S]*去编辑训练计划/);
  assert.match(gymApp, /onOpenPlan\s*=\s*\{\s*navigation\s*=\s*navigation\.selectTab\(MainTab\.PLAN\)\s*\}/);
  assert.match(history, /GymEmptyState\([\s\S]*暂无已添加的动作/);
  assert.match(history, /internal fun formatActionPreviewBadge\(/);
  assert.match(history, /internal fun formatActionLatestMeta\(/);
  assert.match(foodReport, /GymEmptyState\([\s\S]*暂无食物分析记录/);
});

