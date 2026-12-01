package com.gymstatistics

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import kotlin.math.hypot
import kotlin.math.roundToInt

internal fun clampOverlayOffset(
    offset: Int,
    maxOffset: Int,
    snapDistance: Int = 0,
    snap: Boolean = false,
): Int {
    val safeMax = maxOffset.coerceAtLeast(0)
    val clamped = offset.coerceIn(0, safeMax)
    if (!snap || snapDistance <= 0) return clamped
    val distanceToFarEdge = safeMax - clamped
    return when {
        minOf(clamped, distanceToFarEdge) > snapDistance -> clamped
        clamped <= distanceToFarEdge -> 0
        else -> safeMax
    }
}

internal object WorkoutOverlay {
    private const val POSITION_PREFS = "workout_overlay_position"
    private const val RIGHT_OFFSET = "right_offset_dp"
    private const val BOTTOM_OFFSET = "bottom_offset_dp"

    private data class ActiveOverlay(
        val manager: WindowManager,
        val button: ImageButton,
        val layout: WindowManager.LayoutParams,
    )

    var isTraining by mutableStateOf(false)
        private set
    var recordDate: LocalDate = LocalDate.now()

    private var appContext: Context? = null
    private var window: ActiveOverlay? = null
    private var visibleActivities = 0

    fun start(context: Context) {
        appContext = context.applicationContext
        isTraining = true
        WorkoutForegroundService.start(context)
    }

    fun stop(context: Context? = null) {
        val target = context?.applicationContext ?: appContext
        isTraining = false
        hide()
        if (target != null) {
            WorkoutForegroundService.stop(target)
        }
    }

    private fun checkPermission(context: Context) {
        if (isTraining && !Settings.canDrawOverlays(context)) stop(context)
    }

    fun onActivityStarted(activity: Activity) {
        appContext = activity.applicationContext
        visibleActivities++
        hide()
        checkPermission(activity)
    }

    fun onActivityStopped(activity: Activity) {
        visibleActivities = (visibleActivities - 1).coerceAtLeast(0)
        if (visibleActivities == 0 && !activity.isChangingConfigurations) show(activity.applicationContext)
    }

    fun clampToDisplayBounds() {
        val active = window ?: return
        val screen = Rect()
        active.button.getWindowVisibleDisplayFrame(screen)
        val displayWidth = if (screen.width() > 0) screen.width() else active.button.resources.displayMetrics.widthPixels
        val displayHeight = if (screen.height() > 0) screen.height() else active.button.resources.displayMetrics.heightPixels
        val buttonWidth = if (active.button.width > 0) active.button.width else active.layout.width
        val buttonHeight = if (active.button.height > 0) active.button.height else active.layout.height
        val maxX = (displayWidth - buttonWidth).coerceAtLeast(0)
        val maxY = (displayHeight - buttonHeight).coerceAtLeast(0)
        val nextX = clampOverlayOffset(active.layout.x, maxX)
        val nextY = clampOverlayOffset(active.layout.y, maxY)
        if (nextX != active.layout.x || nextY != active.layout.y) {
            active.layout.x = nextX
            active.layout.y = nextY
            runCatching { active.manager.updateViewLayout(active.button, active.layout) }
        }
    }

    private fun show(context: Context) {
        checkPermission(context)
        if (!isTraining || window != null) return

        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val windowContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY) ?: return
            context.createDisplayContext(display).createWindowContext(type, null)
        } else {
            context
        }
        val manager = windowContext.getSystemService(WindowManager::class.java) ?: return
        val button = ImageButton(windowContext).apply {
            contentDescription = resources.getText(R.string.workout_overlay_record)
            setImageResource(R.drawable.ic_workout_overlay_add)
            scaleType = ImageView.ScaleType.CENTER
            setPadding(0, 0, 0, 0)
            background = RippleDrawable(
                ColorStateList.valueOf(0x38FFFFFF),
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0xFF7553AA.toInt())
                },
                null,
            )
            setOnClickListener {
                val launch = Intent(context, WorkoutRecordActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(WorkoutRecordActivity.RECORD_DATE, recordDate.toEpochDay())
                context.startActivity(launch)
            }
        }
        val metrics = windowContext.resources.displayMetrics
        val density = metrics.density
        val diameter = (56 * density).roundToInt()
        val position = context.getSharedPreferences(POSITION_PREFS, Context.MODE_PRIVATE)
        val maxX = (metrics.widthPixels - diameter).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - diameter).coerceAtLeast(0)
        val layout = WindowManager.LayoutParams(
            diameter,
            diameter,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.RIGHT or Gravity.BOTTOM
            x = clampOverlayOffset((position.getFloat(RIGHT_OFFSET, 16f) * density).roundToInt(), maxX)
            y = clampOverlayOffset((position.getFloat(BOTTOM_OFFSET, 112f) * density).roundToInt(), maxY)
            setTitle("GymStatisticsWorkoutOverlay")
        }
        enableDragging(button, manager, layout, position)
        try {
            manager.addView(button, layout)
            window = ActiveOverlay(manager, button, layout)
        } catch (_: WindowManager.BadTokenException) {
            stop(context)
        } catch (_: SecurityException) {
            stop(context)
        }
    }

    private fun enableDragging(
        button: ImageButton,
        manager: WindowManager,
        layout: WindowManager.LayoutParams,
        position: SharedPreferences,
    ) {
        val touchSlop = ViewConfiguration.get(button.context).scaledTouchSlop
        val density = button.resources.displayMetrics.density
        val snapDistance = (20 * density).roundToInt()
        val screen = Rect()
        val location = IntArray(2)
        var downX = 0f
        var downY = 0f
        var initialRight = 0
        var initialBottom = 0
        var tracking = false
        var dragging = false

        fun moveOverlay(dx: Float, dy: Float, snap: Boolean) {
            val maxX = (screen.width() - button.width).coerceAtLeast(0)
            val maxY = (screen.height() - button.height).coerceAtLeast(0)
            val rawX = (initialRight - dx).roundToInt()
            val rawY = (initialBottom - dy).roundToInt()
            val nextX = clampOverlayOffset(rawX, maxX, snapDistance, snap)
            val nextY = clampOverlayOffset(rawY, maxY, snapDistance, snap)
            if (nextX != layout.x || nextY != layout.y) {
                layout.x = nextX
                layout.y = nextY
                manager.updateViewLayout(button, layout)
            }
        }

        button.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    view.getWindowVisibleDisplayFrame(screen)
                    view.getLocationOnScreen(location)
                    initialRight = screen.right - location[0] - view.width
                    initialBottom = screen.bottom - location[1] - view.height
                    tracking = true
                    dragging = false
                    view.isPressed = true
                }
                MotionEvent.ACTION_MOVE -> if (tracking) {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (dragging || hypot(dx, dy) > touchSlop) {
                        dragging = true
                        view.isPressed = false
                        moveOverlay(dx, dy, snap = false)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                    view.isPressed = false
                    if (tracking && dragging) {
                        if (event.actionMasked == MotionEvent.ACTION_UP) {
                            moveOverlay(event.rawX - downX, event.rawY - downY, snap = true)
                        }
                        position.edit()
                            .putFloat(RIGHT_OFFSET, layout.x / density)
                            .putFloat(BOTTOM_OFFSET, layout.y / density)
                            .apply()
                    } else if (tracking && event.actionMasked == MotionEvent.ACTION_UP) {
                        view.performClick()
                    }
                    tracking = false
                }
            }
            true
        }
    }

    private fun hide() {
        window?.let { active -> runCatching { active.manager.removeViewImmediate(active.button) } }
        window = null
    }
}
