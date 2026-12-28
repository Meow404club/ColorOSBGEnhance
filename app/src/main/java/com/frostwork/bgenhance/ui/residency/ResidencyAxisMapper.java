package com.frostwork.bgenhance.ui.residency;

import android.content.Context;
import com.frostwork.bgenhance.R;
import com.frostwork.bgenhance.residency.model.AppResidencyPolicy;
import com.frostwork.bgenhance.residency.model.FreezePolicy;
import com.frostwork.bgenhance.residency.model.KillPolicy;
import com.frostwork.bgenhance.residency.model.RefreezePolicy;
import com.frostwork.bgenhance.residency.model.ResidencyMode;
import com.frostwork.bgenhance.residency.model.ResidencyPresets;
import com.frostwork.bgenhance.residency.model.ResourcePolicy;
import com.frostwork.bgenhance.residency.model.WakePolicy;
import com.frostwork.bgenhance.ui.GlobalPolicyPresets;
import java.util.Objects;

/**
 * Pure Java mapper connecting per-app policy rules to the two independent override axes
 * (Anti-Kill and Bidirectional Freeze), canonical ResidencyMode persistence, and concise summaries.
 */
public final class ResidencyAxisMapper {
    public enum KillAxis {
        FOLLOW_GLOBAL,
        NONE,
        STANDARD,
        STRONG,
        ALL,
        CUSTOM
    }

    public enum FreezeAxis {
        FOLLOW_GLOBAL,
        POWER_SAVING,
        FAST_FREEZE,
        SYSTEM_DEFAULT,
        SCREEN_ON,
        NEVER_FREEZE,
        CUSTOM
    }

    public enum BadgeTone {
        NEUTRAL,
        BALANCED,
        LOW_POWER,
        ACTIVE,
        WARNING,
        CUSTOM
    }

    private static final AppResidencyPolicy CANONICAL_BALANCED =
            ResidencyPresets.create("com.canonical", ResidencyMode.BALANCED);
    private static final AppResidencyPolicy CANONICAL_LOW_POWER =
            ResidencyPresets.create("com.canonical", ResidencyMode.LOW_POWER);
    private static final AppResidencyPolicy CANONICAL_ACTIVE =
            ResidencyPresets.create("com.canonical", ResidencyMode.ACTIVE);

    private ResidencyAxisMapper() {}

    public static KillAxis deriveKillAxis(AppResidencyPolicy policy) {
        Objects.requireNonNull(policy, "policy");
        if (!policy.killOverride()) return KillAxis.FOLLOW_GLOBAL;
        switch (GlobalPolicyPresets.matchPerAppKillLevel(policy.killPolicy())) {
            case NONE: return KillAxis.NONE;
            case STANDARD: return KillAxis.STANDARD;
            case STRONG: return KillAxis.STRONG;
            case ALL: return KillAxis.ALL;
            case CUSTOM:
            default: return KillAxis.CUSTOM;
        }
    }

    public static FreezeAxis deriveFreezeAxis(AppResidencyPolicy policy) {
        Objects.requireNonNull(policy, "policy");
        if (!policy.freezeOverride()) return FreezeAxis.FOLLOW_GLOBAL;
        switch (GlobalPolicyPresets.matchFreezeComponents(
                policy.freezePolicy(),
                policy.wakePolicy(),
                policy.resourcePolicy(),
                policy.refreezePolicy())) {
            case POWER_SAVING: return FreezeAxis.POWER_SAVING;
            case FAST_FREEZE: return FreezeAxis.FAST_FREEZE;
            case SYSTEM_DEFAULT: return FreezeAxis.SYSTEM_DEFAULT;
            case SCREEN_ON: return FreezeAxis.SCREEN_ON;
            case NEVER_FREEZE: return FreezeAxis.NEVER_FREEZE;
            case CUSTOM:
            default: return FreezeAxis.CUSTOM;
        }
    }

