package com.frostwork.bgenhance.ui;

import android.content.Context;
import com.frostwork.bgenhance.ModuleSettings;
import com.frostwork.bgenhance.R;
import com.frostwork.bgenhance.residency.config.GlobalFreezeConfig;
import com.frostwork.bgenhance.residency.model.FreezePolicy;
import com.frostwork.bgenhance.residency.model.KillPolicy;
import com.frostwork.bgenhance.residency.model.RefreezeMode;
import com.frostwork.bgenhance.residency.model.RefreezePolicy;
import com.frostwork.bgenhance.residency.model.ResidencySectionPresets;
import com.frostwork.bgenhance.residency.model.ResourcePolicy;
import com.frostwork.bgenhance.residency.model.WakeChannelPolicy;
import com.frostwork.bgenhance.residency.model.WakeMode;
import com.frostwork.bgenhance.residency.model.WakePolicy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Single authoritative preset & derivation engine shared by Global Anti-Kill, Bidirectional
 * Global Freeze, and Per-App Override sliders so every screen uses identical scales and names.
 */
public final class GlobalPolicyPresets {
    private static final long ONE_MINUTE_MS = 60_000L;
    private static final long TWO_MINUTES_MS = 120_000L;
    private static final long FIVE_MINUTES_MS = 300_000L;
    private static final long FIFTEEN_MINUTES_MS = 900_000L;

    /** 4-stop anti-kill aggressiveness scale shared across global and per-app overrides. */
    public enum KillLevel {
        NONE(0, ModuleSettings.PRESET_NONE),
        STANDARD(1, ModuleSettings.PRESET_BALANCED),
        STRONG(2, ModuleSettings.PRESET_STRONG),
        ALL(3, ModuleSettings.PRESET_ALL),
        CUSTOM(-1, ModuleSettings.PRESET_CUSTOM);

        private final int sliderTick;
        private final String wireValue;

        KillLevel(int sliderTick, String wireValue) {
            this.sliderTick = sliderTick;
            this.wireValue = wireValue;
        }

        public int sliderTick() { return sliderTick; }
        public String wireValue() { return wireValue; }
        public boolean isFixed() { return sliderTick >= 0; }

        public static KillLevel fromSliderTick(int tick) {
            if (tick <= 0) return NONE;
            if (tick == 1) return STANDARD;
            if (tick == 2) return STRONG;
            return ALL;
        }
    }

    /**
     * 5-stop bidirectional freeze aggressiveness scale centered on SYSTEM_DEFAULT (tick 2),
     * shared identically by Global Freeze and Per-App Freeze overrides.
     */
    public enum FreezeLevel {
        POWER_SAVING(0),
        FAST_FREEZE(1),
        SYSTEM_DEFAULT(2),
        SCREEN_ON(3),
        NEVER_FREEZE(4),
        CUSTOM(-1);

        private final int sliderTick;

        FreezeLevel(int sliderTick) {
            this.sliderTick = sliderTick;
        }

        public int sliderTick() { return sliderTick; }
        public boolean isFixed() { return sliderTick >= 0; }

        public static FreezeLevel fromSliderTick(int tick) {
            if (tick <= 0) return POWER_SAVING;
            if (tick == 1) return FAST_FREEZE;
            if (tick == 2) return SYSTEM_DEFAULT;
            if (tick == 3) return SCREEN_ON;
            return NEVER_FREEZE;
        }
    }

    private static final Set<String> BASIC_KILL_KEYS;
    private static final Set<String> STRONG_EXTRA_KILL_KEYS;
    private static final Set<String> ALL_KILL_KEYS;
    private static final Set<String> ALL_FREEZE_KEYS;

    private static final FreezePolicy FAST_TIMING_FREEZE = new FreezePolicy(
            true, true, true, true, true, ONE_MINUTE_MS, ONE_MINUTE_MS,
            false, false, false);
    private static final FreezePolicy SCREEN_ON_FREEZE = new FreezePolicy(
            true, true, true, true, false, 0L, 0L,
            false, false, true);
    private static final FreezePolicy NEVER_FREEZE_POLICY =
            ResidencySectionPresets.freezePolicy(
                    ResidencySectionPresets.FreezePreset.NEVER_FREEZE);
    private static final WakePolicy POWER_SAVING_WAKE = new WakePolicy(
            new WakeChannelPolicy(WakeMode.THROTTLE, FIVE_MINUTES_MS),
            new WakeChannelPolicy(WakeMode.THROTTLE, FIFTEEN_MINUTES_MS),
            Collections.emptySet());
    private static final RefreezePolicy FAST_REFREEZE = new RefreezePolicy(
            RefreezeMode.AFTER_WAKE,
            ONE_MINUTE_MS,
            ONE_MINUTE_MS,
            TWO_MINUTES_MS,
            ONE_MINUTE_MS,
            ONE_MINUTE_MS,
            ONE_MINUTE_MS,
            ONE_MINUTE_MS);
    private static final RefreezePolicy DISABLED_REFREEZE = new RefreezePolicy(
            RefreezeMode.DISABLED, 0L, 0L, 0L, 0L, 0L, 0L, 0L);

