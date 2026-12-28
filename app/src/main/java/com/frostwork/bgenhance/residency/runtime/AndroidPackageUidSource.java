package com.frostwork.bgenhance.residency.runtime;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Process;
import com.frostwork.bgenhance.residency.model.AppInstanceKey;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/** Public PackageManager-backed UID source for a hook host process. */
public final class AndroidPackageUidSource implements PackageUidSource {
    private static final int MATCH_ANY_USER_FLAG = 0x00400000;
    private static final int FIRST_APPLICATION_APP_ID = 10_000;
    private static final int PER_USER_RANGE = AppInstanceKey.PER_USER_RANGE;
    private static final int DISQUALIFYING_FLAGS = ApplicationInfo.FLAG_SYSTEM
            | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
            | ApplicationInfo.FLAG_PERSISTENT;
    static final Set<String> PROTECTED_PACKAGES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "android",
                    "com.frostwork.bgenhance",
                    "com.android.packageinstaller",
                    "com.android.permissioncontroller",
                    "com.android.phone",
                    "com.android.providers.settings",
                    "com.android.settings",
                    "com.android.systemui",
                    "com.coloros.alarmclock",
                    "com.coloros.mcs",
                    "com.google.android.gms",
                    "com.google.android.gsf",
                    "com.google.android.packageinstaller",
                    "com.google.android.permissioncontroller",
                    "com.heytap.mcs",
                    "com.oplus.athena",
                    "com.oplus.mcs",
                    "com.oplus.notificationmanager",
                    "com.oplus.permissioncontroller",
                    "com.oplus.safecenter",
                    "com.oplus.securitypermission",
                    "com.oplus.systemui")));

    private final PackageManager packageManager;

    public AndroidPackageUidSource(PackageManager packageManager) {
        this.packageManager = Objects.requireNonNull(packageManager, "packageManager");
    }

    @Override
    public boolean hasCompleteUidEnumeration() {
        return Process.myUid() == Process.SYSTEM_UID;
    }

    @Override
    public OptionalInt findUid(String packageName) {
        return findUid(packageName, 0);
    }

    @Override
    public OptionalInt findUid(String packageName, int userId) {
        Objects.requireNonNull(packageName, "packageName");
        if (!AppInstanceKey.isRepresentableUserId(userId)) {
            throw new IllegalArgumentException(
                    "userId cannot form a non-negative UID: " + userId);
        }
        if (userId == 0) return findCallingUserUid(packageName);
        return findUidAsUser(packageName, userId);
    }

    /** Public lookup for the calling user, rejected when the UID belongs to another user. */
    private OptionalInt findCallingUserUid(String packageName) {
        try {
            return acceptUser(packageManager.getPackageUid(packageName, 0), 0);
        } catch (PackageManager.NameNotFoundException ignored) {
            return OptionalInt.empty();
        }
    }

    /**
     * Hidden PackageManager.getPackageUidAsUser(String, int, int). A missing package or
     * unknown user is not installed; the UID is never synthesized from an app id.
     */
    private OptionalInt findUidAsUser(String packageName, int userId) {
        Method method = packageUidAsUser();
        if (method == null) return OptionalInt.empty();
        try {
            Object value = method.invoke(packageManager, packageName, 0, userId);
            if (!(value instanceof Integer)) return OptionalInt.empty();
            return acceptUser(((Integer) value).intValue(), userId);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof PackageManager.NameNotFoundException
                    || cause instanceof IllegalArgumentException) {
                return OptionalInt.empty();
            }
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new IllegalStateException("getPackageUidAsUser failed", cause);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("getPackageUidAsUser inaccessible", error);
        }
    }

    private static OptionalInt acceptUser(int uid, int userId) {
        if (uid < 0 || uid / AppInstanceKey.PER_USER_RANGE != userId) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(uid);
    }

    private static Method packageUidAsUser() {
        try {
            Method method = PackageManager.class.getMethod(
                    "getPackageUidAsUser", String.class, int.class, int.class);
            method.setAccessible(true);
            return method;
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    @Override
    public Set<String> findPackagesForUid(int uid) {
        String[] packages = packageManager.getPackagesForUid(uid);
        if (packages == null || packages.length == 0) return Collections.emptySet();
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String packageName : packages) {
            if (packageName != null && !packageName.isEmpty()) result.add(packageName);
        }
        return Collections.unmodifiableSet(result);
    }

    @Override
    public Optional<Set<Integer>> findGlobalFreezeEligibleAppIds() {
        if (!hasCompleteUidEnumeration()) return Optional.empty();
        List<ApplicationInfo> apps = loadInstalledApplications();
        if (apps == null) return Optional.empty();
        return Optional.of(classifyEligibleThirdPartyAppIds(apps));
    }

    @SuppressWarnings("deprecation")
    private List<ApplicationInfo> loadInstalledApplications() {
        try {
            List<ApplicationInfo> allUsers =
                    packageManager.getInstalledApplications(MATCH_ANY_USER_FLAG);
            if (allUsers != null) return allUsers;
        } catch (RuntimeException ignored) {
            // Fall back to standard query when MATCH_ANY_USER is unavailable.
        }
        return packageManager.getInstalledApplications(0);
    }

    /**
     * Classifies installed applications into ordinary third-party user appIds, excluding
     * core UIDs, system/updated-system/persistent packages, push/critical packages, the
     * module itself, and any appId shared with a disqualified package.
     */
    public static Set<Integer> classifyEligibleThirdPartyAppIds(List<ApplicationInfo> apps) {
        Set<Integer> eligible = new HashSet<>();
        Set<Integer> disqualified = new HashSet<>();
        for (ApplicationInfo info : apps) {
            if (info == null || info.uid < 0) continue;
            int appId = info.uid % PER_USER_RANGE;
            if (appId < FIRST_APPLICATION_APP_ID) {
                disqualified.add(appId);
                continue;
            }
            String pkg = info.packageName;
            boolean protectedPkg = pkg == null || pkg.isEmpty()
                    || PROTECTED_PACKAGES.contains(pkg)
                    || (info.flags & DISQUALIFYING_FLAGS) != 0;
            if (protectedPkg) {
                disqualified.add(appId);
            } else {
                eligible.add(appId);
            }
        }
        eligible.removeAll(disqualified);
        return Collections.unmodifiableSet(eligible);
    }
}
