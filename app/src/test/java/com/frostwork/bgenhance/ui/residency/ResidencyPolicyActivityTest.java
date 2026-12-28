package com.frostwork.bgenhance.ui.residency;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.view.View;
import android.widget.TextView;
import com.frostwork.bgenhance.ModuleSettings;
import com.frostwork.bgenhance.R;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPackageManager;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public final class ResidencyPolicyActivityTest {
    private static final String ALLOWED_PACKAGE = "com.example.residency.allowed";
    private static final String RESTRICTED_PACKAGE = "com.example.residency.restricted";

    @Before
    @After
    public void clearSettings() {
        ModuleSettings.prefs(RuntimeEnvironment.getApplication()).edit().clear().commit();
    }

    @Test
    public void overallDisableLocksBothOverrideCardsButKeepsEnableRowActionable()
            throws Exception {
        install(ALLOWED_PACKAGE, 10_321);
        ActivityController<ResidencyPolicyActivity> controller = controller(ALLOWED_PACKAGE);
        ResidencyPolicyActivity activity = controller.get();
        awaitReady(activity);

        MaterialSwitch enabled = activity.findViewById(R.id.residency_policy_enabled);
        View enabledRow = activity.findViewById(R.id.residency_policy_enabled_row);
        MaterialSwitch killOverride = activity.findViewById(R.id.residency_kill_override_switch);
        MaterialSwitch freezeOverride =
                activity.findViewById(R.id.residency_freeze_override_switch);
        Slider killSlider = activity.findViewById(R.id.residency_kill_slider);

        assertTrue(enabled.isEnabled());
        assertEquals(enabled.isEnabled(), enabledRow.isEnabled());
        assertTrue(killOverride.isChecked());
        assertFalse(freezeOverride.isChecked());
        assertTrue(killSlider.isEnabled());

        enabled.setChecked(false);

        assertTrue(enabled.isEnabled());
        assertEquals(enabled.isEnabled(), enabledRow.isEnabled());
        assertTrue(enabledRow.isClickable());
        assertFalse(killOverride.isEnabled());
        assertFalse(freezeOverride.isEnabled());
        assertFalse(killSlider.isEnabled());
        assertFalse(activity.findViewById(R.id.residency_kill_section_row).isEnabled());

        assertTrue(enabledRow.performClick());
        assertTrue(enabled.isChecked());
        assertTrue(killOverride.isEnabled());
        assertTrue(freezeOverride.isEnabled());
        assertTrue(killSlider.isEnabled());
        controller.pause().stop().destroy();
    }

    @Test
    public void savingDisablesEnableRowAndOverrideCardsWithoutLeavingRippleOnlyActions()
            throws Exception {
        install(ALLOWED_PACKAGE, 10_322);
        ActivityController<ResidencyPolicyActivity> controller = controller(ALLOWED_PACKAGE);
        ResidencyPolicyActivity activity = controller.get();
        awaitReady(activity);

        activity.setBusy(true);

        MaterialSwitch enabled = activity.findViewById(R.id.residency_policy_enabled);
        View enabledRow = activity.findViewById(R.id.residency_policy_enabled_row);
        assertFalse(enabled.isEnabled());
        assertEquals(enabled.isEnabled(), enabledRow.isEnabled());
        assertFalse(enabledRow.isClickable());
        assertFalse(enabledRow.isFocusable());
        assertFalse(activity.findViewById(R.id.residency_kill_override_switch).isEnabled());
        assertFalse(activity.findViewById(R.id.residency_freeze_override_switch).isEnabled());
        controller.pause().stop().destroy();
    }

    @Test
    public void restrictedApplicationLocksBothCardsAndHidesApplyNotice()
            throws Exception {
        install(RESTRICTED_PACKAGE, 9_999);
        ActivityController<ResidencyPolicyActivity> controller = controller(RESTRICTED_PACKAGE);
        ResidencyPolicyActivity activity = controller.get();
        awaitReady(activity);

        MaterialSwitch enabled = activity.findViewById(R.id.residency_policy_enabled);
        View enabledRow = activity.findViewById(R.id.residency_policy_enabled_row);
        assertFalse(enabled.isEnabled());
        assertEquals(enabled.isEnabled(), enabledRow.isEnabled());
        assertFalse(enabledRow.isClickable());
        assertEquals(View.GONE,
                activity.findViewById(R.id.residency_policy_apply_notice).getVisibility());
        assertFalse(activity.findViewById(R.id.residency_kill_override_switch).isEnabled());
        assertFalse(activity.findViewById(R.id.residency_freeze_override_switch).isEnabled());
        controller.pause().stop().destroy();
    }

    @Test
    public void symmetricalSlidersToggleOverridesUpdateLiveTextAndLaunchDetailEditors()
            throws Exception {
        install(ALLOWED_PACKAGE, 10_323);
        ActivityController<ResidencyPolicyActivity> controller = controller(ALLOWED_PACKAGE);
        ResidencyPolicyActivity activity = controller.get();
        awaitReady(activity);

        assertFalse(activity.hasUnsavedChanges());
        assertEquals(View.VISIBLE,
                activity.findViewById(R.id.residency_kill_override_controls).getVisibility());
        assertEquals(View.GONE,
                activity.findViewById(R.id.residency_freeze_override_controls).getVisibility());
        assertEquals(View.VISIBLE,
                activity.findViewById(R.id.residency_freeze_follow_global_summary).getVisibility());

        // Turn ON freeze override -> expands bidirectional freeze slider at center (跟随系统).
        MaterialSwitch freezeOverride =
                activity.findViewById(R.id.residency_freeze_override_switch);
        freezeOverride.setChecked(true);
        assertTrue(activity.hasUnsavedChanges());
        assertEquals(View.VISIBLE,
                activity.findViewById(R.id.residency_freeze_override_controls).getVisibility());
        Slider freezeSlider = activity.findViewById(R.id.residency_freeze_slider);
        assertEquals(2f, freezeSlider.getValue(), 0.01f);
        assertEquals(activity.getString(R.string.freeze_level_system),
                ((TextView) activity.findViewById(R.id.residency_freeze_level_title))
                        .getText().toString());

        // Clicking kill detail row launches ResidencyPolicyDetailActivity.
        activity.findViewById(R.id.residency_kill_section_row).performClick();
        ShadowActivity shadowActivity = Shadow.extract(activity);
        Intent launched = shadowActivity.getNextStartedActivity();
        assertNotNull(launched);
        assertEquals(
                new ComponentName(activity, ResidencyPolicyDetailActivity.class),
                launched.getComponent());
        controller.pause().stop().destroy();
    }

    private static ActivityController<ResidencyPolicyActivity> controller(String packageName) {
        Intent intent = new Intent(
                RuntimeEnvironment.getApplication(), ResidencyPolicyActivity.class)
                .putExtra(ResidencyPolicyActivity.EXTRA_PACKAGE_NAME, packageName);
        return Robolectric.buildActivity(ResidencyPolicyActivity.class, intent).setup();
    }

    private static void awaitReady(ResidencyPolicyActivity activity) throws Exception {
        for (int attempt = 0; attempt < 300; attempt++) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
            if (activity.findViewById(R.id.residency_policy_content).getVisibility()
                    == View.VISIBLE) {
                return;
            }
            Thread.sleep(10L);
        }
        throw new AssertionError("residency policy did not finish loading");
    }

    private static void install(String packageName, int uid) {
        Application application = RuntimeEnvironment.getApplication();
        PackageInfo packageInfo = new PackageInfo();
        packageInfo.packageName = packageName;
        packageInfo.applicationInfo = new ApplicationInfo();
        packageInfo.applicationInfo.packageName = packageName;
        packageInfo.applicationInfo.uid = uid;
        ((ShadowPackageManager) Shadow.extract(application.getPackageManager()))
                .installPackage(packageInfo);
    }
}