    /**
     * Derives the canonical persisted ResidencyMode without ever collapsing an active override
     * axis into ResidencyMode.SYSTEM (which skips runtime evaluation).
     */
    public static ResidencyMode canonicalMode(
            boolean killOverride,
            KillPolicy kill,
            boolean freezeOverride,
            FreezePolicy freeze,
            WakePolicy wake,
            ResourcePolicy resources,
            RefreezePolicy refreeze) {
        Objects.requireNonNull(kill, "kill");
        Objects.requireNonNull(freeze, "freeze");
        Objects.requireNonNull(wake, "wake");
        Objects.requireNonNull(resources, "resources");
        Objects.requireNonNull(refreeze, "refreeze");
        if (!killOverride && !freezeOverride) {
            return ResidencyMode.SYSTEM;
        }
        if (killOverride && KillPolicy.all().equals(kill) && freezeOverride) {
            if (CANONICAL_BALANCED.freezePolicy().equals(freeze)
                    && CANONICAL_BALANCED.wakePolicy().equals(wake)
                    && CANONICAL_BALANCED.resourcePolicy().equals(resources)
                    && CANONICAL_BALANCED.refreezePolicy().equals(refreeze)) {
                return ResidencyMode.BALANCED;
            }
            if (CANONICAL_LOW_POWER.freezePolicy().equals(freeze)
                    && CANONICAL_LOW_POWER.wakePolicy().equals(wake)
                    && CANONICAL_LOW_POWER.resourcePolicy().equals(resources)
                    && CANONICAL_LOW_POWER.refreezePolicy().equals(refreeze)) {
                return ResidencyMode.LOW_POWER;
            }
            if (CANONICAL_ACTIVE.freezePolicy().equals(freeze)
                    && CANONICAL_ACTIVE.wakePolicy().equals(wake)
                    && CANONICAL_ACTIVE.resourcePolicy().equals(resources)
                    && CANONICAL_ACTIVE.refreezePolicy().equals(refreeze)) {
                return ResidencyMode.ACTIVE;
            }
        }
        return ResidencyMode.CUSTOM;
    }

    public static String formatSummary(Context context, AppResidencyPolicy policy) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(policy, "policy");
        KillAxis killAxis = deriveKillAxis(policy);
        FreezeAxis freezeAxis = deriveFreezeAxis(policy);
        if (killAxis == KillAxis.FOLLOW_GLOBAL && freezeAxis == FreezeAxis.FOLLOW_GLOBAL) {
            return context.getString(R.string.residency_summary_all_follow_global);
        }
        String killText = formatKillSummary(context, killAxis, policy.killPolicy());
        String freezeText = formatFreezeSummary(context, freezeAxis, policy);
        return killText + " · " + freezeText;
    }

    public static BadgeTone badgeTone(AppResidencyPolicy policy) {
        Objects.requireNonNull(policy, "policy");
        KillAxis killAxis = deriveKillAxis(policy);
        FreezeAxis freezeAxis = deriveFreezeAxis(policy);
        if (killAxis == KillAxis.FOLLOW_GLOBAL && freezeAxis == FreezeAxis.FOLLOW_GLOBAL) {
            return BadgeTone.NEUTRAL;
        }
        if (freezeAxis == FreezeAxis.NEVER_FREEZE) return BadgeTone.WARNING;
        if (freezeAxis == FreezeAxis.SCREEN_ON) return BadgeTone.ACTIVE;
        if (freezeAxis == FreezeAxis.POWER_SAVING || freezeAxis == FreezeAxis.FAST_FREEZE) {
            return BadgeTone.LOW_POWER;
        }
        if (freezeAxis == FreezeAxis.CUSTOM || killAxis == KillAxis.CUSTOM) {
            return BadgeTone.CUSTOM;
        }
        if (killAxis == KillAxis.NONE && freezeAxis == FreezeAxis.FOLLOW_GLOBAL) {
            return BadgeTone.NEUTRAL;
        }
        return BadgeTone.BALANCED;
    }

    private static String formatKillSummary(
            Context context, KillAxis axis, KillPolicy killPolicy) {
        switch (axis) {
            case FOLLOW_GLOBAL:
                return context.getString(R.string.residency_summary_kill_follow_global);
            case NONE:
                return context.getString(R.string.kill_level_none);
            case STANDARD:
                return context.getString(R.string.residency_summary_kill_standard);
            case STRONG:
                return context.getString(R.string.residency_summary_kill_strong);
            case ALL:
                return context.getString(R.string.kill_level_all);
            case CUSTOM:
            default:
                int count = GlobalPolicyPresets.countKillProtections(killPolicy);
                return context.getString(R.string.residency_summary_kill_custom_count, count, 8);
        }
    }

    private static String formatFreezeSummary(
            Context context, FreezeAxis axis, AppResidencyPolicy policy) {
        switch (axis) {
            case FOLLOW_GLOBAL:
                return context.getString(R.string.residency_summary_freeze_follow_global);
            case POWER_SAVING:
                return context.getString(R.string.freeze_level_power_saving);
            case FAST_FREEZE:
                return context.getString(R.string.freeze_level_fast);
            case SYSTEM_DEFAULT:
                return context.getString(R.string.residency_summary_freeze_system);
            case SCREEN_ON:
                return context.getString(R.string.freeze_level_screen_on);
            case NEVER_FREEZE:
                return context.getString(R.string.freeze_level_never);
            case CUSTOM:
            default:
                return GlobalPolicyPresets.summarizeCustomFreeze(
                        context,
                        policy.freezePolicy(),
                        policy.wakePolicy(),
                        policy.resourcePolicy(),
                        policy.refreezePolicy(),
                        false);
        }
    }
}
