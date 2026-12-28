package com.frostwork.bgenhance.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.frostwork.bgenhance.ModuleApplication;
import com.frostwork.bgenhance.ModuleSettings;
import com.frostwork.bgenhance.R;
import com.frostwork.bgenhance.residency.config.GlobalFreezeConfig;
import com.frostwork.bgenhance.residency.model.FreezePolicy;
import com.frostwork.bgenhance.residency.model.RefreezeMode;
import com.frostwork.bgenhance.residency.model.RefreezePolicy;
import com.frostwork.bgenhance.residency.model.ResidencySectionPresets;
import com.frostwork.bgenhance.residency.model.ResourcePolicy;
import com.frostwork.bgenhance.residency.model.WakeMode;
import com.frostwork.bgenhance.residency.model.WakePolicy;
import com.frostwork.bgenhance.residency.runtime.ResidencyHookRequirements;
import com.frostwork.bgenhance.ui.residency.ResidencyPolicyEditorContract;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
import com.google.android.material.snackbar.Snackbar;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Bidirectional slider-driven global freeze settings page centered on System Default:
 * left accelerates freezing / power-saving; right relaxes or disables freezing.
 */
public final class GlobalFreezeSettingsActivity extends AppCompatActivity {
    private static final String KEY_CONFIRM_POWER_SAVING =
            "confirmed_risk.global_freeze_power_saving";
    private static final String KEY_CONFIRM_NEVER_FREEZE =
            "confirmed_risk.global_freeze_never_freeze";
    private static final String STATE_PENDING_SECTION = "pending_section";

    private TextView masterDisabledBanner;
    private TextView dryRunBanner;
    private TextView levelTitle;
    private TextView statusBadge;
    private TextView levelSummary;
    private TextView hookWarning;
    private Slider freezeSlider;
    private View sliderCard;
    private View detailsCard;
    private TextView freezeScopeValue;
    private TextView wakeValue;
    private TextView refreezeValue;
    private HookStatusViewModel hookStatusViewModel;
    private HookStatusViewModel.State hookStatus;
    private AlertDialog activeDialog;
    private ResidencyPolicyEditorContract.Section pendingSection;
    private boolean binding;
    private boolean dragging;
    private boolean resumedOnce;

    private final ActivityResultLauncher<Intent> sectionEditor = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                ResidencyPolicyEditorContract.Section expected = pendingSection;
                pendingSection = null;
                if (result.getResultCode() != RESULT_OK || expected == null) return;
                if (!ModuleSettings.getLocalBoolean(this, ModuleSettings.KEY_MASTER_ENABLE)) {
                    return;
                }
                try {
                    GlobalFreezeConfig updated =
                            ResidencyPolicyEditorContract.readGlobalFreezeResult(
                                    result.getData(), expected);
                    saveGlobalFreeze(updated, false);
                } catch (IllegalArgumentException exception) {
                    Snackbar.make(
                            findViewById(android.R.id.content),
                            R.string.settings_save_failed,
                            Snackbar.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            String raw = savedInstanceState.getString(STATE_PENDING_SECTION);
            if (raw != null) {
                try {
                    pendingSection = ResidencyPolicyEditorContract.Section.valueOf(raw);
                } catch (IllegalArgumentException ignored) {
                    pendingSection = null;
                }
            }
        }
        setContentView(R.layout.activity_global_freeze_settings);
        UiUtils.applyWindowStyle(this);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        UiUtils.applyEdgeToEdge(this, toolbar, findViewById(R.id.global_freeze_scroll), null);
        toolbar.setNavigationOnClickListener(v -> finish());
        ModuleSettings.ensureDefaults(this);

        bindViews();
        bindListeners();
        hookStatusViewModel = HookStatusViewModel.create(this);
        hookStatus = hookStatusViewModel.state();
        hookStatusViewModel.setListener(state -> {
            hookStatus = state;
            refreshHookWarning(ModuleSettings.getGlobalFreezeConfig(this));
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
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        if (pendingSection != null) {
            outState.putString(STATE_PENDING_SECTION, pendingSection.name());
        }
        super.onSaveInstanceState(outState);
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
        levelTitle = findViewById(R.id.text_freeze_level_title);
        statusBadge = findViewById(R.id.badge_global_freeze_status);
        levelSummary = findViewById(R.id.text_freeze_level_summary);
        hookWarning = findViewById(R.id.text_global_freeze_hook_warning);
        freezeSlider = findViewById(R.id.slider_global_freeze);
        sliderCard = findViewById(R.id.card_global_freeze_slider);
        detailsCard = findViewById(R.id.card_global_freeze_details);
        freezeScopeValue = findViewById(R.id.value_global_freeze_scope);
        wakeValue = findViewById(R.id.value_global_freeze_wake);
        refreezeValue = findViewById(R.id.value_global_freeze_refreeze);

        if (getResources().getConfiguration().fontScale >= 1.5f) {
            findViewById(R.id.label_freeze_slider_center).setVisibility(View.GONE);
        }
    }

    private void bindListeners() {
        freezeSlider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider slider) {
                dragging = true;
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider slider) {
                dragging = false;
                if (!ModuleSettings.getLocalBoolean(
                        GlobalFreezeSettingsActivity.this, ModuleSettings.KEY_MASTER_ENABLE)) {
                    refreshAll();
                    return;
                }
                commitFreezeLevel(GlobalPolicyPresets.FreezeLevel.fromSliderTick(
                        Math.round(slider.getValue())));
            }
        });

