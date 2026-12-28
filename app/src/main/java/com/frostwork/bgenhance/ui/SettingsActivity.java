package com.frostwork.bgenhance.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.frostwork.bgenhance.BuildConfig;
import com.frostwork.bgenhance.ModuleApplication;
import com.frostwork.bgenhance.ModuleSettings;
import com.frostwork.bgenhance.R;
import com.frostwork.bgenhance.residency.config.GlobalFreezeConfig;
import com.frostwork.bgenhance.residency.model.ResidencyPolicyDocument;
import com.frostwork.bgenhance.residency.runtime.ResidencyHookRequirements;
import com.frostwork.bgenhance.ui.residency.ResidencyAppsActivity;
import com.frostwork.bgenhance.ui.residency.ResidencyRuleStore;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.snackbar.Snackbar;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Hierarchical single-page Home Portal:
 * Hero status + Diagnostics overview + Global Anti-Kill & Bidirectional Global Freeze +
 * Per-App Overrides (highest priority) + Dry-Run safety control.
 */
public final class SettingsActivity extends AppCompatActivity {
    static final long PENDING_NOTICE_GRACE_MS = 2_500L;
    private static final long SETTLED_REFRESH_DELAY_MS = 600L;

    private MaterialSwitch masterSwitch;
    private MaterialSwitch dryRunSwitch;
    private MaterialCardView heroCard;
    private ImageView statusIcon;
    private TextView statusTitle;
    private TextView statusSummary;
    private TextView effectNotice;
    private View globalCard;
    private View rowGlobalKill;
    private View rowGlobalFreeze;
    private TextView statusGlobalKill;
    private TextView statusGlobalFreeze;
    private StatsOverviewView statsOverview;
    private HomeDiagnosticsViewModel homeDiagnostics;
    private HomeDiagnosticsStatus lastHomeDiagnosticsStatus;
    private HomeDiagnosticsStatus.HeadlineState lastHeadline;
    private boolean binding;
    private boolean resumedOnce;
    private long lastLocalEditElapsedMs;
    private final Runnable settledHomeRefresh = () -> {
        if (!isFinishing() && !isDestroyed() && homeDiagnostics != null) {
            homeDiagnostics.load();
        }
    };
    private final Runnable pendingGraceExpiryRefresh = () -> {
        if (!isFinishing() && !isDestroyed() && homeDiagnostics != null) {
            homeDiagnostics.load();
        }
    };
    private final ModuleApplication.StateListener moduleStateListener =
            () -> runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                refreshAll();
                if (lastHomeDiagnosticsStatus == null
                        || lastHomeDiagnosticsStatus.activation
                                != HomeDiagnosticsStatus.Activation.ACTIVE
                        || !ModuleApplication.isConfigSynced(this)) {
                    scheduleSettledRefresh();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        UiUtils.applyWindowStyle(this);
        UiUtils.applyEdgeToEdge(this, null, findViewById(R.id.settings_scroll), null);
        ModuleSettings.ensureDefaults(this);
        bindViews();
        homeDiagnostics = new HomeDiagnosticsViewModel(
                HomeDiagnosticsViewModel.backendSource(
                        ModuleApplication.initializeDiagnostics(this)),
                this::runOnUiThread);
        homeDiagnostics.setListener(this::renderHomeDiagnostics);
        bindListeners();
        refreshAll();
    }

    @Override
    protected void onStart() {
        super.onStart();
        ModuleApplication.addStateListener(moduleStateListener);
    }

