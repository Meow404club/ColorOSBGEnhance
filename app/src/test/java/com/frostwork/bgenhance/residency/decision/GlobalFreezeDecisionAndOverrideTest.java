package com.frostwork.bgenhance.residency.decision;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.pm.ApplicationInfo;
import com.frostwork.bgenhance.FeatureIds;
import com.frostwork.bgenhance.HookTargetIds;
import com.frostwork.bgenhance.residency.codec.ResidencyPolicyCodec;
import com.frostwork.bgenhance.residency.config.GlobalFeatureConfig;
import com.frostwork.bgenhance.residency.config.GlobalFreezeConfig;
import com.frostwork.bgenhance.residency.config.RuntimeConfigCodec;
import com.frostwork.bgenhance.residency.config.RuntimeConfigDocument;
import com.frostwork.bgenhance.residency.model.AppResidencyPolicy;
import com.frostwork.bgenhance.residency.model.FreezePolicy;
import com.frostwork.bgenhance.residency.model.FreezeSource;
import com.frostwork.bgenhance.residency.model.KillPolicy;
import com.frostwork.bgenhance.residency.model.RefreezeMode;
import com.frostwork.bgenhance.residency.model.RefreezePolicy;
import com.frostwork.bgenhance.residency.model.ResidencyMode;
import com.frostwork.bgenhance.residency.model.ResidencyPolicyDocument;
import com.frostwork.bgenhance.residency.model.ResidencyPresets;
import com.frostwork.bgenhance.residency.model.ResidencySectionPresets;
import com.frostwork.bgenhance.residency.model.ResourcePolicy;
import com.frostwork.bgenhance.residency.model.WakeChannelPolicy;
import com.frostwork.bgenhance.residency.model.WakeMode;
import com.frostwork.bgenhance.residency.model.WakePolicy;
import com.frostwork.bgenhance.residency.model.WakeSource;
import com.frostwork.bgenhance.residency.runtime.AndroidPackageUidSource;
import com.frostwork.bgenhance.residency.runtime.ResidencyHookRequirements;
import com.frostwork.bgenhance.residency.runtime.ResidencyIdentityIndex;
import com.frostwork.bgenhance.residency.runtime.ResidencyTarget;
import com.frostwork.bgenhance.residency.runtime.RuntimeConfigSnapshot;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GlobalFreezeDecisionAndOverrideTest {
    private static final String USER_APP = "com.example.thirdparty";
    private static final int USER_APP_UID = 10_321;
    private static final int USER_APP_CLONE_UID = 999 * 100_000 + 10_321;
    private static final String SYSTEM_PUSH_APP = "com.heytap.mcs";
    private static final int SYSTEM_PUSH_UID = 10_400;
    private static final String MODULE_APP = "com.frostwork.bgenhance";
    private static final int MODULE_UID = 10_450;

    private static GlobalFreezeConfig powerSavingGlobalFreeze() {
        return new GlobalFreezeConfig(
                new FreezePolicy(true, true, true, true, true, 60_000L, 60_000L,
                        false, false, false),
                new WakePolicy(
                        new WakeChannelPolicy(WakeMode.THROTTLE, 300_000L),
                        new WakeChannelPolicy(WakeMode.THROTTLE, 900_000L),
                        Collections.emptySet()),
                new RefreezePolicy(RefreezeMode.AFTER_WAKE,
                        60_000L, 60_000L, 120_000L, 60_000L, 60_000L, 60_000L, 60_000L),
                false);
    }

    private static GlobalFreezeConfig neverFreezeGlobal() {
        return new GlobalFreezeConfig(
                ResidencySectionPresets.freezePolicy(
                        ResidencySectionPresets.FreezePreset.NEVER_FREEZE),
                WakePolicy.allowAll(),
                new RefreezePolicy(RefreezeMode.DISABLED, 0L, 0L, 0L, 0L, 0L, 0L, 0L),
                true);
    }

    @Test
    public void perAppKillOverrideCanAllowKillEvenWhenGlobalAntiKillIsEnabled() {
        AppResidencyPolicy allowKillRule = new AppResidencyPolicy(
                USER_APP,
                0,
                true,
                ResidencyMode.CUSTOM,
                true,   // killOverride = true (explicitly overrides global)
                false,  // freezeOverride = false (follows global)
                KillPolicy.none(),
                FreezePolicy.followSystem(),
                WakePolicy.allowAll(),
                ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem());
        RuntimeConfigSnapshot snapshot = RuntimeConfigSnapshot.available(
                1L, true, true, false,
                Collections.singletonMap("block_oguard_kill", true),
                GlobalFreezeConfig.followSystem(),
                1L,
                Collections.singletonMap(USER_APP, allowKillRule));
        ResidencyIdentityIndex index = ResidencyIdentityIndex.build(
                snapshot,
                Collections.singletonMap(USER_APP, USER_APP_UID),
                Collections.singleton(10_321));
        ResidencyDecisionEngine engine = new ResidencyDecisionEngine(snapshot, index);

        KillDecision decision = engine.decideKill(
                new KillContext(
                        new ResidencyTarget(USER_APP, USER_APP_UID, -1),
                        KillContext.Path.OGUARD_KILL),
                "block_oguard_kill",
                true);

        assertEquals(KillDecision.Action.ALLOW_SYSTEM, decision.effectiveAction());
        assertEquals(DecisionReason.POLICY_ALLOWS_KILL, decision.trace().reason());
    }

    @Test
    public void perAppWithoutKillOverrideFollowsGlobalAntiKill() {
        AppResidencyPolicy freezeOnlyRule = new AppResidencyPolicy(
                USER_APP,
                0,
                true,
                ResidencyMode.CUSTOM,
                false,  // killOverride = false (follows global anti-kill)
                true,   // freezeOverride = true
                KillPolicy.none(),
                ResidencySectionPresets.freezePolicy(
                        ResidencySectionPresets.FreezePreset.NEVER_FREEZE),
                WakePolicy.allowAll(),
                ResourcePolicy.followSystem(),
                new RefreezePolicy(RefreezeMode.DISABLED, 0L, 0L, 0L, 0L, 0L, 0L, 0L));
        RuntimeConfigSnapshot snapshot = RuntimeConfigSnapshot.available(
                1L, true, true, false,
                Collections.singletonMap("block_oguard_kill", true),
                GlobalFreezeConfig.followSystem(),
                1L,
                Collections.singletonMap(USER_APP, freezeOnlyRule));
        ResidencyIdentityIndex index = ResidencyIdentityIndex.build(
                snapshot,
                Collections.singletonMap(USER_APP, USER_APP_UID),
                Collections.singleton(10_321));
        ResidencyDecisionEngine engine = new ResidencyDecisionEngine(snapshot, index);

        KillDecision decision = engine.decideKill(
                new KillContext(
                        new ResidencyTarget(USER_APP, USER_APP_UID, -1),
                        KillContext.Path.OGUARD_KILL),
                "block_oguard_kill",
                true);

        assertEquals(KillDecision.Action.BLOCK_ACTION, decision.effectiveAction());
        assertEquals(DecisionReason.GLOBAL_FEATURE_PROTECTS_KILL, decision.trace().reason());
    }

    @Test
    public void globalAggressiveFreezeAppliesToEligibleThirdPartyAppsAndCloneUsers() {
        RuntimeConfigSnapshot snapshot = RuntimeConfigSnapshot.available(
                1L, true, true, false,
                Collections.emptyMap(),
                powerSavingGlobalFreeze(),
                0L,
                Collections.emptyMap());
        ResidencyIdentityIndex index = ResidencyIdentityIndex.build(
                snapshot,
                Collections.emptyMap(),
                Collections.singleton(10_321));
        ResidencyDecisionEngine engine = new ResidencyDecisionEngine(snapshot, index);

        // UID-only HANS timing, wake, and refreeze callbacks work for both primary and clone user.
        ResidencyTarget primaryUidOnly = new ResidencyTarget(null, USER_APP_UID, -1);
        ResidencyTarget cloneUidOnly = new ResidencyTarget(null, USER_APP_CLONE_UID, -1);

        FreezeTimingDecision timing = engine.decideFreezeTiming(new FreezeTimingContext(
                primaryUidOnly, FreezeTimingContext.Transition.R_TO_M));
        assertEquals(FreezeTimingDecision.Action.APPLY_CUSTOM_TIMING, timing.effectiveAction());
        assertEquals(60_000L, timing.delayMs());
        assertEquals(DecisionReason.GLOBAL_FREEZE_CUSTOM_TIMING, timing.trace().reason());

        WakeDecision packetWake = engine.decideWake(new WakeContext(
                cloneUidOnly, WakeSource.PACKET));
        assertEquals(WakeDecision.Action.THROTTLE_WAKE, packetWake.effectiveAction());
        assertEquals(300_000L, packetWake.cooldownMs());
        assertEquals(DecisionReason.GLOBAL_WAKE_THROTTLED, packetWake.trace().reason());

        // Safe wake sources remain strictly allowed.
        WakeDecision inputWake = engine.decideWake(new WakeContext(
                primaryUidOnly, WakeSource.ACTIVITY_INPUT));
        assertEquals(WakeDecision.Action.ALLOW_SYSTEM, inputWake.effectiveAction());
        assertEquals(DecisionReason.SAFE_WAKE_SOURCE, inputWake.trace().reason());

        RefreezeDecision refreeze = engine.decideRefreeze(new RefreezeContext(
                cloneUidOnly, WakeSource.ALARM));
        assertEquals(RefreezeDecision.Action.SCHEDULE_REFREEZE, refreeze.effectiveAction());
        assertEquals(120_000L, refreeze.delayMs());
        assertEquals(DecisionReason.GLOBAL_REFREEZE_SCHEDULED, refreeze.trace().reason());
    }

    @Test
    public void globalFreezeNeverAffectsSystemPushModuleOrCoreUids() {
        RuntimeConfigSnapshot snapshot = RuntimeConfigSnapshot.available(
                1L, true, true, false,
                Collections.emptyMap(),
                powerSavingGlobalFreeze(),
                0L,
                Collections.emptyMap());
        ResidencyIdentityIndex index = ResidencyIdentityIndex.build(
                snapshot,
                Collections.emptyMap(),
                Collections.singleton(10_321));
        ResidencyDecisionEngine engine = new ResidencyDecisionEngine(snapshot, index);

        WakeDecision pushWake = engine.decideWake(new WakeContext(
                new ResidencyTarget(SYSTEM_PUSH_APP, SYSTEM_PUSH_UID, -1), WakeSource.PACKET));
        assertEquals(WakeDecision.Action.ALLOW_SYSTEM, pushWake.effectiveAction());
        assertEquals(DecisionReason.GLOBAL_FREEZE_INELIGIBLE, pushWake.trace().reason());

        WakeDecision moduleWake = engine.decideWake(new WakeContext(
                new ResidencyTarget(MODULE_APP, MODULE_UID, -1), WakeSource.PACKET));
        assertEquals(WakeDecision.Action.ALLOW_SYSTEM, moduleWake.effectiveAction());
        assertEquals(DecisionReason.GLOBAL_FREEZE_INELIGIBLE, moduleWake.trace().reason());

        WakeDecision coreWake = engine.decideWake(new WakeContext(
                new ResidencyTarget("android", 1000, -1), WakeSource.PACKET));
        assertEquals(WakeDecision.Action.ALLOW_SYSTEM, coreWake.effectiveAction());
        assertEquals(DecisionReason.SYSTEM_UID, coreWake.trace().reason());
    }

    @Test
    public void perAppFreezeOverrideTakesPrecedenceOverGlobalAggressiveFreeze() {
        // Global freeze is aggressive power-saving, but USER_APP explicitly overrides to System Default.
        AppResidencyPolicy optOutRule = new AppResidencyPolicy(
                USER_APP,
                0,
                true,
                ResidencyMode.CUSTOM,
                false,  // killOverride = false
                true,   // freezeOverride = true (explicitly follows system)
                KillPolicy.none(),
                FreezePolicy.followSystem(),
                WakePolicy.allowAll(),
                ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem());
        RuntimeConfigSnapshot snapshot = RuntimeConfigSnapshot.available(
                1L, true, true, false,
                Collections.emptyMap(),
                powerSavingGlobalFreeze(),
                1L,
                Collections.singletonMap(USER_APP, optOutRule));
        ResidencyIdentityIndex index = ResidencyIdentityIndex.build(
                snapshot,
                Collections.singletonMap(USER_APP, USER_APP_UID),
                Collections.singleton(10_321));
        ResidencyDecisionEngine engine = new ResidencyDecisionEngine(snapshot, index);

        WakeDecision wake = engine.decideWake(new WakeContext(
                new ResidencyTarget(USER_APP, USER_APP_UID, -1), WakeSource.PACKET));
        assertEquals(WakeDecision.Action.ALLOW_SYSTEM, wake.effectiveAction());
        assertEquals(DecisionReason.WAKE_FOLLOWS_SYSTEM, wake.trace().reason());

        FreezeTimingDecision timing = engine.decideFreezeTiming(new FreezeTimingContext(
                new ResidencyTarget(USER_APP, USER_APP_UID, -1),
                FreezeTimingContext.Transition.R_TO_M));
        assertEquals(FreezeTimingDecision.Action.FOLLOW_SYSTEM, timing.effectiveAction());
        assertEquals(DecisionReason.POLICY_FOLLOWS_FREEZE_TIMING, timing.trace().reason());
    }

    @Test
    public void perAppWithoutFreezeOverrideInheritsGlobalFreeze() {
        AppResidencyPolicy killOnlyRule = new AppResidencyPolicy(
                USER_APP,
                0,
                true,
                ResidencyMode.CUSTOM,
                true,   // killOverride = true
                false,  // freezeOverride = false (inherits global freeze!)
                KillPolicy.all(),
                FreezePolicy.followSystem(),
                WakePolicy.allowAll(),
                ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem());
        RuntimeConfigSnapshot snapshot = RuntimeConfigSnapshot.available(
                1L, true, true, false,
                Collections.emptyMap(),
                powerSavingGlobalFreeze(),
                1L,
                Collections.singletonMap(USER_APP, killOnlyRule));
        ResidencyIdentityIndex index = ResidencyIdentityIndex.build(
                snapshot,
                Collections.singletonMap(USER_APP, USER_APP_UID),
                Collections.singleton(10_321));
        ResidencyDecisionEngine engine = new ResidencyDecisionEngine(snapshot, index);

        WakeDecision wake = engine.decideWake(new WakeContext(
                new ResidencyTarget(USER_APP, USER_APP_UID, -1), WakeSource.PACKET));
        assertEquals(WakeDecision.Action.THROTTLE_WAKE, wake.effectiveAction());
        assertEquals(DecisionReason.GLOBAL_WAKE_THROTTLED, wake.trace().reason());
    }

    @Test
    public void globalNeverFreezeBlocksBothHansAndAndroidFreezer() {
        RuntimeConfigSnapshot snapshot = RuntimeConfigSnapshot.available(
                1L, true, true, false,
                Collections.emptyMap(),
                neverFreezeGlobal(),
                0L,
                Collections.emptyMap());
        ResidencyIdentityIndex index = ResidencyIdentityIndex.build(
                snapshot,
                Collections.emptyMap(),
                Collections.singleton(10_321));
        ResidencyDecisionEngine engine = new ResidencyDecisionEngine(snapshot, index);

        FreezeDecision hans = engine.decideFreeze(new FreezeContext(
                new ResidencyTarget(USER_APP, USER_APP_UID, -1),
                FreezeSource.NORMAL,
                FeatureIds.HANS,
                HookTargetIds.HANS_FREEZE_DISPATCH));
        assertEquals(FreezeDecision.Action.BLOCK_FREEZE, hans.effectiveAction());
        assertEquals(DecisionReason.GLOBAL_FREEZE_FULL_EXEMPTION, hans.trace().reason());

        FreezeDecision aosp = engine.decideFreeze(new FreezeContext(
                new ResidencyTarget(USER_APP, USER_APP_UID, -1),
                FreezeSource.NORMAL,
                FeatureIds.ANDROID_FREEZE,
                HookTargetIds.ANDROID_FREEZE));
        assertEquals(FreezeDecision.Action.BLOCK_FREEZE, aosp.effectiveAction());
        assertEquals(DecisionReason.GLOBAL_FREEZE_FULL_EXEMPTION, aosp.trace().reason());
    }

    @Test
    public void runtimeAndResidencyCodecsRoundTripGlobalFreezeAndOverrideFlags() {
        AppResidencyPolicy rule = new AppResidencyPolicy(
                USER_APP,
                999,
                true,
                ResidencyMode.CUSTOM,
                true,
                false,
                KillPolicy.none(),
                FreezePolicy.followSystem(),
                WakePolicy.allowAll(),
                ResourcePolicy.followSystem(),
                RefreezePolicy.followSystem());
        ResidencyPolicyDocument residency = new ResidencyPolicyDocument(
                ResidencyPolicyDocument.CURRENT_SCHEMA_VERSION,
                3L,
                true,
                ResidencyMode.BALANCED,
                Collections.singletonList(rule));
        GlobalFeatureConfig global = new GlobalFeatureConfig(
                true, false, false, "balanced", Collections.emptyMap(), powerSavingGlobalFreeze());
        RuntimeConfigDocument document = new RuntimeConfigDocument(
                RuntimeConfigDocument.DOCUMENT_TYPE,
                RuntimeConfigDocument.CURRENT_SCHEMA_VERSION,
                5L,
                1_700_000_000_000L,
                global,
                residency);

        RuntimeConfigCodec codec = new RuntimeConfigCodec();
        String json = codec.encode(document);
        RuntimeConfigDocument decoded = codec.decode(json);

        assertEquals(document, decoded);
        assertEquals(powerSavingGlobalFreeze(), decoded.global().globalFreeze());
        assertTrue(decoded.residency().rules().get(0).killOverride());
        assertFalse(decoded.residency().rules().get(0).freezeOverride());

        // Legacy rule JSON without killOverride/freezeOverride decodes with backward-compatible defaults.
        ResidencyPolicyCodec policyCodec = new ResidencyPolicyCodec();
        AppResidencyPolicy balanced = ResidencyPresets.create(USER_APP, ResidencyMode.BALANCED);
        String legacyJson = policyCodec.encode(new ResidencyPolicyDocument(
                ResidencyPolicyDocument.CURRENT_SCHEMA_VERSION, 1L, true,
                ResidencyMode.BALANCED, Collections.singletonList(balanced)))
                .replace(",\"killOverride\":true,\"freezeOverride\":true", "");
        AppResidencyPolicy decodedLegacy = policyCodec.decode(legacyJson).rules().get(0);
        assertTrue(decodedLegacy.killOverride());
        assertTrue(decodedLegacy.freezeOverride());
    }

    @Test
    public void eligibleAppIdClassifierExcludesSystemUpdatedSystemPersistentPushModuleAndShared() {
        ApplicationInfo normalApp = appInfo(USER_APP, 10_321, 0);
        ApplicationInfo systemApp = appInfo("com.coloros.systemapp", 10_322, ApplicationInfo.FLAG_SYSTEM);
        ApplicationInfo updatedSystem = appInfo("com.coloros.updated", 10_323, ApplicationInfo.FLAG_UPDATED_SYSTEM_APP);
        ApplicationInfo persistent = appInfo("com.example.persistent", 10_324, ApplicationInfo.FLAG_PERSISTENT);
        ApplicationInfo pushApp = appInfo(SYSTEM_PUSH_APP, 10_325, 0);
        ApplicationInfo moduleApp = appInfo(MODULE_APP, 10_326, 0);
        ApplicationInfo sharedNormal = appInfo("com.example.shared.user", 10_327, 0);
        ApplicationInfo sharedSystem = appInfo("com.example.shared.sys", 10_327, ApplicationInfo.FLAG_SYSTEM);
        ApplicationInfo coreUid = appInfo("android", 1000, ApplicationInfo.FLAG_SYSTEM);

        List<ApplicationInfo> apps = Arrays.asList(
                normalApp, systemApp, updatedSystem, persistent,
                pushApp, moduleApp, sharedNormal, sharedSystem, coreUid);
        Set<Integer> expected = new HashSet<>(Collections.singletonList(10_321));
        assertEquals(expected, AndroidPackageUidSource.classifyEligibleThirdPartyAppIds(apps));
    }

    @Test
    public void hookRequirementsIncludeGlobalFreezeTargets() {
        Set<String> required = ResidencyHookRequirements.forGlobalFreeze(powerSavingGlobalFreeze());
        assertTrue(required.contains(HookTargetIds.HANS_R_TO_M_TIMING));
        assertTrue(required.contains(HookTargetIds.HANS_M_TO_F_TIMING));
        assertTrue(required.contains(HookTargetIds.HANS_WAKE_DISPATCH));
        assertTrue(required.contains(HookTargetIds.ALARM_WAKE_DELIVERY));
    }

    private static ApplicationInfo appInfo(String pkg, int uid, int flags) {
        ApplicationInfo info = new ApplicationInfo();
        info.packageName = pkg;
        info.uid = uid;
        info.flags = flags;
        return info;
    }
}
