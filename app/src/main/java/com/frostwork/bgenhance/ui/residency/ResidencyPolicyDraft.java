package com.frostwork.bgenhance.ui.residency;

import com.frostwork.bgenhance.residency.model.AppResidencyPolicy;
import com.frostwork.bgenhance.residency.model.FreezePolicy;
import com.frostwork.bgenhance.residency.model.KillPolicy;
import com.frostwork.bgenhance.residency.model.RefreezePolicy;
import com.frostwork.bgenhance.residency.model.ResidencyMode;
import com.frostwork.bgenhance.residency.model.ResidencyPresets;
import com.frostwork.bgenhance.residency.model.ResourcePolicy;
import com.frostwork.bgenhance.residency.model.WakePolicy;
import java.util.Objects;

/** UI-only policy draft kept separate from the immutable runtime snapshot. */
public final class ResidencyPolicyDraft {
    private final boolean enabled;
    private final ResidencyMode mode;
    private final boolean killOverride;
    private final KillPolicy customKillPolicy;
    private final boolean freezeOverride;
    private final FreezePolicy customFreezePolicy;
    private final WakePolicy customWakePolicy;
    private final ResourcePolicy customResourcePolicy;
    private final RefreezePolicy customRefreezePolicy;

    public ResidencyPolicyDraft(
            boolean enabled,
            ResidencyMode mode,
            KillPolicy customKillPolicy,
            FreezePolicy customFreezePolicy,
            WakePolicy customWakePolicy,
            ResourcePolicy customResourcePolicy,
            RefreezePolicy customRefreezePolicy) {
        this(
                enabled,
                mode,
                inferKillOverride(mode, customKillPolicy),
                customKillPolicy,
                inferFreezeOverride(
                        mode,
                        customFreezePolicy,
                        customWakePolicy,
                        customResourcePolicy,
                        customRefreezePolicy),
                customFreezePolicy,
                customWakePolicy,
                customResourcePolicy,
                customRefreezePolicy);
    }

    public ResidencyPolicyDraft(
            boolean enabled,
            ResidencyMode mode,
            boolean killOverride,
            KillPolicy customKillPolicy,
            boolean freezeOverride,
            FreezePolicy customFreezePolicy,
            WakePolicy customWakePolicy,
            ResourcePolicy customResourcePolicy,
            RefreezePolicy customRefreezePolicy) {
        this.enabled = enabled;
        this.mode = Objects.requireNonNull(mode, "mode");
        this.killOverride = killOverride;
        this.customKillPolicy = Objects.requireNonNull(customKillPolicy, "customKillPolicy");
        this.freezeOverride = freezeOverride;
        this.customFreezePolicy = Objects.requireNonNull(
                customFreezePolicy, "customFreezePolicy");
        this.customWakePolicy = Objects.requireNonNull(customWakePolicy, "customWakePolicy");
        this.customResourcePolicy = Objects.requireNonNull(
                customResourcePolicy, "customResourcePolicy");
        this.customRefreezePolicy = Objects.requireNonNull(
                customRefreezePolicy, "customRefreezePolicy");
    }

    public static ResidencyPolicyDraft from(AppResidencyPolicy policy) {
        Objects.requireNonNull(policy, "policy");
        return new ResidencyPolicyDraft(
                policy.enabled(),
                policy.mode(),
                policy.killOverride(),
                policy.killPolicy(),
                policy.freezeOverride(),
                policy.freezePolicy(),
                policy.wakePolicy(),
                policy.resourcePolicy(),
                policy.refreezePolicy());
    }

    public AppResidencyPolicy toPolicy(String packageName) {
        return toPolicy(packageName, AppResidencyPolicy.PRIMARY_USER_ID);
    }

    public AppResidencyPolicy toPolicy(String packageName, int userId) {
        Objects.requireNonNull(packageName, "packageName");
        if (mode == ResidencyMode.CUSTOM) {
            return new AppResidencyPolicy(
                    packageName,
                    userId,
                    enabled,
                    mode,
                    killOverride,
                    freezeOverride,
                    customKillPolicy,
                    customFreezePolicy,
                    customWakePolicy,
                    customResourcePolicy,
                    customRefreezePolicy);
        }
        AppResidencyPolicy preset = ResidencyPresets.create(packageName, userId, mode);
        return new AppResidencyPolicy(
                packageName,
                userId,
                enabled,
                mode,
                preset.killOverride(),
                preset.freezeOverride(),
                preset.killPolicy(),
                preset.freezePolicy(),
                preset.wakePolicy(),
                preset.resourcePolicy(),
                preset.refreezePolicy());
    }

    public ResidencyPolicyDraft withEnabled(boolean nextEnabled) {
        return new ResidencyPolicyDraft(
                nextEnabled,
                mode,
                killOverride,
                customKillPolicy,
                freezeOverride,
                customFreezePolicy,
                customWakePolicy,
                customResourcePolicy,
                customRefreezePolicy);
    }

    public ResidencyPolicyDraft withKillOverride(boolean nextKillOverride) {
        return new ResidencyPolicyDraft(
                enabled,
                ResidencyAxisMapper.canonicalMode(
                        nextKillOverride,
                        customKillPolicy,
                        freezeOverride,
                        customFreezePolicy,
                        customWakePolicy,
                        customResourcePolicy,
                        customRefreezePolicy),
                nextKillOverride,
                customKillPolicy,
                freezeOverride,
                customFreezePolicy,
                customWakePolicy,
                customResourcePolicy,
                customRefreezePolicy);
    }

