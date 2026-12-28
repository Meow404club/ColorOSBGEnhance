package com.frostwork.bgenhance.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.frostwork.bgenhance.ModuleApplication;
import com.frostwork.bgenhance.ModuleSettings;
import com.frostwork.bgenhance.R;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
import com.google.android.material.snackbar.Snackbar;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Slider-driven global anti-kill settings page with live description, dynamic level derivation,
 * risk confirmation, Undo Snackbar, and categorized fine-grained switches.
 */
public final class GlobalKillSettingsActivity extends AppCompatActivity {
    private TextView masterDisabledBanner;
    private TextView dryRunBanner;
    private TextView levelTitle;
    private TextView statusBadge;
    private TextView levelSummary;
    private Slider killSlider;
    private View sliderCard;
    private View categoriesCard;
    private HookStatusViewModel hookStatusViewModel;
    private HookStatusViewModel.State hookStatus;
    private AlertDialog activeDialog;
    private boolean binding;
    private boolean dragging;
    private boolean resumedOnce;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_global_kill_settings);
        UiUtils.applyWindowStyle(this);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        UiUtils.applyEdgeToEdge(this, toolbar, findViewById(R.id.global_kill_scroll), null);
        toolbar.setNavigationOnClickListener(v -> finish());
        ModuleSettings.ensureDefaults(this);

        bindViews();
        bindListeners();
        hookStatusViewModel = HookStatusViewModel.create(this);
        hookStatus = hookStatusViewModel.state();
        hookStatusViewModel.setListener(state -> {
            hookStatus = state;
            refreshAll();
        });
        refreshAll();
        hookStatusViewModel.refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!ModuleApplication.isConfigSynced(this)) {
            ModuleSettings.notifyConfigChanged(this);
        }
        if (resumedOnce) {
            if (hookStatusViewModel != null) {
                hookStatusViewModel.refresh();
                hookStatus = hookStatusViewModel.state();
            }
            refreshAll();
        } else {
            resumedOnce = true;
        }
    }

    @Override
    protected void onDestroy() {
        dismissActiveDialog();
        if (hookStatusViewModel != null) hookStatusViewModel.close();
        super.onDestroy();
    }

    private void bindViews() {
        masterDisabledBanner = findViewById(R.id.banner_master_disabled);
        dryRunBanner = findViewById(R.id.banner_dry_run);
        levelTitle = findViewById(R.id.text_kill_level_title);
        statusBadge = findViewById(R.id.badge_global_kill_status);
        levelSummary = findViewById(R.id.text_kill_level_summary);
        killSlider = findViewById(R.id.slider_global_kill);
        sliderCard = findViewById(R.id.card_global_kill_slider);
        categoriesCard = findViewById(R.id.card_global_kill_categories);

        float fontScale = getResources().getConfiguration().fontScale;
        HomeResponsiveRows.adaptNavigationRow(
                findViewById(R.id.row_basic_clear),
                R.id.text_container_basic_clear, R.id.status_basic_clear, fontScale);
        HomeResponsiveRows.adaptNavigationRow(
                findViewById(R.id.row_fast_clear),
                R.id.text_container_fast_clear, R.id.status_fast_clear, fontScale);
        HomeResponsiveRows.adaptNavigationRow(
                findViewById(R.id.row_system_clear),
                R.id.text_container_system_clear, R.id.status_system_clear, fontScale);
        HomeResponsiveRows.adaptNavigationRow(
                findViewById(R.id.row_memory),
                R.id.text_container_memory, R.id.status_memory, fontScale);
        HomeResponsiveRows.adaptNavigationRow(
                findViewById(R.id.row_nirvana),
                R.id.text_container_nirvana, R.id.status_nirvana, fontScale);
    }

    private void bindListeners() {
        killSlider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider slider) {
                dragging = true;
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider slider) {
                dragging = false;
                if (!ModuleSettings.getLocalBoolean(
                        GlobalKillSettingsActivity.this, ModuleSettings.KEY_MASTER_ENABLE)) {
                    refreshAll();
                    return;
                }
                commitKillLevel(GlobalPolicyPresets.KillLevel.fromSliderTick(
                        Math.round(slider.getValue())));
            }
        });

        killSlider.addOnChangeListener((slider, value, fromUser) -> {
            if (!fromUser || binding) return;
            GlobalPolicyPresets.KillLevel preview =
                    GlobalPolicyPresets.KillLevel.fromSliderTick(Math.round(value));
            int visible = GlobalPolicyPresets.countVisible(
                    FeatureCatalog.killSpecs(), this::isNotApplicable);
            int previewEnabled = countEnabledForLevel(preview);
            renderLevelHeader(preview, previewEnabled, visible, false);
            if (!dragging) {
                commitKillLevel(preview);
            }
        });

        bindNavigation(R.id.row_basic_clear, FeatureCatalog.GROUP_BASIC);
        bindNavigation(R.id.row_fast_clear, FeatureCatalog.GROUP_FAST_CLEAR);
        bindNavigation(R.id.row_system_clear, FeatureCatalog.GROUP_SYSTEM_CLEAR);
        bindNavigation(R.id.row_memory, FeatureCatalog.GROUP_MEMORY);
        bindNavigation(R.id.row_nirvana, FeatureCatalog.GROUP_NIRVANA);
    }

    private void bindNavigation(int viewId, String group) {
        findViewById(viewId).setOnClickListener(v -> {
            if (!v.isEnabled()) return;
            Intent intent = new Intent(this, FeatureSettingsActivity.class);
            intent.putExtra(FeatureSettingsActivity.EXTRA_GROUP, group);
            startActivity(intent);
        });
    }

    private int countEnabledForLevel(GlobalPolicyPresets.KillLevel level) {
        Map<String, Boolean> map = GlobalPolicyPresets.killPresetValues(
                level, this::isNotApplicable);
        int count = 0;
        for (Boolean enabled : map.values()) {
            if (Boolean.TRUE.equals(enabled)) count++;
        }
        return count;
    }

    void commitKillLevel(GlobalPolicyPresets.KillLevel target) {
        if (!target.isFixed()) {
            refreshAll();
            return;
        }
        GlobalPolicyPresets.KillLevel current = GlobalPolicyPresets.deriveGlobalKillLevel(
                this, this::isNotApplicable);
        if (current == target) {
            refreshAll();
            return;
        }
        if (target == GlobalPolicyPresets.KillLevel.STRONG
                || target == GlobalPolicyPresets.KillLevel.ALL) {
            requestHighRiskKillLevel(target);
            return;
        }
        applyKillLevel(target);
    }

    private void requestHighRiskKillLevel(GlobalPolicyPresets.KillLevel target) {
        Map<String, Boolean> values = GlobalPolicyPresets.killPresetValues(
                target, this::isNotApplicable);
        List<FeatureCatalog.FeatureSpec> pending = new ArrayList<>();
        int newlyEnabledRiskCount = 0;
        for (FeatureCatalog.FeatureSpec spec : FeatureCatalog.killSpecs()) {
            if (isNotApplicable(spec.hookTargetId)) continue;
            boolean newlyEnabledRisk = Boolean.TRUE.equals(values.get(spec.prefKey))
                    && FeatureCatalog.needsRiskConfirmation(spec)
                    && !ModuleSettings.getLocalBoolean(this, spec.prefKey);
            if (!newlyEnabledRisk) continue;
            newlyEnabledRiskCount++;
            if (!ModuleSettings.prefs(this).getBoolean(
                    FeatureCatalog.riskConfirmationKey(spec), false)) {
                pending.add(spec);
            }
        }
        if (pending.isEmpty()) {
            applyKillLevel(target);
            return;
        }

        refreshAll();
        dismissActiveDialog();
        String label = GlobalPolicyPresets.killLevelLabel(this, target);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.kill_risk_dialog_title, label))
                .setMessage(getString(R.string.kill_risk_dialog_message, newlyEnabledRiskCount))
                .setNegativeButton(R.string.cancel, (d, which) -> refreshAll())
                .setPositiveButton(R.string.apply_anyway, (d, which) -> {
                    if (!applyKillLevel(target)) return;
                    android.content.SharedPreferences.Editor editor =
                            ModuleSettings.prefs(this).edit();
                    for (FeatureCatalog.FeatureSpec spec : pending) {
                        editor.putBoolean(FeatureCatalog.riskConfirmationKey(spec), true);
                    }
                    editor.apply();
                })
                .setOnCancelListener(d -> refreshAll())
                .create();
        dialog.setOnDismissListener(d -> {
            if (activeDialog == dialog) activeDialog = null;
        });
        activeDialog = dialog;
        dialog.show();
    }

    private boolean applyKillLevel(GlobalPolicyPresets.KillLevel target) {
        String previousPreset = ModuleSettings.getLocalString(
                this, ModuleSettings.KEY_ACTIVE_PRESET, ModuleSettings.PRESET_BALANCED);
        Map<String, Boolean> previousKillValues = snapshotKillSettings();

        Map<String, Boolean> values = GlobalPolicyPresets.killPresetValues(
                target, this::isNotApplicable);
        boolean saved = ModuleSettings.setValues(this, values, target.wireValue());
        refreshAll();

        String label = GlobalPolicyPresets.killLevelLabel(this, target);
        String text = saved
                ? getString(R.string.kill_preset_applied, label)
                : getString(R.string.settings_save_failed);
        Snackbar snackbar = Snackbar.make(
                findViewById(android.R.id.content), text, Snackbar.LENGTH_LONG);
        boolean changed = !previousKillValues.equals(values);
        if (saved && changed) {
            snackbar.setAction(R.string.undo,
                    v -> restoreKillSnapshot(previousKillValues, previousPreset));
        }
        snackbar.show();
        return saved;
    }

    private Map<String, Boolean> snapshotKillSettings() {
        Map<String, Boolean> snapshot = new LinkedHashMap<>();
        for (FeatureCatalog.FeatureSpec spec : FeatureCatalog.killSpecs()) {
            snapshot.put(spec.prefKey, ModuleSettings.getLocalBoolean(this, spec.prefKey));
        }
        return snapshot;
    }

    private void restoreKillSnapshot(Map<String, Boolean> values, String preset) {
        if (isFinishing() || isDestroyed()) return;
        boolean restored = ModuleSettings.setValues(this, values, preset);
        refreshAll();
        Snackbar.make(
                findViewById(android.R.id.content),
                restored ? R.string.kill_preset_undone : R.string.settings_save_failed,
                Snackbar.LENGTH_SHORT).show();
    }

    private void refreshAll() {
        boolean master = ModuleSettings.getLocalBoolean(this, ModuleSettings.KEY_MASTER_ENABLE);
        boolean dryRun = ModuleSettings.getLocalBoolean(this, ModuleSettings.KEY_DRY_RUN);
        masterDisabledBanner.setVisibility(master ? View.GONE : View.VISIBLE);
        dryRunBanner.setVisibility(master && dryRun ? View.VISIBLE : View.GONE);

        int enabled = GlobalPolicyPresets.countEnabled(
                this, FeatureCatalog.killSpecs(), this::isNotApplicable);
        int visible = GlobalPolicyPresets.countVisible(
                FeatureCatalog.killSpecs(), this::isNotApplicable);
        GlobalPolicyPresets.KillLevel derived = GlobalPolicyPresets.deriveGlobalKillLevel(
                this, this::isNotApplicable);

        int sliderPos = derived.isFixed()
                ? derived.sliderTick()
                : GlobalPolicyPresets.referenceKillTick(enabled, visible);
        binding = true;
        killSlider.setValue(sliderPos);
        binding = false;

        renderLevelHeader(derived, enabled, visible, !derived.isFixed());

        killSlider.setEnabled(master);
        sliderCard.setAlpha(master ? 1f : 0.55f);
        categoriesCard.setAlpha(master ? 1f : 0.55f);
        for (int rowId : new int[] {
                R.id.row_basic_clear, R.id.row_fast_clear, R.id.row_system_clear,
                R.id.row_memory, R.id.row_nirvana
        }) {
            findViewById(rowId).setEnabled(master);
        }

        setGroupCount(R.id.status_basic_clear, FeatureCatalog.GROUP_BASIC);
        setGroupCount(R.id.status_fast_clear, FeatureCatalog.GROUP_FAST_CLEAR);
        setGroupCount(R.id.status_system_clear, FeatureCatalog.GROUP_SYSTEM_CLEAR);
        setGroupCount(R.id.status_memory, FeatureCatalog.GROUP_MEMORY);
        setGroupCount(R.id.status_nirvana, FeatureCatalog.GROUP_NIRVANA);
    }

    private void renderLevelHeader(
            GlobalPolicyPresets.KillLevel level,
            int enabledCount,
            int visibleCount,
            boolean customVisual) {
        levelTitle.setText(GlobalPolicyPresets.killLevelLabel(this, level));
        levelSummary.setText(summaryForLevel(level));
        statusBadge.setText(enabledCount == 0
                ? getString(R.string.kill_level_none)
                : getString(R.string.global_kill_count_badge, enabledCount, visibleCount));

        int primary = UiUtils.themeColor(this, androidx.appcompat.R.attr.colorPrimary, R.color.brand);
        int muted = getColor(R.color.item_summary);
        int activeTint = customVisual ? muted : primary;
        killSlider.setTrackActiveTintList(ColorStateList.valueOf(activeTint));
        killSlider.setThumbTintList(ColorStateList.valueOf(activeTint));
        killSlider.setTickActiveTintList(ColorStateList.valueOf(
                UiUtils.ensureContrast(getColor(R.color.card_bg), activeTint)));

        if (level == GlobalPolicyPresets.KillLevel.NONE || enabledCount == 0) {
            statusBadge.setBackgroundResource(R.drawable.bg_residency_badge_neutral);
            statusBadge.setTextColor(getColor(R.color.chip_text));
        } else if (level == GlobalPolicyPresets.KillLevel.STANDARD) {
            statusBadge.setBackgroundResource(R.drawable.bg_mode_balanced);
            statusBadge.setTextColor(getColor(R.color.mode_balanced_text));
        } else if (level == GlobalPolicyPresets.KillLevel.STRONG) {
            statusBadge.setBackgroundResource(R.drawable.bg_mode_low_power);
            statusBadge.setTextColor(getColor(R.color.mode_low_power_text));
        } else if (level == GlobalPolicyPresets.KillLevel.ALL) {
            statusBadge.setBackgroundResource(R.drawable.bg_mode_active);
            statusBadge.setTextColor(getColor(R.color.mode_active_text));
        } else {
            statusBadge.setBackgroundResource(R.drawable.bg_mode_custom);
            statusBadge.setTextColor(getColor(R.color.mode_custom_text));
        }
    }

    private static int summaryForLevel(GlobalPolicyPresets.KillLevel level) {
        switch (level) {
            case NONE: return R.string.kill_level_summary_none;
            case STANDARD: return R.string.kill_level_summary_standard;
            case STRONG: return R.string.kill_level_summary_strong;
            case ALL: return R.string.kill_level_summary_all;
            case CUSTOM:
            default: return R.string.kill_level_summary_custom;
        }
    }

    private void setGroupCount(int textId, String group) {
        List<FeatureCatalog.FeatureSpec> specs = FeatureCatalog.forGroup(group);
        int enabled = GlobalPolicyPresets.countEnabled(this, specs, this::isNotApplicable);
        int visible = GlobalPolicyPresets.countVisible(specs, this::isNotApplicable);
        TextView view = findViewById(textId);
        if (enabled == 0) {
            view.setText(R.string.none_enabled);
            view.setTextColor(getColor(R.color.item_summary));
        } else {
            view.setText(getString(R.string.global_kill_count_badge, enabled, visible));
            view.setTextColor(UiUtils.accentTextColor(this));
        }
    }

    private boolean isNotApplicable(String hookTargetId) {
        return hookStatus != null && hookStatus.isNotApplicable(hookTargetId);
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            if (activeDialog.isShowing()) activeDialog.dismiss();
            activeDialog = null;
        }
    }
}
