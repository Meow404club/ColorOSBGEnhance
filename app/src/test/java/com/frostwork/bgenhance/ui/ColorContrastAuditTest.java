package com.frostwork.bgenhance.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import androidx.core.graphics.ColorUtils;
import com.frostwork.bgenhance.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public final class ColorContrastAuditTest {
    private static final double MIN_NORMAL_TEXT_CONTRAST = 4.5d;

    @Test
    public void semanticNoticesBadgesAndTilesMeetWcagAaInDayAndNightModes() {
        assertAllSemanticPairs(themedContext(false));
        assertAllSemanticPairs(themedContext(true));
    }

    @Test
    public void infoNoticeAndIconTileUseCalibratedSurfacesNotDynamicPrimaryContainer() {
        for (boolean night : new boolean[] { false, true }) {
            Context context = themedContext(night);
            GradientDrawable notice = (GradientDrawable) context.getDrawable(R.drawable.bg_notice_info);
            assertEquals(
                    context.getColor(R.color.status_info_bg),
                    notice.getColor().getDefaultColor());

            GradientDrawable tile = (GradientDrawable) context.getDrawable(R.drawable.bg_icon_tile);
            assertEquals(
                    context.getColor(R.color.icon_tile_blue_bg),
                    tile.getColor().getDefaultColor());

            View freezePage = LayoutInflater.from(context)
                    .inflate(R.layout.activity_global_freeze_settings, null, false);
            assertTextContrastOnInfoNotice(
                    context, freezePage.findViewById(R.id.global_freeze_scope_notice));
            assertTextContrastOnInfoNotice(
                    context, freezePage.findViewById(R.id.banner_master_disabled));

            View killPage = LayoutInflater.from(context)
                    .inflate(R.layout.activity_global_kill_settings, null, false);
            assertTextContrastOnInfoNotice(
                    context, killPage.findViewById(R.id.global_kill_scope_notice));
            assertTextContrastOnInfoNotice(
                    context, killPage.findViewById(R.id.banner_master_disabled));
        }
    }

    @Test
    public void ensureContrastRescuesLowContrastOemDynamicColorCombinations() {
        // Simulates ColorOS dark-mode vivid cyan container (#00C4FA) with light cyan/white text.
        int neonCyanContainer = Color.parseColor("#00C4FA");
        int lightCyanText = Color.parseColor("#9EC3FF");
        int fixedOnCyan = UiUtils.ensureContrast(lightCyanText, neonCyanContainer);
        assertTrue(
                "contrast=" + ColorUtils.calculateContrast(fixedOnCyan, neonCyanContainer),
                ColorUtils.calculateContrast(fixedOnCyan, neonCyanContainer) >= MIN_NORMAL_TEXT_CONTRAST);

        // Simulates bright yellow dynamic accent (#FFEE58) on light mode white card (#FFFFFF).
        int brightYellow = Color.parseColor("#FFEE58");
        int fixedOnWhite = UiUtils.ensureContrast(brightYellow, Color.WHITE);
        assertTrue(
                "contrast=" + ColorUtils.calculateContrast(fixedOnWhite, Color.WHITE),
                ColorUtils.calculateContrast(fixedOnWhite, Color.WHITE) >= MIN_NORMAL_TEXT_CONTRAST);

        // Already accessible colors pass through untouched.
        int accessibleBlue = Color.parseColor("#1657BD");
        assertEquals(accessibleBlue, UiUtils.ensureContrast(accessibleBlue, Color.WHITE));
    }

    private static void assertAllSemanticPairs(Context context) {
        assertPair(context, "info", R.color.status_info_text, R.color.status_info_bg);
        assertPair(context, "info_item_title", R.color.item_title, R.color.status_info_bg);
        assertPair(context, "warning", R.color.banner_warning_text, R.color.banner_warning);
        assertPair(context, "status_warning", R.color.banner_warning_text, R.color.status_warning_bg);
        assertPair(context, "success", R.color.status_success_text, R.color.status_success_bg);
        assertPair(context, "error", R.color.status_error_text, R.color.status_error_bg);
        assertPair(context, "mode_balanced", R.color.mode_balanced_text, R.color.mode_balanced_bg);
        assertPair(context, "mode_low_power", R.color.mode_low_power_text, R.color.mode_low_power_bg);
        assertPair(context, "mode_active", R.color.mode_active_text, R.color.mode_active_bg);
        assertPair(context, "mode_custom", R.color.mode_custom_text, R.color.mode_custom_bg);
        assertPair(context, "chip_neutral", R.color.chip_text, R.color.chip_neutral);
        assertPair(context, "risk_recommended", R.color.risk_recommended_text, R.color.risk_recommended_bg);
        assertPair(context, "risk_medium", R.color.risk_medium_text, R.color.risk_medium_bg);
        assertPair(context, "risk_high", R.color.risk_high_text, R.color.risk_high_bg);
        assertPair(context, "risk_very_high", R.color.risk_very_high_text, R.color.risk_very_high_bg);
        assertPair(context, "risk_experimental", R.color.risk_experimental_text, R.color.risk_experimental_bg);
        assertPair(context, "icon_tile_blue", R.color.brand, R.color.icon_tile_blue_bg);
        assertPair(context, "icon_tile_green", R.color.status_success_text, R.color.icon_tile_green_bg);
        assertPair(context, "icon_tile_amber", R.color.warning, R.color.icon_tile_amber_bg);
        assertPair(context, "icon_tile_violet", R.color.experimental, R.color.icon_tile_violet_bg);
        assertPair(context, "card_title", R.color.item_title, R.color.card_bg);
        assertPair(context, "card_summary", R.color.item_summary, R.color.card_bg);
        assertPair(context, "card_brand", R.color.brand, R.color.card_bg);
    }

    private static void assertTextContrastOnInfoNotice(Context context, TextView view) {
        int bg = context.getColor(R.color.status_info_bg);
        int fg = view.getCurrentTextColor();
        double contrast = ColorUtils.calculateContrast(fg, bg);
        assertTrue("Notice contrast too low: " + contrast, contrast >= MIN_NORMAL_TEXT_CONTRAST);
    }

    private static void assertPair(Context context, String label, int fgRes, int bgRes) {
        int fg = context.getColor(fgRes);
        int bg = context.getColor(bgRes);
        double contrast = ColorUtils.calculateContrast(fg, bg);
        assertTrue(label + " contrast=" + contrast, contrast >= MIN_NORMAL_TEXT_CONTRAST);
    }

    private static Context themedContext(boolean night) {
        Application app = RuntimeEnvironment.getApplication();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (night ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        return new ContextThemeWrapper(app.createConfigurationContext(config), R.style.AppTheme);
    }
}