    private static final KillPolicy PER_APP_KILL_STANDARD = new KillPolicy(
            true, true, true, false, false, false, false, false);
    private static final KillPolicy PER_APP_KILL_STRONG = new KillPolicy(
            true, true, true, true, true, true, false, false);

    private static final GlobalFreezeConfig GLOBAL_POWER_SAVING = new GlobalFreezeConfig(
            FAST_TIMING_FREEZE, POWER_SAVING_WAKE, FAST_REFREEZE, false);
    private static final GlobalFreezeConfig GLOBAL_FAST_FREEZE = new GlobalFreezeConfig(
            FAST_TIMING_FREEZE, WakePolicy.allowAll(), FAST_REFREEZE, false);
    private static final GlobalFreezeConfig GLOBAL_SCREEN_ON = new GlobalFreezeConfig(
            SCREEN_ON_FREEZE, WakePolicy.allowAll(), RefreezePolicy.followSystem(), false);
    private static final GlobalFreezeConfig GLOBAL_NEVER_FREEZE = new GlobalFreezeConfig(
            NEVER_FREEZE_POLICY, WakePolicy.allowAll(), DISABLED_REFREEZE, true);

    static {
        Set<String> basic = new LinkedHashSet<>();
        basic.add(ModuleSettings.KEY_PERIODIC);
        basic.add(ModuleSettings.KEY_OGUARD_KILL);
        basic.add(ModuleSettings.KEY_OGUARD_FORCE_STOP);
        BASIC_KILL_KEYS = Collections.unmodifiableSet(basic);

        Set<String> strongExtra = new LinkedHashSet<>();
        strongExtra.add(ModuleSettings.KEY_FAST_CAMERA_START);
        strongExtra.add(ModuleSettings.KEY_FAST_GAME_START);
        strongExtra.add(ModuleSettings.KEY_TOURNAMENT);
        strongExtra.add(ModuleSettings.KEY_MEMORY_FORCE);
        STRONG_EXTRA_KILL_KEYS = Collections.unmodifiableSet(strongExtra);

        Set<String> allKill = new LinkedHashSet<>();
        for (FeatureCatalog.FeatureSpec spec : FeatureCatalog.killSpecs()) {
            allKill.add(spec.prefKey);
        }
        ALL_KILL_KEYS = Collections.unmodifiableSet(allKill);

        Set<String> allFreeze = new LinkedHashSet<>();
        for (FeatureCatalog.FeatureSpec spec : FeatureCatalog.freezeSpecs()) {
            allFreeze.add(spec.prefKey);
        }
        ALL_FREEZE_KEYS = Collections.unmodifiableSet(allFreeze);
    }

    private GlobalPolicyPresets() {}

    public static boolean isKillKey(String prefKey) {
        return prefKey != null && ALL_KILL_KEYS.contains(prefKey);
    }

    public static boolean isFreezeKey(String prefKey) {
        return prefKey != null && ALL_FREEZE_KEYS.contains(prefKey);
    }

    /** Derives the authoritative global anti-kill level strictly from visible switch states. */
    public static KillLevel deriveGlobalKillLevel(
            Context context, Predicate<String> isNotApplicable) {
        Set<String> visibleKeys = new LinkedHashSet<>();
        Set<String> enabledKeys = new LinkedHashSet<>();
        for (FeatureCatalog.FeatureSpec spec : FeatureCatalog.killSpecs()) {
            if (isNotApplicable != null && isNotApplicable.test(spec.hookTargetId)) continue;
            visibleKeys.add(spec.prefKey);
            if (ModuleSettings.getLocalBoolean(context, spec.prefKey)) {
                enabledKeys.add(spec.prefKey);
            }
        }
        if (enabledKeys.isEmpty()) return KillLevel.NONE;
        if (enabledKeys.equals(visibleKeys)) return KillLevel.ALL;

        Set<String> expectedStandard = intersect(BASIC_KILL_KEYS, visibleKeys);
        if (enabledKeys.equals(expectedStandard)) return KillLevel.STANDARD;

        Set<String> expectedStrong = new LinkedHashSet<>(expectedStandard);
        expectedStrong.addAll(intersect(STRONG_EXTRA_KILL_KEYS, visibleKeys));
        if (enabledKeys.equals(expectedStrong)) return KillLevel.STRONG;

        return KillLevel.CUSTOM;
    }

