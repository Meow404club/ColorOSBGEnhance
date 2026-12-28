package com.frostwork.bgenhance.residency.config;

import com.frostwork.bgenhance.residency.model.FreezePolicy;
import com.frostwork.bgenhance.residency.model.RefreezeMode;
import com.frostwork.bgenhance.residency.model.RefreezePolicy;
import com.frostwork.bgenhance.residency.model.ResidencySectionPresets;
import com.frostwork.bgenhance.residency.model.WakePolicy;
import java.util.Objects;

/**
 * Immutable global default freeze, wake, and refreeze configuration applied to eligible
 * third-party applications that do not have a higher-priority per-application freeze override.
 */
public final class GlobalFreezeConfig {
    private static final GlobalFreezeConfig FOLLOW_SYSTEM = new GlobalFreezeConfig(
            FreezePolicy.followSystem(),
            WakePolicy.allowAll(),
            RefreezePolicy.followSystem(),
            false);

    private final FreezePolicy freezePolicy;
    private final WakePolicy wakePolicy;
    private final RefreezePolicy refreezePolicy;
    private final boolean blockAndroidFreeze;

    public GlobalFreezeConfig(
            FreezePolicy freezePolicy,
            WakePolicy wakePolicy,
            RefreezePolicy refreezePolicy,
            boolean blockAndroidFreeze) {
        this.freezePolicy = Objects.requireNonNull(freezePolicy, "freezePolicy");
        this.wakePolicy = Objects.requireNonNull(wakePolicy, "wakePolicy");
        this.refreezePolicy = Objects.requireNonNull(refreezePolicy, "refreezePolicy");
        this.blockAndroidFreeze = blockAndroidFreeze;
    }

    public static GlobalFreezeConfig followSystem() {
        return FOLLOW_SYSTEM;
    }

    /** Synthesizes an equivalent global freeze policy from legacy 2.0.0 boolean switches. */
    public static GlobalFreezeConfig fromLegacyFlags(
            boolean blockHans, boolean blockSuper, boolean blockAndroid) {
        if (!blockHans && !blockSuper && !blockAndroid) {
            return FOLLOW_SYSTEM;
        }
        if (blockHans && blockSuper && blockAndroid) {
            return new GlobalFreezeConfig(
                    ResidencySectionPresets.freezePolicy(
                            ResidencySectionPresets.FreezePreset.NEVER_FREEZE),
                    WakePolicy.allowAll(),
                    new RefreezePolicy(RefreezeMode.DISABLED, 0L, 0L, 0L, 0L, 0L, 0L, 0L),
                    true);
        }
        FreezePolicy freeze = new FreezePolicy(
                !blockHans,
                !blockHans,
                !blockSuper,
                !blockHans,
                false,
                0L,
                0L,
                false,
                false,
                false);
        return new GlobalFreezeConfig(
                freeze,
                WakePolicy.allowAll(),
                RefreezePolicy.followSystem(),
                blockAndroid);
    }

    public FreezePolicy freezePolicy() { return freezePolicy; }
    public WakePolicy wakePolicy() { return wakePolicy; }
    public RefreezePolicy refreezePolicy() { return refreezePolicy; }
    public boolean blockAndroidFreeze() { return blockAndroidFreeze; }

    public boolean isFollowSystem() {
        return FreezePolicy.followSystem().equals(freezePolicy)
                && WakePolicy.allowAll().equals(wakePolicy)
                && RefreezePolicy.followSystem().equals(refreezePolicy)
                && !blockAndroidFreeze;
    }

    public boolean isActive() {
        return !isFollowSystem();
    }

    public boolean blocksHansFreeze() {
        return freezePolicy.fullExemption()
                || !freezePolicy.allowNormalFreeze()
                || !freezePolicy.allowFastFreeze()
                || !freezePolicy.allowPreloadFreeze();
    }

    public boolean blocksSuperFreeze() {
        return freezePolicy.fullExemption() || !freezePolicy.allowSuperFreeze();
    }

    public boolean blocksAndroidFreeze() {
        return freezePolicy.fullExemption() || blockAndroidFreeze;
    }

    public GlobalFreezeConfig withFreezePolicy(FreezePolicy nextFreeze, boolean nextAndroidBlock) {
        return new GlobalFreezeConfig(nextFreeze, wakePolicy, refreezePolicy, nextAndroidBlock);
    }

    public GlobalFreezeConfig withWakePolicy(WakePolicy nextWake) {
        return new GlobalFreezeConfig(freezePolicy, nextWake, refreezePolicy, blockAndroidFreeze);
    }

    public GlobalFreezeConfig withRefreezePolicy(RefreezePolicy nextRefreeze) {
        return new GlobalFreezeConfig(freezePolicy, wakePolicy, nextRefreeze, blockAndroidFreeze);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof GlobalFreezeConfig)) return false;
        GlobalFreezeConfig that = (GlobalFreezeConfig) other;
        return blockAndroidFreeze == that.blockAndroidFreeze
                && freezePolicy.equals(that.freezePolicy)
                && wakePolicy.equals(that.wakePolicy)
                && refreezePolicy.equals(that.refreezePolicy);
    }

    @Override
    public int hashCode() {
        return Objects.hash(freezePolicy, wakePolicy, refreezePolicy, blockAndroidFreeze);
    }
}
