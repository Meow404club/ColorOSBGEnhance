package com.frostwork.bgenhance.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.widget.TextView;
import com.frostwork.bgenhance.ModuleSettings;
import com.frostwork.bgenhance.R;
import com.frostwork.bgenhance.residency.config.GlobalFreezeConfig;
import com.google.android.material.slider.Slider;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GlobalSlidersActivityTest {
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        ModuleSettings.prefs(context).edit().clear().commit();
        ModuleSettings.ensureDefaults(context);
    }

    @Test
    public void globalKillSliderDerivesAllFiveStatesFromActualSwitches() {
        GlobalKillSettingsActivity activity = Robolectric.buildActivity(
                        GlobalKillSettingsActivity.class)
                .setup()
                .get();
        Slider slider = activity.findViewById(R.id.slider_global_kill);
        TextView title = activity.findViewById(R.id.text_kill_level_title);

        // Default is STANDARD (3 basic kill switches ON).
        assertEquals(1f, slider.getValue(), 0.01f);
        assertEquals(activity.getString(R.string.kill_level_standard), title.getText().toString());

        // Switching to NONE turns off all kill switches without touching global freeze.
        GlobalFreezeConfig fastFreeze = GlobalPolicyPresets.globalFreezeConfig(
                GlobalPolicyPresets.FreezeLevel.FAST_FREEZE);
        ModuleSettings.setGlobalFreezeConfig(context, fastFreeze);

        activity.commitKillLevel(GlobalPolicyPresets.KillLevel.NONE);
        assertEquals(0f, slider.getValue(), 0.01f);
        assertEquals(activity.getString(R.string.kill_level_none), title.getText().toString());
        assertFalse(ModuleSettings.getLocalBoolean(context, ModuleSettings.KEY_PERIODIC));
        assertEquals(fastFreeze, ModuleSettings.getGlobalFreezeConfig(context));

        // Pre-confirm risk switches and commit ALL -> derives ALL (not CUSTOM).
        android.content.SharedPreferences.Editor editor = ModuleSettings.prefs(context).edit();
        for (FeatureCatalog.FeatureSpec spec : FeatureCatalog.killSpecs()) {
            editor.putBoolean(FeatureCatalog.riskConfirmationKey(spec), true);
        }
        editor.commit();
        activity.commitKillLevel(GlobalPolicyPresets.KillLevel.ALL);
        assertEquals(3f, slider.getValue(), 0.01f);
        assertEquals(activity.getString(R.string.kill_level_all), title.getText().toString());
        assertTrue(ModuleSettings.getLocalBoolean(context, ModuleSettings.KEY_MEMORY_OVER));

        // Toggling one switch off transitions dynamically to CUSTOM.
        ModuleSettings.setBoolean(context, ModuleSettings.KEY_MEMORY_OVER, false);
        assertEquals(
                GlobalPolicyPresets.KillLevel.CUSTOM,
                GlobalPolicyPresets.deriveGlobalKillLevel(context, id -> false));
        activity.finish();
    }

    @Test
    public void globalFreezeBidirectionalSliderMovesBothAggressiveAndRelaxedWithoutTouchingKill() {
        GlobalFreezeSettingsActivity activity = Robolectric.buildActivity(
                        GlobalFreezeSettingsActivity.class)
                .setup()
                .get();
        Slider slider = activity.findViewById(R.id.slider_global_freeze);
        TextView title = activity.findViewById(R.id.text_freeze_level_title);

        // Default is SYSTEM_DEFAULT centered at tick 2.
        assertEquals(2f, slider.getValue(), 0.01f);
        assertEquals(activity.getString(R.string.freeze_level_system), title.getText().toString());

        // Move left to FAST_FREEZE (aggressive timing + refreeze, no wake throttling).
        activity.commitFreezeLevel(GlobalPolicyPresets.FreezeLevel.FAST_FREEZE);
        assertEquals(1f, slider.getValue(), 0.01f);
        assertEquals(activity.getString(R.string.freeze_level_fast), title.getText().toString());
        assertTrue(ModuleSettings.getGlobalFreezeConfig(context).freezePolicy().customTiming());
        assertTrue(ModuleSettings.getLocalBoolean(context, ModuleSettings.KEY_PERIODIC));

        // Move right to SCREEN_ON.
        activity.commitFreezeLevel(GlobalPolicyPresets.FreezeLevel.SCREEN_ON);
        assertEquals(3f, slider.getValue(), 0.01f);
        assertEquals(
                activity.getString(R.string.freeze_level_screen_on), title.getText().toString());
        assertTrue(ModuleSettings.getGlobalFreezeConfig(context).freezePolicy().lcdOnExemption());

        // Pre-confirm NEVER_FREEZE and move to tick 4 -> syncs legacy freeze flags and marks wake/refreeze inactive.
        ModuleSettings.prefs(context).edit()
                .putBoolean("confirmed_risk.global_freeze_never_freeze", true)
                .commit();
        activity.commitFreezeLevel(GlobalPolicyPresets.FreezeLevel.NEVER_FREEZE);
        assertEquals(4f, slider.getValue(), 0.01f);
        assertEquals(activity.getString(R.string.freeze_level_never), title.getText().toString());
        assertTrue(ModuleSettings.getGlobalFreezeConfig(context).freezePolicy().fullExemption());
        assertTrue(ModuleSettings.getLocalBoolean(context, ModuleSettings.KEY_HANS));
        assertTrue(ModuleSettings.getLocalBoolean(context, ModuleSettings.KEY_ANDROID_FREEZE));
        assertEquals(
                activity.getString(R.string.freeze_inactive_under_never),
                ((TextView) activity.findViewById(R.id.value_global_freeze_wake)).getText().toString());
        activity.finish();
    }
}
