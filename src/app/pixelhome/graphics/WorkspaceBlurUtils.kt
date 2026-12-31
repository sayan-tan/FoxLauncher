package app.pixelhome.graphics

import android.app.AppGlobals
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.PaintDrawable
import android.view.View
import android.view.ViewRootImpl
import android.view.Window
import androidx.core.graphics.ColorUtils
import androidx.core.util.Consumer
import app.pixelhome.util.function.TriConsumer
import com.android.internal.graphics.drawable.BackgroundBlurDrawable
import com.android.launcher3.Flags
import com.android.launcher3.Launcher
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.Utilities.getSystemProperty
import com.android.launcher3.Utilities.getSystemPropertyFlag
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Function

class WorkspaceBlurUtils {
    companion object {
        val Drawable.isBlurDrawable; get() = isBlurSupportedSDK && this is BackgroundBlurDrawable
        private var lastBlurDrawable: BackgroundBlurDrawable? = null;
        // Must be the first declaration
        @JvmStatic private val BLUR_TYPES: MutableList<BlurType> = mutableListOf<BlurType>()
        @JvmStatic val PREVIEW : BlurType = DetachedBlurType(20, false)
        @JvmStatic val NONE : BlurType = DetachedBlurType(0, false)
        @JvmStatic val SEARCH : BlurType = DetachedBlurType(88, false)

        enum class DRAWER_TYPES(val type: DrawerBlurType, val label: Int, val icon: Int) {
            GLASS(DrawerBlurType.GLASS, R.string.drawer_type_frosted, R.drawable.ic_pref_drawer_frosted),
            MICA(DrawerBlurType.MICA, R.string.drawer_type_mica, R.drawable.ic_pref_drawer_mica),
            NONE(DrawerBlurType.NONE, R.string.drawer_type_translucent, R.drawable.ic_pref_drawer_translucent);
        }

        /**
         * This must be called when the app is resumed in order for the drawables to be recreated.
         * TODO is this really needed?
         */
        @JvmStatic fun invalidate() {
            lastBlurDrawable = null
            for (blurType in BLUR_TYPES) blurType.invalidate()
        }

        @JvmStatic var blurType: DrawerBlurType = DrawerBlurType.GLASS
        @JvmStatic var blurRadius: Int = 100
        @JvmStatic var materialYouTint: Boolean = true

        /**
         * Returns configured blur type for app drawer.
         */
        @JvmStatic fun getDrawerBlur(): DrawerBlurType {
            return blurType;
        }

        /** Tint used by drawer-style sheets; widgets/popups consume this without changing drawer logic. */
        @JvmStatic fun drawerSurfaceColor(view: View): Int {
            val base = view.resources.getColor(getDrawerBlur().color, view.context.theme)
            if (!materialYouTint) return base
            val isNight = (view.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val accentRes = if (isNight) android.R.color.system_accent1_700 else android.R.color.system_accent1_200
            val accent = view.resources.getColor(accentRes, view.context.theme)
            // Keep Material You tint subtler than stock Pixel Launcher's heavy wash.
            return ColorUtils.setAlphaComponent(ColorUtils.blendARGB(base, accent, 0.12f), Color.alpha(base))
        }

        /**
         * Applies drawer blur + tint to a non-drawer surface (widget children stay XML; popups call this).
         * View-level blur so a small popup is not forced onto window-wide glass.
         */
        @JvmStatic @JvmOverloads
        fun applyDrawerStyleSurface(view: View, topRadius: Float, bottomRadius: Float = topRadius) {
            val drawerBlur = getDrawerBlur()
            val sheetBackground = PixelHomeLayerDrawable(PaintDrawable())
            val tint = sheetBackground.getTopLayer()
            tint.paint.color = drawerSurfaceColor(view)
            tint.setCornerRadii(floatArrayOf(
                topRadius, topRadius, topRadius, topRadius,
                bottomRadius, bottomRadius, bottomRadius, bottomRadius
            ))
            view.background = sheetBackground
            val applyBlur = Runnable {
                val viewRoot = if (isBlurSupportedSDK) view.viewRootImpl else null
                if (Flags.allAppsBlur() && drawerBlur.radius > 0 && viewRoot != null) {
                    // Dedicated drawable per view: sharing BlurType's per-ViewRootImpl drawable
                    // across popup containers and window blur causes SurfaceFlinger flicker.
                    val blurDrawable = viewRoot.createBackgroundBlurDrawable()
                    sheetBackground.setBottomLayer(blurDrawable) { d ->
                        d.setCornerRadius(topRadius, topRadius, bottomRadius, bottomRadius)
                        d.setBlurRadius(drawerBlur.radius)
                    }
                    return@Runnable
                }
                sheetBackground.setBottomLayer(null, null)
            }
            if (view.isAttachedToWindow) {
                applyBlur.run()
            } else {
                view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        v.removeOnAttachStateChangeListener(this)
                        applyBlur.run()
                    }
                    override fun onViewDetachedFromWindow(v: View) = Unit
                })
            }
        }

        @JvmStatic val isBlurSupportedOEM: Boolean by lazy {
            getSystemPropertyFlag("ro.surface_flinger.supports_background_blur", false) && !isBlurDisabled
        }

        @JvmStatic inline val isBlurSupportedSDK get() = Utilities.ATLEAST_S

        @JvmStatic val isBlurSupported get() = isBlurSupportedSDK && isBlurSupportedOEM

        private val isBlurDisabled: Boolean by lazy {
            var disabledProp = getSystemPropertyFlag("persist.sys.sf.disable_blurs", false)
            try {
                return@lazy android.provider.Settings.Global.getInt(
                    AppGlobals.getInitialApplication().contentResolver,
                    android.provider.Settings.Global.DISABLE_WINDOW_BLURS,
                    if (disabledProp) 1 else 0
                ) == 1;
            } catch (e: Exception) {
                return@lazy disabledProp;
            }
        }
    }

    abstract class BlurType(private val defaultRadius: Int, val blurWorkspace: Boolean) {
        open val radius: Int get() = defaultRadius
        init {BLUR_TYPES.add(this)}
        private var blurDrawableImpl : MutableMap<ViewRootImpl, BackgroundBlurDrawable> = ConcurrentHashMap()
        private var fallbackDrawableImpl : MutableMap<Int, PixelHomeLayerDrawable> = ConcurrentHashMap()
        /**
         * Built once per [BlurType]; captures only `this` (for [radius]), so [computeIfAbsent] can
         * reuse it instead of allocating a fresh lambda every frame.
         */
        private val blurFactory = Function<ViewRootImpl, BackgroundBlurDrawable> { viewRoot ->
            viewRoot.createBackgroundBlurDrawable().also {
                it.setBlurRadius(radius)
                createdDrawable = it
            }
        }
        private val fallbackFactory = Function<Int, PixelHomeLayerDrawable> { PixelHomeLayerDrawable() }
        /** Set by [blurFactory], which only runs on a miss; read and cleared right after. */
        private var createdDrawable: BackgroundBlurDrawable? = null
        private val viewRootProvider: View.() -> ViewRootImpl? =
            if (defaultRadius > 0) View::getViewRootImpl else { _: View -> null }
        fun invalidate() {
            blurDrawableImpl.clear()
            fallbackDrawableImpl.clear()
        }


        /**
         * @param block: param 1: blur drawable; param 2: is new; param 3: is different from last queried (global)
         */
        open fun withBlurDrawable(view: View, block: TriConsumer<BackgroundBlurDrawable, Boolean, Boolean>): Boolean {
            if (!isBlurSupportedSDK) return false;
            val viewRoot: ViewRootImpl? = viewRootProvider(view)
            if (viewRoot != null) {
                val blurDrawable = blurDrawableImpl.computeIfAbsent(viewRoot, blurFactory)
                val isNew = createdDrawable != null
                createdDrawable = null
                block.accept(blurDrawable, isNew, blurDrawable !== lastBlurDrawable)
                lastBlurDrawable = blurDrawable
            }
            //else if (fallback != null) fallbackDrawableImpl.computeIfAbsent(viewRoot, {PaintDrawable()});
            return viewRoot != null
        }

        @Suppress("RedundantNullableReturnType")
        fun withBlurDrawable(window: Window, block: TriConsumer<BackgroundBlurDrawable, Boolean, Boolean>): Boolean {
            val decorView: View? = window.decorView
            return if (decorView != null) withBlurDrawable(decorView, block) else false
        }

        fun withBlurDrawable(launcher: Launcher, block: TriConsumer<BackgroundBlurDrawable, Boolean, Boolean>): Boolean {
            val window: Window? = launcher.window
            return if (window != null) withBlurDrawable(window, block) else false
        }

        @Suppress("RedundantNullableReturnType")
        fun fallbackDrawable(window: Window): PixelHomeLayerDrawable {
            return fallbackDrawableImpl.computeIfAbsent(System.identityHashCode(window), fallbackFactory)
        }
    }

    private class DetachedBlurType(radius: Int, blurWorkspace: Boolean): BlurType(radius, blurWorkspace)

    sealed class DrawerBlurType(
        private val typeRadius: Int,
        blurWorkspace: Boolean,
        val sheetOnly: Boolean,
        val color: Int,
        val scrimColor: Int
    ) : BlurType(typeRadius, blurWorkspace) {
        override val radius: Int
            get() = if (typeRadius == 0) 0 else blurRadius

        object NONE : DrawerBlurType(0, false, false,
            R.color.drawer_sheet_color_none, R.color.drawer_scrim_color_none)
        object GLASS : DrawerBlurType(55, true, false,
            R.color.drawer_sheet_color_glass, R.color.drawer_scrim_color_glass)

        object MICA : DrawerBlurType(88, false, true,
            R.color.drawer_sheet_color_mica, android.R.color.transparent)
    }

    class PixelHomeLayerDrawable(private val topLayer: PaintDrawable = PaintDrawable()) : LayerDrawable(arrayOf(NO_OP_DRAWABLE, topLayer)) {
        companion object {
            const val BLUR_ID = 0
            const val TINT_ID = 1
            val NO_OP_DRAWABLE = object : Drawable() {
                override fun draw(canvas: Canvas) = Unit
                override fun setAlpha(alpha: Int) = Unit
                override fun setColorFilter(colorFilter: ColorFilter?) = Unit

                @Deprecated("Deprecated in API 29")
                override fun getOpacity(): Int = PixelFormat.TRANSPARENT
            }.apply {setVisible(false, false)}
        }

        init {
            setId(0, BLUR_ID)
            setId(1, TINT_ID)
        }

        /**
         * Sets the bottom layer.
         * If null is passed, NO_OP_DRAWABLE is used.
         * If the same instance is already set, nothing happens.
         */
        fun <E: Drawable> setBottomLayer(bottomLayer: E?, onApplyNew: Consumer<E>? = null) {
            val newBottom = bottomLayer ?: NO_OP_DRAWABLE.apply {setVisible(false, false)}
            val currentBottom = getDrawable(0)
            if (currentBottom === newBottom) return
            if (bottomLayer != null) onApplyNew?.accept(bottomLayer)
            setDrawable(0, newBottom)
            newBottom.setVisible(newBottom !== NO_OP_DRAWABLE, false)
            invalidateSelf()
        }

        /**
         * Returns the current bottom layer, or null if NO_OP is active.
         */
        fun getBottomLayer(): Drawable? {
            val current = getDrawable(0)
            return if (current === NO_OP_DRAWABLE) null else current
        }

        /**
         * Returns the current bottom layer, or null if NO_OP is active.
         */
        fun getTopLayer(): PaintDrawable {
            return getDrawable(1) as PaintDrawable
        }
    }
}