    /** Reference slider position when global anti-kill is customized between presets. */
    public static int referenceKillTick(int enabledCount, int visibleCount) {
        if (enabledCount <= 0) return KillLevel.NONE.sliderTick();
        if (visibleCount > 0 && enabledCount >= visibleCount) return KillLevel.ALL.sliderTick();
        if (enabledCount <= 4) return KillLevel.STANDARD.sliderTick();
        return KillLevel.STRONG.sliderTick();
    }

    /** Expands a fixed global anti-kill level into the exact map of anti-kill keys to persist. */
    public static Map<String, Boolean> killPresetValues(
            KillLevel level, Predicate<String> isNotApplicable) {
        Objects.requireNonNull(level, "level");
        if (!level.isFixed()) {
            throw new IllegalArgumentException("CUSTOM level has no fixed switch map");
        }
        Map<String, Boolean> values = new LinkedHashMap<>();
        for (FeatureCatalog.FeatureSpec spec : FeatureCatalog.killSpecs()) {
            boolean notApplicable = isNotApplicable != null
                    && isNotApplicable.test(spec.hookTargetId);
            boolean enabled;
            if (notApplicable || level == KillLevel.NONE) {
                enabled = false;
            } else if (level == KillLevel.STANDARD) {
                enabled = BASIC_KILL_KEYS.contains(spec.prefKey);
            } else if (level == KillLevel.STRONG) {
                enabled = BASIC_KILL_KEYS.contains(spec.prefKey)
                        || STRONG_EXTRA_KILL_KEYS.contains(spec.prefKey);
            } else {
                enabled = true;
            }
            values.put(spec.prefKey, enabled);
        }
        return Collections.unmodifiableMap(values);
    }

    public static KillPolicy perAppKillPolicy(KillLevel level) {
        switch (Objects.requireNonNull(level, "level")) {
            case NONE: return KillPolicy.none();
            case STANDARD: return PER_APP_KILL_STANDARD;
            case STRONG: return PER_APP_KILL_STRONG;
            case ALL: return KillPolicy.all();
            case CUSTOM:
            default:
                throw new IllegalArgumentException("CUSTOM level has no fixed KillPolicy");
        }
    }

    public static KillLevel matchPerAppKillLevel(KillPolicy policy) {
        Objects.requireNonNull(policy, "policy");
        if (KillPolicy.none().equals(policy)) return KillLevel.NONE;
        if (PER_APP_KILL_STANDARD.equals(policy)) return KillLevel.STANDARD;
        if (PER_APP_KILL_STRONG.equals(policy)) return KillLevel.STRONG;
        if (KillPolicy.all().equals(policy)) return KillLevel.ALL;
        return KillLevel.CUSTOM;
    }

    public static int countKillProtections(KillPolicy p) {
        return (p.protectOguardKill() ? 1 : 0)
                + (p.protectOguardForceStop() ? 1 : 0)
                + (p.protectAthenaPeriodic() ? 1 : 0)
                + (p.protectFastClear() ? 1 : 0)
                + (p.protectTournament() ? 1 : 0)
                + (p.protectMemoryGuard() ? 1 : 0)
                + (p.protectNirvana() ? 1 : 0)
                + (p.protectOsensePerProcess() ? 1 : 0);
    }

    public static GlobalFreezeConfig globalFreezeConfig(FreezeLevel level) {
        switch (Objects.requireNonNull(level, "level")) {
            case POWER_SAVING: return GLOBAL_POWER_SAVING;
            case FAST_FREEZE: return GLOBAL_FAST_FREEZE;
            case SYSTEM_DEFAULT: return GlobalFreezeConfig.followSystem();
            case SCREEN_ON: return GLOBAL_SCREEN_ON;
            case NEVER_FREEZE: return GLOBAL_NEVER_FREEZE;
            case CUSTOM:
            default:
                throw new IllegalArgumentException("CUSTOM level has no fixed GlobalFreezeConfig");
        }
    }

    public static FreezePolicy freezePolicy(FreezeLevel level) {
        return globalFreezeConfig(level).freezePolicy();
    }

    public static WakePolicy wakePolicy(FreezeLevel level) {
        return globalFreezeConfig(level).wakePolicy();
    }