        freezeSlider.addOnChangeListener((slider, value, fromUser) -> {
            if (!fromUser || binding) return;
            GlobalPolicyPresets.FreezeLevel preview =
                    GlobalPolicyPresets.FreezeLevel.fromSliderTick(Math.round(value));
            GlobalFreezeConfig previewConfig = GlobalPolicyPresets.globalFreezeConfig(preview);
            renderLevelHeader(preview, previewConfig, false);
            refreshHookWarning(previewConfig);
            if (!dragging) {
                commitFreezeLevel(preview);
            }
        });

        findViewById(R.id.row_global_freeze_scope).setOnClickListener(v ->
                launchDetail(ResidencyPolicyEditorContract.Section.FREEZE));
        findViewById(R.id.row_global_freeze_wake).setOnClickListener(v ->
                launchDetail(ResidencyPolicyEditorContract.Section.WAKE));
        findViewById(R.id.row_global_freeze_refreeze).setOnClickListener(v ->
                launchDetail(ResidencyPolicyEditorContract.Section.REFREEZE));
    }

    private void launchDetail(ResidencyPolicyEditorContract.Section section) {
        if (!ModuleSettings.getLocalBoolean(this, ModuleSettings.KEY_MASTER_ENABLE)) return;
        pendingSection = section;
        GlobalFreezeConfig current = ModuleSettings.getGlobalFreezeConfig(this);
        sectionEditor.launch(ResidencyPolicyEditorContract.createGlobalFreezeIntent(
                this, section, current));
    }

    void commitFreezeLevel(GlobalPolicyPresets.FreezeLevel target) {
        if (!target.isFixed()) {
            refreshAll();
            return;
        }
        GlobalFreezeConfig current = ModuleSettings.getGlobalFreezeConfig(this);
        GlobalFreezeConfig desired = GlobalPolicyPresets.globalFreezeConfig(target);
        if (current.equals(desired)) {
            refreshAll();
            return;
        }
        if (target == GlobalPolicyPresets.FreezeLevel.POWER_SAVING
                && !ModuleSettings.prefs(this).getBoolean(KEY_CONFIRM_POWER_SAVING, false)) {
            showFreezeConfirmation(
                    target,
                    R.string.global_freeze_risk_power_title,
                    R.string.global_freeze_risk_power_message,
                    KEY_CONFIRM_POWER_SAVING);
            return;
        }
        if (target == GlobalPolicyPresets.FreezeLevel.NEVER_FREEZE
                && !ModuleSettings.prefs(this).getBoolean(KEY_CONFIRM_NEVER_FREEZE, false)) {
            showFreezeConfirmation(
                    target,
                    R.string.global_freeze_risk_never_title,
                    R.string.global_freeze_risk_never_message,
                    KEY_CONFIRM_NEVER_FREEZE);
            return;
        }
        saveGlobalFreeze(desired, true);
    }

    private void showFreezeConfirmation(
            GlobalPolicyPresets.FreezeLevel target,
            int titleRes,
            int messageRes,
            String confirmKey) {
        refreshAll();
        dismissActiveDialog();
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(titleRes)
                .setMessage(messageRes)
                .setNegativeButton(R.string.cancel, (d, which) -> refreshAll())
                .setPositiveButton(R.string.apply_anyway, (d, which) -> {
                    if (!saveGlobalFreeze(GlobalPolicyPresets.globalFreezeConfig(target), true)) {
                        return;
                    }
                    ModuleSettings.prefs(this).edit().putBoolean(confirmKey, true).apply();
                })
                .setOnCancelListener(d -> refreshAll())
                .create();
        dialog.setOnDismissListener(d -> {
            if (activeDialog == dialog) activeDialog = null;
        });
        activeDialog = dialog;
        dialog.show();
    }

    private boolean saveGlobalFreeze(GlobalFreezeConfig next, boolean showPresetSnackbar) {
        GlobalFreezeConfig previous = ModuleSettings.getGlobalFreezeConfig(this);
        boolean saved = ModuleSettings.setGlobalFreezeConfig(this, next);
        refreshAll();
        if (!saved) {
            Snackbar.make(
                    findViewById(android.R.id.content),
                    R.string.settings_save_failed,
                    Snackbar.LENGTH_LONG).show();
            return false;
        }
        if (showPresetSnackbar && !previous.equals(next)) {
            GlobalPolicyPresets.FreezeLevel level = GlobalPolicyPresets.deriveFreezeLevel(next);
            String label = GlobalPolicyPresets.freezeLevelLabel(this, level);
            Snackbar.make(
                    findViewById(android.R.id.content),
                    getString(R.string.global_freeze_applied, label),
                    Snackbar.LENGTH_LONG)
                    .setAction(R.string.undo, v -> restoreGlobalFreeze(previous))
                    .show();
        }
        return true;
    }

    private void restoreGlobalFreeze(GlobalFreezeConfig previous) {
        if (isFinishing() || isDestroyed()) return;
        boolean restored = ModuleSettings.setGlobalFreezeConfig(this, previous);
        refreshAll();
        Snackbar.make(
                findViewById(android.R.id.content),
                restored ? R.string.global_freeze_undone : R.string.settings_save_failed,
                Snackbar.LENGTH_SHORT).show();
    }

    private void refreshAll() {
        boolean master = ModuleSettings.getLocalBoolean(this, ModuleSettings.KEY_MASTER_ENABLE);
        boolean dryRun = ModuleSettings.getLocalBoolean(this, ModuleSettings.KEY_DRY_RUN);
        masterDisabledBanner.setVisibility(master ? View.GONE : View.VISIBLE);
        dryRunBanner.setVisibility(master && dryRun ? View.VISIBLE : View.GONE);

        GlobalFreezeConfig current = ModuleSettings.getGlobalFreezeConfig(this);
        GlobalPolicyPresets.FreezeLevel derived = GlobalPolicyPresets.deriveFreezeLevel(current);
        int sliderPos = derived.isFixed()
                ? derived.sliderTick()
                : GlobalPolicyPresets.referenceFreezeTick(
                        current.freezePolicy(),
                        current.wakePolicy(),
                        current.refreezePolicy(),
                        current.blockAndroidFreeze());
        binding = true;
        freezeSlider.setValue(sliderPos);
        binding = false;

        renderLevelHeader(derived, current, !derived.isFixed());
        refreshHookWarning(current);
        renderDetailRows(current);

        freezeSlider.setEnabled(master);
        sliderCard.setAlpha(master ? 1f : 0.55f);
        detailsCard.setAlpha(master ? 1f : 0.55f);
        for (int rowId : new int[] {
                R.id.row_global_freeze_scope,
                R.id.row_global_freeze_wake,
                R.id.row_global_freeze_refreeze
        }) {
            findViewById(rowId).setEnabled(master);
        }
    }

    private void renderLevelHeader(
            GlobalPolicyPresets.FreezeLevel level,
            GlobalFreezeConfig config,
            boolean customVisual) {
        levelTitle.setText(GlobalPolicyPresets.freezeLevelLabel(this, level));
        if (level == GlobalPolicyPresets.FreezeLevel.CUSTOM) {
            String traits = GlobalPolicyPresets.summarizeCustomFreeze(
                    this,
                    config.freezePolicy(),
                    config.wakePolicy(),
                    ResourcePolicy.followSystem(),
                    config.refreezePolicy(),
                    config.blockAndroidFreeze());
            levelSummary.setText(getString(R.string.freeze_level_summary_custom, traits));
        } else {
            levelSummary.setText(summaryForLevel(level));
        }

        int primary = UiUtils.themeColor(this, androidx.appcompat.R.attr.colorPrimary, R.color.brand);
        int muted = getColor(R.color.item_summary);
        int activeTint = customVisual ? muted : primary;
        freezeSlider.setTrackActiveTintList(ColorStateList.valueOf(activeTint));
        freezeSlider.setThumbTintList(ColorStateList.valueOf(activeTint));
        freezeSlider.setTickActiveTintList(ColorStateList.valueOf(
                UiUtils.ensureContrast(getColor(R.color.card_bg), activeTint)));

        switch (level) {
            case POWER_SAVING:
                statusBadge.setText(R.string.freeze_badge_power_saving);
                statusBadge.setBackgroundResource(R.drawable.bg_mode_low_power);
                statusBadge.setTextColor(getColor(R.color.mode_low_power_text));
                break;
            case FAST_FREEZE:
                statusBadge.setText(R.string.freeze_badge_fast);
                statusBadge.setBackgroundResource(R.drawable.bg_mode_balanced);
                statusBadge.setTextColor(getColor(R.color.mode_balanced_text));
                break;
            case SYSTEM_DEFAULT:
                statusBadge.setText(R.string.freeze_badge_system);
                statusBadge.setBackgroundResource(R.drawable.bg_residency_badge_neutral);
                statusBadge.setTextColor(getColor(R.color.chip_text));
                break;
            case SCREEN_ON:
                statusBadge.setText(R.string.freeze_badge_screen_on);
                statusBadge.setBackgroundResource(R.drawable.bg_mode_active);
                statusBadge.setTextColor(getColor(R.color.mode_active_text));
                break;
            case NEVER_FREEZE:
                statusBadge.setText(R.string.freeze_badge_never);
                statusBadge.setBackgroundResource(R.drawable.bg_diagnostics_status_warning);
                statusBadge.setTextColor(getColor(R.color.banner_warning_text));
                break;
            case CUSTOM:
            default:
                statusBadge.setText(R.string.freeze_level_custom);
                statusBadge.setBackgroundResource(R.drawable.bg_mode_custom);
                statusBadge.setTextColor(getColor(R.color.mode_custom_text));
                break;
        }
    }

    private void renderDetailRows(GlobalFreezeConfig config) {
        FreezePolicy freeze = config.freezePolicy();
        boolean neverFreeze = freeze.fullExemption();
        freezeScopeValue.setText(buildFreezeScopeSummary(config));
        freezeScopeValue.setTextColor(UiUtils.accentTextColor(this));

        if (neverFreeze) {
            wakeValue.setText(R.string.freeze_inactive_under_never);
            wakeValue.setTextColor(getColor(R.color.item_summary));
            refreezeValue.setText(R.string.freeze_inactive_under_never);
            refreezeValue.setTextColor(getColor(R.color.item_summary));
        } else {
            int primary = UiUtils.accentTextColor(this);
            wakeValue.setText(buildWakeSummary(config.wakePolicy()));
            wakeValue.setTextColor(primary);
            refreezeValue.setText(buildRefreezeSummary(config.refreezePolicy()));
            refreezeValue.setTextColor(primary);
        }
    }

    private String buildFreezeScopeSummary(GlobalFreezeConfig config) {
        FreezePolicy p = config.freezePolicy();
        if (p.fullExemption()) {
            return getString(R.string.freeze_level_never);
        }
        List<String> parts = new ArrayList<>();
        int blocked = (p.allowNormalFreeze() ? 0 : 1)
                + (p.allowFastFreeze() ? 0 : 1)
                + (p.allowSuperFreeze() ? 0 : 1)
                + (p.allowPreloadFreeze() ? 0 : 1)
                + (config.blockAndroidFreeze() ? 1 : 0);
        if (blocked > 0) {
            parts.add(getString(R.string.residency_section_summary_freeze_blocked, blocked));
        }
        if (p.customTiming()) {
            parts.add(getString(
                    R.string.residency_section_summary_freeze_timing,
                    formatSeconds(p.rToMDelayMs()),
                    formatSeconds(p.mToFDelayMs())));
        }
        if (p.lcdOnExemption()) {
            parts.add(getString(R.string.freeze_level_screen_on));
        }
        return parts.isEmpty()
                ? getString(R.string.freeze_level_system)
                : String.join(" · ", parts);
    }

    private String buildWakeSummary(WakePolicy p) {
        int blocked = p.blockedSources().size()
                + (p.packet().mode() == WakeMode.BLOCK ? 1 : 0)
                + (p.alarm().mode() == WakeMode.BLOCK ? 1 : 0);
        boolean throttled = p.packet().mode() == WakeMode.THROTTLE
                || p.alarm().mode() == WakeMode.THROTTLE;
        if (blocked == 0 && !throttled) {
            return getString(R.string.residency_preset_normal_wake);
        }
        List<String> parts = new ArrayList<>();
        if (throttled) parts.add(getString(R.string.residency_section_summary_wake_throttled));
        if (blocked > 0) {
            parts.add(getString(R.string.residency_section_summary_wake_blocked, blocked));
        }
        return String.join(" · ", parts);
    }

    private String buildRefreezeSummary(RefreezePolicy p) {
        if (p.mode() == RefreezeMode.AFTER_WAKE) {
            return getString(
                    R.string.residency_section_summary_refreeze_delay,
                    formatSeconds(p.defaultDelayMs()));
        }
        if (p.mode() == RefreezeMode.DISABLED) {
            return getString(R.string.residency_preset_refreeze_disabled);
        }
        return getString(R.string.freeze_level_system);
    }

    private void refreshHookWarning(GlobalFreezeConfig config) {
        if (hookStatus == null || !config.isActive()) {
            hookWarning.setVisibility(View.GONE);
            return;
        }
        Set<String> required = ResidencyHookRequirements.forGlobalFreeze(config);
        boolean missing = false;
        for (String target : required) {
            if (hookStatus.isExplicitlyUnavailable(target)) {
                missing = true;
                break;
            }
        }
        hookWarning.setVisibility(missing ? View.VISIBLE : View.GONE);
    }

    private static int summaryForLevel(GlobalPolicyPresets.FreezeLevel level) {
        switch (level) {
            case POWER_SAVING: return R.string.freeze_level_summary_power_saving;
            case FAST_FREEZE: return R.string.freeze_level_summary_fast;
            case SYSTEM_DEFAULT: return R.string.freeze_level_summary_system;
            case SCREEN_ON: return R.string.freeze_level_summary_screen_on;
            case NEVER_FREEZE: return R.string.freeze_level_summary_never;
            case CUSTOM:
            default: return R.string.freeze_level_summary_system;
        }
    }

    private static String formatSeconds(long ms) {
        if (ms % 1_000L == 0L) return String.valueOf(ms / 1_000L);
        return String.format(Locale.US, "%.3f", ms / 1_000d)
                .replaceAll("0+$", "")
                .replaceAll("\\.$", "");
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            if (activeDialog.isShowing()) activeDialog.dismiss();
            activeDialog = null;
        }
    }
}