    public ResidencyPolicyDraft withFreezeOverride(boolean nextFreezeOverride) {
        return new ResidencyPolicyDraft(
                enabled,
                ResidencyAxisMapper.canonicalMode(
                        killOverride,
                        customKillPolicy,
                        nextFreezeOverride,
                        customFreezePolicy,
                        customWakePolicy,
                        customResourcePolicy,
                        customRefreezePolicy),
                killOverride,
                customKillPolicy,
                nextFreezeOverride,
                customFreezePolicy,
                customWakePolicy,
                customResourcePolicy,
                customRefreezePolicy);
    }

    public ResidencyPolicyDraft withKillPolicy(KillPolicy killPolicy) {
        return new ResidencyPolicyDraft(
                enabled,
                mode,
                killOverride,
                killPolicy,
                freezeOverride,
                customFreezePolicy,
                customWakePolicy,
                customResourcePolicy,
                customRefreezePolicy);
    }

    public ResidencyPolicyDraft withFreezePolicy(FreezePolicy freezePolicy) {
        return new ResidencyPolicyDraft(
                enabled,
                mode,
                killOverride,
                customKillPolicy,
                freezeOverride,
                freezePolicy,
                customWakePolicy,
                customResourcePolicy,
                customRefreezePolicy);
    }

    public ResidencyPolicyDraft withWakePolicy(WakePolicy wakePolicy) {
        return new ResidencyPolicyDraft(
                enabled,
                mode,
                killOverride,
                customKillPolicy,
                freezeOverride,
                customFreezePolicy,
                wakePolicy,
                customResourcePolicy,
                customRefreezePolicy);
    }

    public ResidencyPolicyDraft withResourcePolicy(ResourcePolicy resourcePolicy) {
        return new ResidencyPolicyDraft(
                enabled,
                mode,
                killOverride,
                customKillPolicy,
                freezeOverride,
                customFreezePolicy,
                customWakePolicy,
                resourcePolicy,
                customRefreezePolicy);
    }

    public ResidencyPolicyDraft withRefreezePolicy(RefreezePolicy refreezePolicy) {
        return new ResidencyPolicyDraft(
                enabled,
                mode,
                killOverride,
                customKillPolicy,
                freezeOverride,
                customFreezePolicy,
                customWakePolicy,
                customResourcePolicy,
                refreezePolicy);
    }

    public ResidencyPolicyDraft normalized() {
        ResidencyMode canonical = ResidencyAxisMapper.canonicalMode(
                killOverride,
                customKillPolicy,
                freezeOverride,
                customFreezePolicy,
                customWakePolicy,
                customResourcePolicy,
                customRefreezePolicy);
        return new ResidencyPolicyDraft(
                enabled,
                canonical,
                killOverride,
                customKillPolicy,
                freezeOverride,
                customFreezePolicy,
                customWakePolicy,
                customResourcePolicy,
                customRefreezePolicy);
    }

    public boolean enabled() { return enabled; }
    public ResidencyMode mode() { return mode; }
    public boolean killOverride() { return killOverride; }
    public KillPolicy customKillPolicy() { return customKillPolicy; }
    public boolean freezeOverride() { return freezeOverride; }
    public FreezePolicy customFreezePolicy() { return customFreezePolicy; }
    public WakePolicy customWakePolicy() { return customWakePolicy; }
    public ResourcePolicy customResourcePolicy() { return customResourcePolicy; }
    public RefreezePolicy customRefreezePolicy() { return customRefreezePolicy; }

    private static boolean inferKillOverride(ResidencyMode mode, KillPolicy killPolicy) {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(killPolicy, "killPolicy");
        if (mode == ResidencyMode.SYSTEM) return false;
        if (mode == ResidencyMode.BALANCED
                || mode == ResidencyMode.LOW_POWER
                || mode == ResidencyMode.ACTIVE) {
            return true;
        }
        return !KillPolicy.none().equals(killPolicy);
    }

    private static boolean inferFreezeOverride(
            ResidencyMode mode,
            FreezePolicy freezePolicy,
            WakePolicy wakePolicy,
            ResourcePolicy resourcePolicy,
            RefreezePolicy refreezePolicy) {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(freezePolicy, "freezePolicy");
        Objects.requireNonNull(wakePolicy, "wakePolicy");
        Objects.requireNonNull(resourcePolicy, "resourcePolicy");
        Objects.requireNonNull(refreezePolicy, "refreezePolicy");
        if (mode == ResidencyMode.SYSTEM) return false;
        if (mode == ResidencyMode.BALANCED
                || mode == ResidencyMode.LOW_POWER
                || mode == ResidencyMode.ACTIVE) {
            return true;
        }
        return !FreezePolicy.followSystem().equals(freezePolicy)
                || !WakePolicy.allowAll().equals(wakePolicy)
                || !ResourcePolicy.followSystem().equals(resourcePolicy)
                || !RefreezePolicy.followSystem().equals(refreezePolicy);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ResidencyPolicyDraft)) return false;
        ResidencyPolicyDraft that = (ResidencyPolicyDraft) other;
        return enabled == that.enabled
                && mode == that.mode
                && killOverride == that.killOverride
                && freezeOverride == that.freezeOverride
                && customKillPolicy.equals(that.customKillPolicy)
                && customFreezePolicy.equals(that.customFreezePolicy)
                && customWakePolicy.equals(that.customWakePolicy)
                && customResourcePolicy.equals(that.customResourcePolicy)
                && customRefreezePolicy.equals(that.customRefreezePolicy);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                enabled,
                mode,
                killOverride,
                customKillPolicy,
                freezeOverride,
                customFreezePolicy,
                customWakePolicy,
                customResourcePolicy,
                customRefreezePolicy);
    }
}