    public static RefreezePolicy refreezePolicy(FreezeLevel level) {
        return globalFreezeConfig(level).refreezePolicy();
    }

    /** Derives the bidirectional freeze level for a global freeze configuration. */
    public static FreezeLevel deriveFreezeLevel(GlobalFreezeConfig config) {
        Objects.requireNonNull(config, "config");
        if (config.isFollowSystem()) return FreezeLevel.SYSTEM_DEFAULT;
        if (config.freezePolicy().fullExemption() && config.blocksAndroidFreeze()) {
            // At runtime, fullExemption already bypasses wake limits and disables refreeze.
            return FreezeLevel.NEVER_FREEZE;
        }
        if (config.blockAndroidFreeze()) return FreezeLevel.CUSTOM;
        return matchFreezeComponents(
                config.freezePolicy(),
                config.wakePolicy(),
                ResourcePolicy.followSystem(),
                config.refreezePolicy());
    }

    /** Derives the bidirectional freeze level for a per-app policy tuple. */
    public static FreezeLevel matchFreezeComponents(
            FreezePolicy freeze,
            WakePolicy wake,
            ResourcePolicy resources,
            RefreezePolicy refreeze) {
        Objects.requireNonNull(freeze, "freeze");
        Objects.requireNonNull(wake, "wake");
        Objects.requireNonNull(resources, "resources");
        Objects.requireNonNull(refreeze, "refreeze");
        boolean defaultResources = ResourcePolicy.followSystem().equals(resources);
        if (freeze.fullExemption() && defaultResources) {
            // At runtime, fullExemption already bypasses wake limits and disables refreeze.
            return FreezeLevel.NEVER_FREEZE;
        }
        if (!defaultResources) return FreezeLevel.CUSTOM;
        if (FreezePolicy.followSystem().equals(freeze)
                && WakePolicy.allowAll().equals(wake)
                && RefreezePolicy.followSystem().equals(refreeze)) {
            return FreezeLevel.SYSTEM_DEFAULT;
        }
        if (FAST_TIMING_FREEZE.equals(freeze)
                && POWER_SAVING_WAKE.equals(wake)
                && FAST_REFREEZE.equals(refreeze)) {
            return FreezeLevel.POWER_SAVING;
        }
        if (FAST_TIMING_FREEZE.equals(freeze)
                && WakePolicy.allowAll().equals(wake)
                && FAST_REFREEZE.equals(refreeze)) {
            return FreezeLevel.FAST_FREEZE;
        }
        if (SCREEN_ON_FREEZE.equals(freeze)
                && WakePolicy.allowAll().equals(wake)
                && RefreezePolicy.followSystem().equals(refreeze)) {
            return FreezeLevel.SCREEN_ON;
        }
        return FreezeLevel.CUSTOM;
    }

    /** Reference slider tick when a freeze policy is customized. */
    public static int referenceFreezeTick(
            FreezePolicy freeze,
            WakePolicy wake,
            RefreezePolicy refreeze,
            boolean blockAndroidFreeze) {
        if (freeze.fullExemption()) return FreezeLevel.NEVER_FREEZE.sliderTick();
        boolean blocksAny = !freeze.allowNormalFreeze()
                || !freeze.allowFastFreeze()
                || !freeze.allowSuperFreeze()
                || !freeze.allowPreloadFreeze()
                || blockAndroidFreeze;
        if (blocksAny || freeze.lcdOnExemption()) return FreezeLevel.SCREEN_ON.sliderTick();
        boolean restrictsWake = wake.packet().mode() != WakeMode.ALLOW
                || wake.alarm().mode() != WakeMode.ALLOW
                || !wake.blockedSources().isEmpty();
        if (restrictsWake) return FreezeLevel.POWER_SAVING.sliderTick();
        if (freeze.customTiming() || refreeze.mode() == RefreezeMode.AFTER_WAKE) {
            return FreezeLevel.FAST_FREEZE.sliderTick();
        }
        return FreezeLevel.SYSTEM_DEFAULT.sliderTick();
    }