    @Override
    protected void onStop() {
        ModuleApplication.removeStateListener(moduleStateListener);
        cancelSettledRefresh();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        ModuleApplication.removeStateListener(moduleStateListener);
        cancelSettledRefresh();
        if (homeDiagnostics != null) homeDiagnostics.close();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!ModuleApplication.isConfigSynced(this)) {
            ModuleSettings.notifyConfigChanged(this);
        }
        if (resumedOnce) {
            refreshAll();
        } else {
            resumedOnce = true;
        }
    }

    private void bindViews() {
        heroCard = findViewById(R.id.card_hero_status);
        statusIcon = findViewById(R.id.icon_module_status);
        masterSwitch = findViewById(R.id.switch_master);
        dryRunSwitch = findViewById(R.id.switch_dry_run);
        setSwitchAccessibility(masterSwitch, R.string.master_title, R.string.master_summary);
        setSwitchAccessibility(dryRunSwitch, R.string.dry_run_title, R.string.dry_run_summary);
        statusTitle = findViewById(R.id.text_module_status);
        statusSummary = findViewById(R.id.text_module_summary);
        effectNotice = findViewById(R.id.text_effect_notice);
        globalCard = findViewById(R.id.card_home_global);
        rowGlobalKill = findViewById(R.id.row_global_kill);
        rowGlobalFreeze = findViewById(R.id.row_freeze);
        statusGlobalKill = findViewById(R.id.status_global_kill);
        statusGlobalFreeze = findViewById(R.id.status_freeze);
        statsOverview = findViewById(R.id.home_stats_overview);

        float fontScale = getResources().getConfiguration().fontScale;
        HomeResponsiveRows.adaptNavigationRow(
                rowGlobalKill, R.id.text_container_global_kill, R.id.status_global_kill, fontScale);
        HomeResponsiveRows.adaptNavigationRow(
                rowGlobalFreeze, R.id.text_container_freeze, R.id.status_freeze, fontScale);
        HomeResponsiveRows.adaptResidencyRow(findViewById(R.id.row_residency), fontScale);
    }

    private void bindListeners() {
        findViewById(R.id.row_master).setOnClickListener(v -> masterSwitch.toggle());
        findViewById(R.id.row_dry_run).setOnClickListener(v -> {
            if (dryRunSwitch.isEnabled()) dryRunSwitch.toggle();
        });

        masterSwitch.setOnCheckedChangeListener((button, checked) ->
                persistBoolean(ModuleSettings.KEY_MASTER_ENABLE, checked));
        dryRunSwitch.setOnCheckedChangeListener((button, checked) ->
                persistBoolean(ModuleSettings.KEY_DRY_RUN, checked));

        findViewById(R.id.card_home_stats).setOnClickListener(v ->
                startActivity(new Intent(this, DiagnosticsActivity.class)));
        rowGlobalKill.setOnClickListener(v -> {
            if (v.isEnabled()) {
                startActivity(new Intent(this, GlobalKillSettingsActivity.class));
            }
        });
        rowGlobalFreeze.setOnClickListener(v -> {
            if (v.isEnabled()) {
                startActivity(new Intent(this, GlobalFreezeSettingsActivity.class));
            }
        });
        findViewById(R.id.row_residency).setOnClickListener(v ->
                startActivity(new Intent(this, ResidencyAppsActivity.class)));
    }

    private void persistBoolean(String key, boolean checked) {
        if (binding) return;
        boolean saved = ModuleSettings.setBoolean(this, key, checked);
        if (!saved) {
            Snackbar.make(findViewById(android.R.id.content), R.string.settings_save_failed,
                    Snackbar.LENGTH_LONG).show();
        } else {
            markLocalEdit();
        }
        refreshAll();
        scheduleSettledRefresh();
    }

    private void markLocalEdit() {
        lastLocalEditElapsedMs = SystemClock.elapsedRealtime();
    }

    private void scheduleSettledRefresh() {
        if (statusTitle == null || isFinishing() || isDestroyed()) return;
        statusTitle.removeCallbacks(settledHomeRefresh);
        statusTitle.postDelayed(settledHomeRefresh, SETTLED_REFRESH_DELAY_MS);
    }

    private void schedulePendingGraceExpiry(long delayMs) {
        if (statusTitle == null || isFinishing() || isDestroyed()) return;
        statusTitle.removeCallbacks(pendingGraceExpiryRefresh);
        statusTitle.postDelayed(pendingGraceExpiryRefresh, Math.max(50L, delayMs));
    }

    private void cancelSettledRefresh() {
        if (statusTitle != null) {
            statusTitle.removeCallbacks(settledHomeRefresh);
            statusTitle.removeCallbacks(pendingGraceExpiryRefresh);
        }
    }

    private long remainingPendingGraceMs(int messageRes) {
        long remaining = 0L;
        if (lastLocalEditElapsedMs > 0L) {
            long elapsed = SystemClock.elapsedRealtime() - lastLocalEditElapsedMs;
            if (elapsed >= 0L && elapsed < PENDING_NOTICE_GRACE_MS) {
                remaining = Math.max(remaining, PENDING_NOTICE_GRACE_MS - elapsed);
            }
        }
        long updatedAt = ModuleSettings.prefs(this).getLong(
                ModuleSettings.KEY_CONFIG_UPDATED_AT, 0L);
        if (updatedAt > 0L) {
            long wallAge = System.currentTimeMillis() - updatedAt;
            if (wallAge >= 0L && wallAge < PENDING_NOTICE_GRACE_MS) {
                remaining = Math.max(remaining, PENDING_NOTICE_GRACE_MS - wallAge);
            }
        }
        if (messageRes == R.string.effect_config_service_waiting) {
            long processAge = ModuleApplication.processElapsedMillis();
            if (processAge >= 0L && processAge < PENDING_NOTICE_GRACE_MS) {
                remaining = Math.max(remaining, PENDING_NOTICE_GRACE_MS - processAge);
            }
        }
        return remaining;
    }

    private void refreshAll() {
        binding = true;
        masterSwitch.setChecked(
                ModuleSettings.getLocalBoolean(this, ModuleSettings.KEY_MASTER_ENABLE));
        dryRunSwitch.setChecked(
                ModuleSettings.getLocalBoolean(this, ModuleSettings.KEY_DRY_RUN));
        binding = false;

        boolean master = masterSwitch.isChecked();
        refreshControlAvailability(master);
        if (lastHeadline != null) {
            renderHeadline(lastHeadline);
        }
        refreshAxisSummaries();
        refreshResidencySummary();
        homeDiagnostics.load();
    }

    void renderHomeDiagnostics(HomeDiagnosticsViewModel.State state) {
        if (state.status == HomeDiagnosticsViewModel.Status.LOADING) {
            if (lastHeadline == null) {
                statusTitle.setText(R.string.status_checking);
                statusSummary.setVisibility(View.GONE);
                applyHeroTone(HeroTone.NEUTRAL);
            }
            statsOverview.bindLoading(getString(R.string.home_stats_loading), true);
            effectNotice.setVisibility(View.GONE);
            return;
        }
        statusSummary.setVisibility(View.VISIBLE);
        if (state.status == HomeDiagnosticsViewModel.Status.ERROR) {
            lastHeadline = null;
            statusTitle.setText(R.string.status_unavailable);
            statusSummary.setText(R.string.status_unavailable_summary);
            applyHeroTone(HeroTone.ERROR);
            statsOverview.bindUnavailable(getString(R.string.home_stats_unavailable), true);
            renderEffectNoticeMessage(R.string.effect_runtime_unavailable);
            return;
        }

        int localRevision = ModuleSettings.getConfigRevision(this);
        ResidencyPolicyDocument residency = safeResidencyPolicy();
        GlobalFreezeConfig globalFreeze = safeGlobalFreezeConfig();
        HomeDiagnosticsStatus status = HomeDiagnosticsStatus.evaluate(
                state.hookStates.items,
                ModuleApplication.diagnosticsBootId(),
                localRevision,
                residency.policyRevision(),
                BuildConfig.VERSION_CODE,
                enabledHookTargets(residency, globalFreeze));
        applyHomeDiagnosticsStatus(status);
        boolean serviceConnected = ModuleApplication.isServiceConnected();
        boolean localConfigSynced = ModuleApplication.isConfigSynced(this);
        boolean localConfigError = ModuleApplication.hasConfigSyncError();
        HomeDiagnosticsStatus.HeadlineState headline = status.headlineState(
                serviceConnected, localConfigSynced, localConfigError);
        int noticeMessage = status.effectNotice(
                serviceConnected, localConfigSynced, localConfigError);
        long graceRemaining = remainingPendingGraceMs(noticeMessage);
        boolean suppressTransientPending = graceRemaining > 0L
                && effectNotice.getVisibility() != View.VISIBLE
                && isTransientPendingNotice(noticeMessage);
        if (suppressTransientPending) {
            if (headline == HomeDiagnosticsStatus.HeadlineState.SYNCING) {
                headline = HomeDiagnosticsStatus.HeadlineState.ACTIVE;
            }
            noticeMessage = 0;
            scheduleSettledRefresh();
            schedulePendingGraceExpiry(graceRemaining + 50L);
        } else if (noticeMessage == 0 && statusTitle != null) {
            statusTitle.removeCallbacks(pendingGraceExpiryRefresh);
        }
        if ((headline == HomeDiagnosticsStatus.HeadlineState.RESTART_REQUIRED
                || headline == HomeDiagnosticsStatus.HeadlineState.INACTIVE)
                && noticeMessage == R.string.effect_restart_required) {
            noticeMessage = 0;
        }
        lastHeadline = headline;
        renderHeadline(headline);
        statsOverview.bind(
                state.stats.observed,
                state.stats.blocked,
                state.stats.failOpen,
                getString(R.string.home_stats_action),
                true,
                state.stats.historyTruncated);
        renderEffectNoticeMessage(noticeMessage);
    }

    private ResidencyPolicyDocument safeResidencyPolicy() {
        try {
            return ModuleSettings.getResidencyPolicy(this);
        } catch (RuntimeException ignored) {
            return ResidencyPolicyDocument.empty();
        }
    }

    private GlobalFreezeConfig safeGlobalFreezeConfig() {
        try {
            return ModuleSettings.getGlobalFreezeConfig(this);
        } catch (RuntimeException ignored) {
            return GlobalFreezeConfig.followSystem();
        }
    }

    private static boolean isTransientPendingNotice(int messageRes) {
        return messageRes == R.string.effect_config_pending
                || messageRes == R.string.effect_identity_pending
                || messageRes == R.string.effect_config_service_waiting;
    }

    private enum HeroTone { ACTIVE, SYNCING, WARNING, ERROR, PAUSED, NEUTRAL }

    private void applyHeroTone(HeroTone tone) {
        if (heroCard == null || statusIcon == null) return;
        int bgColor;
        int strokeColor;
        int iconRes;
        switch (tone) {
            case ACTIVE:
                bgColor = getColor(R.color.hero_running_bg);
                strokeColor = getColor(R.color.hero_running_stroke);
                iconRes = R.drawable.ic_shield;
                break;
            case SYNCING:
                bgColor = getColor(R.color.hero_syncing_bg);
                strokeColor = getColor(R.color.hero_syncing_stroke);
                iconRes = R.drawable.ic_shield;
                break;
            case WARNING:
                bgColor = getColor(R.color.hero_warning_bg);
                strokeColor = getColor(R.color.hero_warning_stroke);
                iconRes = R.drawable.ic_shield_warning;
                break;
            case ERROR:
                bgColor = getColor(R.color.hero_error_bg);
                strokeColor = getColor(R.color.hero_error_stroke);
                iconRes = R.drawable.ic_shield_error;
                break;
            case PAUSED:
                bgColor = getColor(R.color.hero_paused_bg);
                strokeColor = getColor(R.color.hero_paused_stroke);
                iconRes = R.drawable.ic_shield_paused;
                break;
            case NEUTRAL:
            default:
                bgColor = getColor(R.color.card_bg);
                strokeColor = getColor(R.color.card_stroke);
                iconRes = R.drawable.ic_shield;
                break;
        }
        heroCard.setCardBackgroundColor(bgColor);
        heroCard.setStrokeColor(strokeColor);
        statusIcon.setImageResource(iconRes);
    }

    void renderHeadline(HomeDiagnosticsStatus.HeadlineState headline) {
        statusSummary.setVisibility(View.VISIBLE);
        boolean master = masterSwitch != null && masterSwitch.isChecked();
        boolean dryRun = dryRunSwitch != null && dryRunSwitch.isChecked();
        if (headline == HomeDiagnosticsStatus.HeadlineState.ACTIVE) {
            if (!master) {
                statusTitle.setText(R.string.status_paused);
                statusSummary.setText(R.string.status_paused_summary);
                applyHeroTone(HeroTone.PAUSED);
            } else if (dryRun) {
                statusTitle.setText(R.string.status_active_dry_run);
                statusSummary.setText(R.string.status_active_dry_run_summary);
                applyHeroTone(HeroTone.WARNING);
            } else {
                statusTitle.setText(R.string.status_active);
                statusSummary.setVisibility(View.GONE);
                applyHeroTone(HeroTone.ACTIVE);
            }
        } else if (headline == HomeDiagnosticsStatus.HeadlineState.SYNCING) {
            statusTitle.setText(R.string.status_syncing);
            statusSummary.setText(R.string.status_syncing_summary);
            applyHeroTone(HeroTone.SYNCING);
        } else if (headline == HomeDiagnosticsStatus.HeadlineState.RESTART_REQUIRED) {
            statusTitle.setText(R.string.status_restart_required);
            statusSummary.setText(R.string.status_restart_required_summary);
            applyHeroTone(HeroTone.WARNING);
        } else if (headline == HomeDiagnosticsStatus.HeadlineState.PARTIAL) {
            statusTitle.setText(R.string.status_partial);
            statusSummary.setText(R.string.status_partial_summary);
            applyHeroTone(HeroTone.WARNING);
        } else {
            statusTitle.setText(R.string.status_inactive);
            statusSummary.setText(R.string.status_inactive_summary);
            applyHeroTone(HeroTone.ERROR);
        }
    }

    void renderActivation(HomeDiagnosticsStatus.Activation activation) {
        statusSummary.setVisibility(View.VISIBLE);
        if (activation == HomeDiagnosticsStatus.Activation.ACTIVE) {
            statusTitle.setText(R.string.status_active);
            statusSummary.setVisibility(View.GONE);
            applyHeroTone(HeroTone.ACTIVE);
        } else if (activation == HomeDiagnosticsStatus.Activation.PARTIAL) {
            statusTitle.setText(R.string.status_partial);
            statusSummary.setText(R.string.status_partial_summary);
            applyHeroTone(HeroTone.WARNING);
        } else {
            statusTitle.setText(R.string.status_inactive);
            statusSummary.setText(R.string.status_inactive_summary);
            applyHeroTone(HeroTone.ERROR);
        }
    }

    private void setSwitchAccessibility(
            MaterialSwitch switchView, int titleRes, int summaryRes) {
        switchView.setContentDescription(getString(
                R.string.setting_switch_accessibility_summary,
                getString(titleRes),
                getString(summaryRes)));
    }

    private void renderEffectNoticeMessage(int message) {
        if (message == 0) {
            effectNotice.setVisibility(View.GONE);
            return;
        }
        effectNotice.setVisibility(View.VISIBLE);
        effectNotice.setText(message);
        boolean isError = message == R.string.effect_config_error
                || message == R.string.effect_identity_error
                || message == R.string.effect_runtime_unavailable;
        if (isError) {
            effectNotice.setTextColor(getColor(R.color.status_error_text));
            effectNotice.setBackgroundResource(R.drawable.bg_notice_error);
        } else {
            effectNotice.setTextColor(getColor(R.color.banner_warning_text));
            effectNotice.setBackgroundResource(R.drawable.bg_notice_warning);
        }
    }

    void applyHomeDiagnosticsStatus(HomeDiagnosticsStatus status) {
        lastHomeDiagnosticsStatus = status;
        refreshAxisSummaries();
    }

    private void refreshControlAvailability(boolean masterEnabled) {
        rowGlobalKill.setEnabled(masterEnabled);
        rowGlobalFreeze.setEnabled(masterEnabled);
        globalCard.setAlpha(masterEnabled ? 1f : 0.55f);

        dryRunSwitch.setEnabled(masterEnabled);
        View dryRunRow = findViewById(R.id.row_dry_run);
        dryRunRow.setEnabled(masterEnabled);
        dryRunRow.setAlpha(masterEnabled ? 1f : 0.55f);
    }

    private Set<String> enabledHookTargets(
            ResidencyPolicyDocument residency, GlobalFreezeConfig globalFreeze) {
        if (!ModuleSettings.getLocalBoolean(this, ModuleSettings.KEY_MASTER_ENABLE)) {
            return Collections.emptySet();
        }
        Set<String> result = new LinkedHashSet<>();
        for (FeatureCatalog.FeatureSpec spec : FeatureCatalog.killSpecs()) {
            if (isHookNotApplicable(spec.hookTargetId)) continue;
            if (ModuleSettings.getLocalBoolean(this, spec.prefKey)) {
                result.add(spec.hookTargetId);
            }
        }
        result.addAll(ResidencyHookRequirements.forDocument(residency, globalFreeze));
        return result;
    }

    private void refreshAxisSummaries() {
        int primary = UiUtils.themeColor(this, androidx.appcompat.R.attr.colorPrimary, R.color.brand);
        int muted = getColor(R.color.item_summary);

        GlobalPolicyPresets.KillLevel killLevel = GlobalPolicyPresets.deriveGlobalKillLevel(
                this, this::isHookNotApplicable);
        int killEnabled = GlobalPolicyPresets.countEnabled(
                this, FeatureCatalog.killSpecs(), this::isHookNotApplicable);
        int killVisible = GlobalPolicyPresets.countVisible(
                FeatureCatalog.killSpecs(), this::isHookNotApplicable);
        if (killLevel == GlobalPolicyPresets.KillLevel.NONE || killEnabled == 0) {
            statusGlobalKill.setText(R.string.kill_level_none);
            statusGlobalKill.setTextColor(muted);
        } else {
            statusGlobalKill.setText(getString(
                    R.string.global_kill_preset_with_count,
                    GlobalPolicyPresets.killLevelLabel(this, killLevel),
                    killEnabled,
                    killVisible));
            statusGlobalKill.setTextColor(primary);
        }

        GlobalFreezeConfig globalFreeze = safeGlobalFreezeConfig();
        GlobalPolicyPresets.FreezeLevel freezeLevel =
                GlobalPolicyPresets.deriveFreezeLevel(globalFreeze);
        statusGlobalFreeze.setText(GlobalPolicyPresets.freezeLevelLabel(this, freezeLevel));
        statusGlobalFreeze.setTextColor(
                freezeLevel == GlobalPolicyPresets.FreezeLevel.SYSTEM_DEFAULT ? muted : primary);
    }

    private boolean isHookNotApplicable(String hookTargetId) {
        return lastHomeDiagnosticsStatus != null
                && lastHomeDiagnosticsStatus.isHookNotApplicable(hookTargetId);
    }

    private void refreshResidencySummary() {
        TextView status = findViewById(R.id.status_residency);
        try {
            int count = ResidencyRuleStore.read(this).rules().size();
            status.setText(count == 0
                    ? getString(R.string.residency_home_empty)
                    : getString(R.string.residency_home_count, count));
            status.setTextColor(count == 0
                    ? getColor(R.color.item_summary)
                    : UiUtils.themeColor(
                            this, androidx.appcompat.R.attr.colorPrimary, R.color.brand));
        } catch (RuntimeException exception) {
            status.setText(R.string.residency_home_unavailable);
            status.setTextColor(getColor(R.color.status_error_text));
        }
    }
}
