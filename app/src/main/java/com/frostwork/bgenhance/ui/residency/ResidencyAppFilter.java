package com.frostwork.bgenhance.ui.residency;

import com.frostwork.bgenhance.residency.model.AppResidencyPolicy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Pure filtering logic shared by the managed list and application picker. */
public final class ResidencyAppFilter {
    private ResidencyAppFilter() {}

    public enum KillFilter {
        ANY(null),
        FOLLOW_GLOBAL(ResidencyAxisMapper.KillAxis.FOLLOW_GLOBAL),
        NONE(ResidencyAxisMapper.KillAxis.NONE),
        STANDARD(ResidencyAxisMapper.KillAxis.STANDARD),
        STRONG(ResidencyAxisMapper.KillAxis.STRONG),
        ALL(ResidencyAxisMapper.KillAxis.ALL),
        CUSTOM(ResidencyAxisMapper.KillAxis.CUSTOM);

        private final ResidencyAxisMapper.KillAxis axis;

        KillFilter(ResidencyAxisMapper.KillAxis axis) {
            this.axis = axis;
        }
    }

    public enum FreezeFilter {
        ANY(null),
        FOLLOW_GLOBAL(ResidencyAxisMapper.FreezeAxis.FOLLOW_GLOBAL),
        POWER_SAVING(ResidencyAxisMapper.FreezeAxis.POWER_SAVING),
        FAST_FREEZE(ResidencyAxisMapper.FreezeAxis.FAST_FREEZE),
        SYSTEM_DEFAULT(ResidencyAxisMapper.FreezeAxis.SYSTEM_DEFAULT),
        SCREEN_ON(ResidencyAxisMapper.FreezeAxis.SCREEN_ON),
        NEVER_FREEZE(ResidencyAxisMapper.FreezeAxis.NEVER_FREEZE),
        CUSTOM(ResidencyAxisMapper.FreezeAxis.CUSTOM);

        private final ResidencyAxisMapper.FreezeAxis axis;

        FreezeFilter(ResidencyAxisMapper.FreezeAxis axis) {
            this.axis = axis;
        }
    }

    public enum StatusFilter {
        ALL,
        ENABLED,
        DISABLED,
        UNMANAGED
    }

    public static List<ResidencyAppItem> apply(
            List<ResidencyAppItem> source,
            ResidencyAppCatalog.Source catalogSource,
            String query,
            KillFilter killFilter,
            FreezeFilter freezeFilter,
            StatusFilter statusFilter,
            boolean showSystemApps) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(catalogSource, "catalogSource");
        Objects.requireNonNull(killFilter, "killFilter");
        Objects.requireNonNull(freezeFilter, "freezeFilter");
        Objects.requireNonNull(statusFilter, "statusFilter");
        String normalizedQuery = query == null
                ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<ResidencyAppItem> result = new ArrayList<>();
        for (ResidencyAppItem item : source) {
            if (!matchesScope(item, catalogSource, showSystemApps)
                    || !matchesQuery(item, normalizedQuery)
                    || !matchesKill(item.policy(), killFilter)
                    || !matchesFreeze(item.policy(), freezeFilter)
                    || !matchesStatus(item, statusFilter)) {
                continue;
            }
            result.add(item);
        }
        return Collections.unmodifiableList(result);
    }

    private static boolean matchesScope(
            ResidencyAppItem item,
            ResidencyAppCatalog.Source source,
            boolean showSystemApps) {
        if (source == ResidencyAppCatalog.Source.MANAGED) return true;
        if (item.systemApp()) return showSystemApps;
        return item.launchable();
    }

    private static boolean matchesQuery(ResidencyAppItem item, String query) {
        if (query.isEmpty()) return true;
        if (item.label().toLowerCase(Locale.ROOT).contains(query)
                || item.packageName().toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        return item.userId() > 0 && String.valueOf(item.userId()).equals(query);
    }

    private static boolean matchesKill(AppResidencyPolicy policy, KillFilter filter) {
        if (filter.axis == null) return true;
        return policy != null && ResidencyAxisMapper.deriveKillAxis(policy) == filter.axis;
    }

    private static boolean matchesFreeze(AppResidencyPolicy policy, FreezeFilter filter) {
        if (filter.axis == null) return true;
        return policy != null && ResidencyAxisMapper.deriveFreezeAxis(policy) == filter.axis;
    }

    private static boolean matchesStatus(ResidencyAppItem item, StatusFilter filter) {
        switch (filter) {
            case ALL:
                return true;
            case ENABLED:
                return item.policy() != null && item.policy().enabled();
            case DISABLED:
                return item.policy() != null && !item.policy().enabled();
            case UNMANAGED:
                return item.policy() == null;
            default:
                throw new AssertionError(filter);
        }
    }
}
