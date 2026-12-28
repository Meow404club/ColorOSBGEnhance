package com.frostwork.bgenhance.residency.model;

import java.util.Objects;

/** Complete persisted policy for one application package in one Android user. */
public final class AppResidencyPolicy {
    public static final int PRIMARY_USER_ID = 0;

    private final AppInstanceKey instanceKey;
    private final boolean enabled;
    private final ResidencyMode mode;
    private final boolean killOverride;
    private final boolean freezeOverride;
    private final KillPolicy killPolicy;
    private final FreezePolicy freezePolicy;
    private final WakePolicy wakePolicy;
    private final ResourcePolicy resourcePolicy;
    private final RefreezePolicy refreezePolicy;

    public AppResidencyPolicy(
            String packageName,
            boolean enabled,
            ResidencyMode mode,
            KillPolicy killPolicy,
            FreezePolicy freezePolicy,
            WakePolicy wakePolicy,
            ResourcePolicy resourcePolicy,
            RefreezePolicy refreezePolicy) {
        this(packageName, PRIMARY_USER_ID, enabled, mode, killPolicy, freezePolicy, wakePolicy,
                resourcePolicy, refreezePolicy);
    }

    public AppResidencyPolicy(
            String packageName,
            int userId,
            boolean enabled,
            ResidencyMode mode,
            KillPolicy killPolicy,
            FreezePolicy freezePolicy,
            WakePolicy wakePolicy,
            ResourcePolicy resourcePolicy,
            RefreezePolicy refreezePolicy) {
        this(
                packageName,
                userId,
                enabled,
                mode,
                defaultKillOverride(mode, killPolicy),
                defaultFreezeOverride(mode),
                killPolicy,
                freezePolicy,
                wakePolicy,
                resourcePolicy,
                refreezePolicy);
    }

    public AppResidencyPolicy(
            String packageName,
            int userId,
            boolean enabled,
            ResidencyMode mode,
            boolean killOverride,
            boolean freezeOverride,
            KillPolicy killPolicy,
            FreezePolicy freezePolicy,
            WakePolicy wakePolicy,
            ResourcePolicy resourcePolicy,
            RefreezePolicy refreezePolicy) {
        this.instanceKey = new AppInstanceKey(packageName, userId);
        this.enabled = enabled;
        this.mode = Objects.requireNonNull(mode, "mode");
        this.killPolicy = Objects.requireNonNull(killPolicy, "killPolicy");
        this.freezePolicy = Objects.requireNonNull(freezePolicy, "freezePolicy");
        this.wakePolicy = Objects.requireNonNull(wakePolicy, "wakePolicy");
        this.resourcePolicy = Objects.requireNonNull(resourcePolicy, "resourcePolicy");
        this.refreezePolicy = Objects.requireNonNull(refreezePolicy, "refreezePolicy");
        this.killOverride = mode != ResidencyMode.SYSTEM && killOverride;
        this.freezeOverride = mode != ResidencyMode.SYSTEM && freezeOverride;
    }

    public static boolean defaultKillOverride(ResidencyMode mode, KillPolicy killPolicy) {
        if (mode == null || mode == ResidencyMode.SYSTEM || killPolicy == null) return false;
        return !KillPolicy.none().equals(killPolicy);
    }

    public static boolean defaultFreezeOverride(ResidencyMode mode) {
        return mode != null && mode != ResidencyMode.SYSTEM;
    }

    public String packageName() { return instanceKey.packageName(); }
    public int userId() { return instanceKey.userId(); }
    public AppInstanceKey instanceKey() { return instanceKey; }
    public boolean enabled() { return enabled; }
    public ResidencyMode mode() { return mode; }
    public boolean killOverride() { return killOverride; }
    public boolean freezeOverride() { return freezeOverride; }
    public KillPolicy killPolicy() { return killPolicy; }
    public FreezePolicy freezePolicy() { return freezePolicy; }
    public WakePolicy wakePolicy() { return wakePolicy; }
    public ResourcePolicy resourcePolicy() { return resourcePolicy; }
    public RefreezePolicy refreezePolicy() { return refreezePolicy; }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof AppResidencyPolicy)) return false;
        AppResidencyPolicy that = (AppResidencyPolicy) other;
        return enabled == that.enabled
                && killOverride == that.killOverride
                && freezeOverride == that.freezeOverride
                && instanceKey.equals(that.instanceKey)
                && mode == that.mode
                && killPolicy.equals(that.killPolicy)
                && freezePolicy.equals(that.freezePolicy)
                && wakePolicy.equals(that.wakePolicy)
                && resourcePolicy.equals(that.resourcePolicy)
                && refreezePolicy.equals(that.refreezePolicy);
    }

    @Override
    public int hashCode() {
        return Objects.hash(instanceKey, enabled, mode, killOverride, freezeOverride,
                killPolicy, freezePolicy, wakePolicy, resourcePolicy, refreezePolicy);
    }
}