    /**
     * Produces a concise, human-readable 1-2 trait summary for custom freeze configurations so
     * users can immediately distinguish rules instead of seeing a generic "自定义" label.
     */
    public static String summarizeCustomFreeze(
            Context context,
            FreezePolicy freeze,
            WakePolicy wake,
            ResourcePolicy resources,
            RefreezePolicy refreeze,
            boolean blockAndroidFreeze) {
        List<String> traits = new ArrayList<>();
        if (freeze.fullExemption()) {
            traits.add(context.getString(R.string.freeze_level_never));
        } else {
            if (freeze.lcdOnExemption()) {
                traits.add(context.getString(R.string.freeze_level_screen_on));
            }
            int blockedFreeze = (freeze.allowNormalFreeze() ? 0 : 1)
                    + (freeze.allowFastFreeze() ? 0 : 1)
                    + (freeze.allowSuperFreeze() ? 0 : 1)
                    + (freeze.allowPreloadFreeze() ? 0 : 1)
                    + (blockAndroidFreeze ? 1 : 0);
            if (blockedFreeze > 0) {
                traits.add(context.getString(R.string.freeze_custom_trait_blocked, blockedFreeze));
            }
            if (freeze.customTiming()) {
                traits.add(context.getString(
                        R.string.freeze_custom_trait_timing,
                        formatSeconds(freeze.rToMDelayMs()),
                        formatSeconds(freeze.mToFDelayMs())));
            }
            int blockedWake = wake.blockedSources().size()
                    + (wake.packet().mode() == WakeMode.BLOCK ? 1 : 0)
                    + (wake.alarm().mode() == WakeMode.BLOCK ? 1 : 0);
            boolean throttledWake = wake.packet().mode() == WakeMode.THROTTLE
                    || wake.alarm().mode() == WakeMode.THROTTLE;
            if (blockedWake > 0 || throttledWake) {
                traits.add(context.getString(R.string.freeze_custom_trait_wake));
            }
            if (refreeze.mode() == RefreezeMode.AFTER_WAKE) {
                traits.add(context.getString(
                        R.string.freeze_custom_trait_refreeze,
                        formatSeconds(refreeze.defaultDelayMs())));
            } else if (refreeze.mode() == RefreezeMode.DISABLED) {
                traits.add(context.getString(R.string.freeze_custom_trait_no_refreeze));
            }
        }
        int keptResources = resources == null
                ? 0
                : (resources.keepNetwork() ? 1 : 0) + resources.keptResources().size();
        if (keptResources > 0) {
            traits.add(context.getString(R.string.freeze_custom_trait_resource, keptResources));
        }
        if (traits.isEmpty()) {
            return context.getString(R.string.freeze_level_custom);
        }
        if (traits.size() > 2) {
            return traits.get(0) + " · " + traits.get(1);
        }
        return String.join(" · ", traits);
    }

    public static String killLevelLabel(Context context, KillLevel level) {
        switch (level) {
            case NONE: return context.getString(R.string.kill_level_none);
            case STANDARD: return context.getString(R.string.kill_level_standard);
            case STRONG: return context.getString(R.string.kill_level_strong);
            case ALL: return context.getString(R.string.kill_level_all);
            case CUSTOM:
            default: return context.getString(R.string.kill_level_custom);
        }
    }

    public static String freezeLevelLabel(Context context, FreezeLevel level) {
        switch (level) {
            case POWER_SAVING: return context.getString(R.string.freeze_level_power_saving);
            case FAST_FREEZE: return context.getString(R.string.freeze_level_fast);
            case SYSTEM_DEFAULT: return context.getString(R.string.freeze_level_system);
            case SCREEN_ON: return context.getString(R.string.freeze_level_screen_on);
            case NEVER_FREEZE: return context.getString(R.string.freeze_level_never);
            case CUSTOM:
            default: return context.getString(R.string.freeze_level_custom);
        }
    }

    public static int countEnabled(
            Context context,
            List<FeatureCatalog.FeatureSpec> specs,
            Predicate<String> isNotApplicable) {
        int count = 0;
        for (FeatureCatalog.FeatureSpec spec : specs) {
            if (isNotApplicable != null && isNotApplicable.test(spec.hookTargetId)) continue;
            if (ModuleSettings.getLocalBoolean(context, spec.prefKey)) count++;
        }
        return count;
    }

    public static int countVisible(
            List<FeatureCatalog.FeatureSpec> specs,
            Predicate<String> isNotApplicable) {
        int count = 0;
        for (FeatureCatalog.FeatureSpec spec : specs) {
            if (isNotApplicable != null && isNotApplicable.test(spec.hookTargetId)) continue;
            count++;
        }
        return count;
    }

    private static Set<String> intersect(Set<String> source, Set<String> allowed) {
        Set<String> result = new LinkedHashSet<>();
        for (String key : source) {
            if (allowed.contains(key)) result.add(key);
        }
        return result;
    }

    private static String formatSeconds(long ms) {
        if (ms % 1_000L == 0L) return String.valueOf(ms / 1_000L);
        return String.format(Locale.US, "%.3f", ms / 1_000d)
                .replaceAll("0+$", "")
                .replaceAll("\\.$", "");
    }
}
