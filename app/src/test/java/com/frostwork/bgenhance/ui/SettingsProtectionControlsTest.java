package com.frostwork.bgenhance.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.frostwork.bgenhance.ModuleSettings;
import com.frostwork.bgenhance.R;
import com.frostwork.bgenhance.ui.residency.ResidencyAppsActivity;
import com.google.android.material.materialswitch.MaterialSwitch;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public final class SettingsProtectionControlsTest {
    @Before
    @After
    public void clearSettings() {
        ModuleSettings.prefs(RuntimeEnvironment.getApplication()).edit().clear().commit();
    }

    @Test
    public void homePortalNavigatesDirectlyToIndependentGlobalKillFreezeAndAppsPages() {
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class)
                .setup()
                .get();
        ShadowActivity shadow = Shadow.extract(activity);

        activity.findViewById(R.id.row_global_kill).performClick();
        Intent killIntent = shadow.getNextStartedActivity();
        assertNotNull(killIntent);
        assertEquals(new ComponentName(activity, GlobalKillSettingsActivity.class),
                killIntent.getComponent());

        activity.findViewById(R.id.row_freeze).performClick();
        Intent freezeIntent = shadow.getNextStartedActivity();
        assertNotNull(freezeIntent);
        assertEquals(new ComponentName(activity, GlobalFreezeSettingsActivity.class),
                freezeIntent.getComponent());

        activity.findViewById(R.id.row_residency).performClick();
        Intent appsIntent = shadow.getNextStartedActivity();
        assertNotNull(appsIntent);
        assertEquals(new ComponentName(activity, ResidencyAppsActivity.class),
                appsIntent.getComponent());
        activity.finish();
    }

    @Test
    public void homePortalDisplaysSynchronizedDualAxisSummariesAndZeroJumpHeroStates() {
        Context context = RuntimeEnvironment.getApplication();
        ModuleSettings.ensureDefaults(context);
        ModuleSettings.setGlobalFreezeConfig(
                context,
                GlobalPolicyPresets.globalFreezeConfig(
                        GlobalPolicyPresets.FreezeLevel.POWER_SAVING));

        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class)
                .setup()
                .get();

        // Global Kill summary matches GlobalPolicyPresets (default Standard = 3 / visible).
        int visibleKill = FeatureCatalog.killSpecs().size();
        assertEquals(
                activity.getString(R.string.global_kill_preset_with_count,
                        activity.getString(R.string.kill_level_standard), 3, visibleKill),
                ((TextView) activity.findViewById(R.id.status_global_kill)).getText().toString());
        // Global Freeze summary matches bidirectional GlobalFreezeConfig.
        assertEquals(
                activity.getString(R.string.freeze_level_power_saving),
                ((TextView) activity.findViewById(R.id.status_freeze)).getText().toString());
        // Empty per-app list clearly states all apps follow global.
        assertEquals(
                activity.getString(R.string.residency_home_empty),
                ((TextView) activity.findViewById(R.id.status_residency)).getText().toString());

        // Hero absorbs Dry-Run & Paused states with zero popping banners on Home.
        assertNull(activity.findViewById(R.id.banner_master_disabled));
        assertNull(activity.findViewById(R.id.banner_dry_run));

        activity.renderHeadline(HomeDiagnosticsStatus.HeadlineState.ACTIVE);
        assertEquals(activity.getString(R.string.status_active),
                ((TextView) activity.findViewById(R.id.text_module_status)).getText().toString());

        activity.findViewById(R.id.row_dry_run).performClick();
        activity.renderHeadline(HomeDiagnosticsStatus.HeadlineState.ACTIVE);
        assertEquals(activity.getString(R.string.status_active_dry_run),
                ((TextView) activity.findViewById(R.id.text_module_status)).getText().toString());
        assertEquals(View.VISIBLE,
                activity.findViewById(R.id.text_module_summary).getVisibility());

        activity.findViewById(R.id.row_master).performClick();
        activity.renderHeadline(HomeDiagnosticsStatus.HeadlineState.ACTIVE);
        assertEquals(activity.getString(R.string.status_paused),
                ((TextView) activity.findViewById(R.id.text_module_status)).getText().toString());
        activity.finish();
    }

    @Test
    public void masterOffLocksGlobalEditorsAndDryRunButKeepsAppPoliciesAvailable() {
        Context context = RuntimeEnvironment.getApplication();
        ModuleSettings.prefs(context).edit()
                .putBoolean(ModuleSettings.KEY_MASTER_ENABLE, false)
                .putBoolean(ModuleSettings.KEY_DRY_RUN, true)
                .commit();
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class)
                .setup()
                .get();

        assertFalse(activity.findViewById(R.id.row_global_kill).isEnabled());
        assertFalse(activity.findViewById(R.id.row_freeze).isEnabled());
        assertEquals(0.55f, activity.findViewById(R.id.card_home_global).getAlpha(), 0f);
        assertFalse(((MaterialSwitch) activity.findViewById(R.id.switch_dry_run)).isEnabled());
        assertFalse(activity.findViewById(R.id.row_dry_run).isEnabled());
        assertTrue(activity.findViewById(R.id.row_residency).isEnabled());
        assertTrue(ModuleSettings.getLocalBoolean(activity, ModuleSettings.KEY_DRY_RUN));

        activity.findViewById(R.id.row_master).performClick();

        assertTrue(activity.findViewById(R.id.row_global_kill).isEnabled());
        assertTrue(activity.findViewById(R.id.row_freeze).isEnabled());
        assertEquals(1f, activity.findViewById(R.id.card_home_global).getAlpha(), 0f);
        assertTrue(((MaterialSwitch) activity.findViewById(R.id.switch_dry_run)).isEnabled());
        assertTrue(activity.findViewById(R.id.row_dry_run).isEnabled());
        activity.finish();
    }

    @Test
    public void disabledDryRunRowCannotChangeTheStoredValue() {
        Context context = RuntimeEnvironment.getApplication();
        ModuleSettings.prefs(context).edit()
                .putBoolean(ModuleSettings.KEY_MASTER_ENABLE, false)
                .putBoolean(ModuleSettings.KEY_DRY_RUN, false)
                .commit();
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class)
                .setup()
                .get();

        activity.findViewById(R.id.row_dry_run).performClick();
        assertFalse(ModuleSettings.getLocalBoolean(
                activity, ModuleSettings.KEY_DRY_RUN));
        activity.finish();
    }

    @Test
    public void featurePageLocksEnabledUnsupportedRowsWhenMasterIsOff() {
        Context context = RuntimeEnvironment.getApplication();
        ModuleSettings.prefs(context).edit()
                .putBoolean(ModuleSettings.KEY_MASTER_ENABLE, false)
                .putBoolean(ModuleSettings.KEY_DRY_RUN, true)
                .putBoolean(ModuleSettings.KEY_FAST_CAMERA_START, true)
                .putString(ModuleSettings.KEY_ACTIVE_PRESET, ModuleSettings.PRESET_CUSTOM)
                .commit();
        Intent intent = new Intent(context, FeatureSettingsActivity.class)
                .putExtra(FeatureSettingsActivity.EXTRA_GROUP, FeatureCatalog.GROUP_FAST_CLEAR);
        FeatureSettingsActivity activity = Robolectric.buildActivity(
                        FeatureSettingsActivity.class, intent)
                .setup()
                .get();

        assertEquals(View.VISIBLE,
                activity.findViewById(R.id.banner_master_disabled).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.banner_dry_run).getVisibility());
        SettingSwitchRow firstRow = findFirst(
                activity.findViewById(R.id.card_container), SettingSwitchRow.class);
        assertNotNull(firstRow);
        MaterialSwitch firstSwitch = findFirst(firstRow, MaterialSwitch.class);
        assertNotNull(firstSwitch);
        assertTrue(firstSwitch.isChecked());
        assertFalse(firstSwitch.isEnabled());

        firstRow.showUnsupported(true);
        firstRow.setRowEnabled(false);
        assertFalse(firstSwitch.isEnabled());
        activity.finish();
    }

    @Test
    public void featurePageSuppressesTransientConfigPendingNoticeDuringEditGraceWindow() {
        Context context = RuntimeEnvironment.getApplication();
        ModuleSettings.prefs(context).edit()
                .putBoolean(ModuleSettings.KEY_MASTER_ENABLE, true)
                .putBoolean(ModuleSettings.KEY_FAST_CAMERA_START, true)
                .putInt(ModuleSettings.KEY_CONFIG_REVISION, 5)
                .putLong(ModuleSettings.KEY_CONFIG_UPDATED_AT, System.currentTimeMillis())
                .putString(ModuleSettings.KEY_ACTIVE_PRESET, ModuleSettings.PRESET_CUSTOM)
                .commit();
        Intent intent = new Intent(context, FeatureSettingsActivity.class)
                .putExtra(FeatureSettingsActivity.EXTRA_GROUP, FeatureCatalog.GROUP_FAST_CLEAR);
        FeatureSettingsActivity activity = Robolectric.buildActivity(
                        FeatureSettingsActivity.class, intent)
                .setup()
                .get();
        TextView notice = activity.findViewById(R.id.feature_effect_notice);
        notice.setVisibility(View.GONE);

        // Transient pending sync within grace window stays hidden to avoid layout jump.
        activity.renderEffectNoticeMessage(R.string.effect_config_pending);
        assertEquals(View.GONE, notice.getVisibility());

        // Real hard errors are never suppressed during the grace window.
        activity.renderEffectNoticeMessage(R.string.effect_config_error);
        assertEquals(View.VISIBLE, notice.getVisibility());
        assertEquals(activity.getString(R.string.effect_config_error),
                notice.getText().toString());

        // Once the grace window has elapsed, persistent pending sync is shown truthfully.
        notice.setVisibility(View.GONE);
        ModuleSettings.prefs(context).edit()
                .putLong(ModuleSettings.KEY_CONFIG_UPDATED_AT,
                        System.currentTimeMillis()
                                - FeatureSettingsActivity.PENDING_NOTICE_GRACE_MS - 500L)
                .commit();
        activity.renderEffectNoticeMessage(R.string.effect_config_pending);
        assertEquals(View.VISIBLE, notice.getVisibility());
        assertEquals(activity.getString(R.string.effect_config_pending),
                notice.getText().toString());
        activity.finish();
    }

    @Test
    public void corruptedResidencyJsonDoesNotCrashHomeDiagnosticsRender() {
        Context context = RuntimeEnvironment.getApplication();
        ModuleSettings.prefs(context).edit()
                .putString(ModuleSettings.KEY_RESIDENCY_POLICY_JSON, "{corrupted-json")
                .commit();
        SettingsActivity activity = Robolectric.buildActivity(SettingsActivity.class)
                .setup()
                .get();
        HomeDiagnosticsViewModel.State state = HomeDiagnosticsViewModel.State.content(
                com.frostwork.bgenhance.diagnostics.RecentBehaviorStats.fromAggregateRows(
                        java.util.Collections.emptyList(), false),
                new com.frostwork.bgenhance.diagnostics.DiagnosticsQuery.HookStatePage(
                        java.util.Collections.emptyList(), ""));

        activity.renderHomeDiagnostics(state);

        assertEquals(activity.getString(R.string.residency_home_unavailable),
                ((TextView) activity.findViewById(R.id.status_residency)).getText().toString());
        activity.finish();
    }

    private static <T extends View> T findFirst(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                T match = findFirst(group.getChildAt(index), type);
                if (match != null) return match;
            }
        }
        return null;
    }
}
