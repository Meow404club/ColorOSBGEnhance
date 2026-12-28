package com.frostwork.bgenhance.ui.residency;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import com.frostwork.bgenhance.R;
import com.frostwork.bgenhance.residency.model.AppResidencyPolicy;
import com.frostwork.bgenhance.residency.model.FreezePolicy;
import com.frostwork.bgenhance.residency.model.KillPolicy;
import com.frostwork.bgenhance.residency.model.RefreezePolicy;
import com.frostwork.bgenhance.residency.model.ResidencyMode;
import com.frostwork.bgenhance.residency.model.ResidencyPresets;
import com.frostwork.bgenhance.residency.model.ResourcePolicy;
import com.frostwork.bgenhance.residency.model.WakeChannelPolicy;
import com.frostwork.bgenhance.residency.model.WakeMode;
import com.frostwork.bgenhance.residency.model.WakePolicy;
import com.frostwork.bgenhance.ui.GlobalPolicyPresets;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public final class ResidencyAxisMapperTest {
    private static final String PKG = "com.example.axis";

    @Test
    public void canonicalModeNeverCollapsesActiveOverrideToSystem() {
        // Explicit per-app kill downgrade (不防杀) must stay CUSTOM so runtime overrides Global!
        assertEquals(ResidencyMode.CUSTOM, ResidencyAxisMapper.canonicalMode(
                true, KillPolicy.none(),
                false, FreezePolicy.followSystem(),
                WakePolicy.allowAll(), ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem()));

        // Explicit per-app freeze override to SYSTEM_DEFAULT must stay CUSTOM to override Global!
        assertEquals(ResidencyMode.CUSTOM, ResidencyAxisMapper.canonicalMode(
                false, KillPolicy.none(),
                true, FreezePolicy.followSystem(),
                WakePolicy.allowAll(), ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem()));

        // Only when BOTH overrides are OFF does canonicalMode collapse to SYSTEM.
        assertEquals(ResidencyMode.SYSTEM, ResidencyAxisMapper.canonicalMode(
                false, KillPolicy.all(),
                false, GlobalPolicyPresets.freezePolicy(GlobalPolicyPresets.FreezeLevel.NEVER_FREEZE),
                WakePolicy.allowAll(), ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem()));

        // Canonical preset combinations map back cleanly.
        assertEquals(ResidencyMode.BALANCED, ResidencyAxisMapper.canonicalMode(
                true, KillPolicy.all(),
                true, FreezePolicy.followSystem(),
                WakePolicy.allowAll(), ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem()));
        assertEquals(ResidencyMode.CUSTOM, ResidencyAxisMapper.canonicalMode(
                true, KillPolicy.all(),
                false, FreezePolicy.followSystem(),
                WakePolicy.allowAll(), ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem()));
        AppResidencyPolicy lowPower = ResidencyPresets.create(PKG, ResidencyMode.LOW_POWER);
        assertEquals(ResidencyMode.LOW_POWER, ResidencyAxisMapper.canonicalMode(
                lowPower.killOverride(), lowPower.killPolicy(),
                lowPower.freezeOverride(), lowPower.freezePolicy(),
                lowPower.wakePolicy(), lowPower.resourcePolicy(),
                lowPower.refreezePolicy()));
    }

    @Test
    public void fullExemptionMatchesNeverFreezeEvenWithNonDefaultWakeOrRefreeze() {
        AppResidencyPolicy policy = new AppResidencyPolicy(
                PKG, 0, true, ResidencyMode.CUSTOM,
                true, true,
                KillPolicy.all(),
                GlobalPolicyPresets.freezePolicy(GlobalPolicyPresets.FreezeLevel.NEVER_FREEZE),
                new WakePolicy(
                        new WakeChannelPolicy(WakeMode.THROTTLE, 300_000L),
                        WakeChannelPolicy.allow(),
                        Collections.emptySet()),
                ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem());

        assertEquals(ResidencyAxisMapper.FreezeAxis.NEVER_FREEZE,
                ResidencyAxisMapper.deriveFreezeAxis(policy));
        Context context = RuntimeEnvironment.getApplication();
        String summary = ResidencyAxisMapper.formatSummary(context, policy);
        assertEquals(
                context.getString(R.string.kill_level_all) + " · "
                        + context.getString(R.string.freeze_level_never),
                summary);
    }

    @Test
    public void summariesDescribeConcreteTraitsAndDowngradesClearly() {
        Context context = RuntimeEnvironment.getApplication();

        AppResidencyPolicy followAll = ResidencyPresets.create(PKG, ResidencyMode.SYSTEM);
        assertEquals(
                context.getString(R.string.residency_summary_all_follow_global),
                ResidencyAxisMapper.formatSummary(context, followAll));

        AppResidencyPolicy downgradeKill = new AppResidencyPolicy(
                PKG, 0, true, ResidencyMode.CUSTOM,
                true, false,
                KillPolicy.none(),
                FreezePolicy.followSystem(),
                WakePolicy.allowAll(), ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem());
        assertEquals(ResidencyAxisMapper.KillAxis.NONE,
                ResidencyAxisMapper.deriveKillAxis(downgradeKill));
        assertEquals(
                context.getString(R.string.kill_level_none) + " · "
                        + context.getString(R.string.residency_summary_freeze_follow_global),
                ResidencyAxisMapper.formatSummary(context, downgradeKill));

        AppResidencyPolicy customFreeze = new AppResidencyPolicy(
                PKG, 0, true, ResidencyMode.CUSTOM,
                false, true,
                KillPolicy.none(),
                new FreezePolicy(false, false, true, true, false, 0L, 0L, false, false, false),
                new WakePolicy(
                        new WakeChannelPolicy(WakeMode.THROTTLE, 300_000L),
                        WakeChannelPolicy.allow(),
                        Collections.emptySet()),
                ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem());
        String customSummary = ResidencyAxisMapper.formatSummary(context, customFreeze);
        assertTrue(customSummary.contains("阻止冻结(2项)"));
        assertTrue(customSummary.contains("限制唤醒"));
        assertNotEquals(ResidencyAxisMapper.BadgeTone.NEUTRAL,
                ResidencyAxisMapper.badgeTone(customFreeze));
    }
}
