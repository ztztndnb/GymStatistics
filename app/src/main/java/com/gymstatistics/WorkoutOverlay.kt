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

internal object WorkoutOverlay {
    private const val POSITION_PREFS = "workout_overlay_position"
    private const val RIGHT_OFFSET = "right_offset_dp"
    private const val BOTTOM_OFFSET = "bottom_offset_dp"

    var isTraining by mutableStateOf(false)
        private set
    var recordDate: LocalDate = LocalDate.now()

    private var window: Pair<WindowManager, ImageButton>? = null
    private var visibleActivities = 0

    fun start() {
        isTraining = true
    }

    fun stop() {
        isTraining = false
        hide()
    }

    private fun checkPermission(context: Context) {
        if (isTraining && !Settings.canDrawOverlays(context)) stop()
    }

    fun onActivityStarted(activity: Activity) {
        visibleActivities++
        hide()
        checkPermission(activity)
    }

    fun onActivityStopped(activity: Activity) {
        visibleActivities--
        if (visibleActivities == 0 && !activity.isChangingConfigurations) show(activity.applicationContext)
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
        val density = windowContext.resources.displayMetrics.density
        val diameter = (56 * density).roundToInt()
        val position = context.getSharedPreferences(POSITION_PREFS, Context.MODE_PRIVATE)
        val layout = WindowManager.LayoutParams(
            diameter,
            diameter,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.RIGHT or Gravity.BOTTOM
            x = (position.getFloat(RIGHT_OFFSET, 16f) * density).roundToInt()
            y = (position.getFloat(BOTTOM_OFFSET, 112f) * density).roundToInt()
            setTitle("GymStatisticsWorkoutOverlay")
        }
        enableDragging(button, manager, layout, position)
        try {
            manager.addView(button, layout)
            window = manager to button
        } catch (_: WindowManager.BadTokenException) {
            stop()
        } catch (_: SecurityException) {
            stop()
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

        fun snapOffset(offset: Int, maxOffset: Int): Int {
            val distanceToFarEdge = maxOffset - offset
            return when {
                minOf(offset, distanceToFarEdge) > snapDistance -> offset
                offset <= distanceToFarEdge -> 0
                else -> maxOffset
            }
        }

        fun moveOverlay(dx: Float, dy: Float, snap: Boolean) {
            val maxX = (screen.width() - button.width).coerceAtLeast(0)
            val maxY = (screen.height() - button.height).coerceAtLeast(0)
            val x = (initialRight - dx).roundToInt().coerceIn(0, maxX)
            val y = (initialBottom - dy).roundToInt().coerceIn(0, maxY)
            val nextX = if (snap) snapOffset(x, maxX) else x
            val nextY = if (snap) snapOffset(y, maxY) else y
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
        window?.let { (manager, button) -> manager.removeViewImmediate(button) }
        window = null
    }
}
