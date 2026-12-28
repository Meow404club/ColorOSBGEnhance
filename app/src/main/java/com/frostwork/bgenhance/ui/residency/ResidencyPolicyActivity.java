package com.frostwork.bgenhance.ui.residency;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.frostwork.bgenhance.ModuleApplication;
import com.frostwork.bgenhance.ModuleSettings;
import com.frostwork.bgenhance.R;
import com.frostwork.bgenhance.residency.config.GlobalFreezeConfig;
import com.frostwork.bgenhance.residency.model.AppResidencyPolicy;
import com.frostwork.bgenhance.residency.model.FreezePolicy;
import com.frostwork.bgenhance.residency.model.KillPolicy;
import com.frostwork.bgenhance.residency.model.RefreezeMode;
import com.frostwork.bgenhance.residency.model.RefreezePolicy;
import com.frostwork.bgenhance.residency.model.ResidencyMode;
import com.frostwork.bgenhance.residency.model.ResidencyPolicyDocument;
import com.frostwork.bgenhance.residency.model.ResidencySectionPresets;
import com.frostwork.bgenhance.residency.model.ResourcePolicy;
import com.frostwork.bgenhance.residency.model.WakeMode;
import com.frostwork.bgenhance.residency.model.WakePolicy;
import com.frostwork.bgenhance.residency.model.WakeSource;
import com.frostwork.bgenhance.residency.runtime.ResidencyHookRequirements;
import com.frostwork.bgenhance.ui.FeatureCatalog;
import com.frostwork.bgenhance.ui.GlobalPolicyPresets;
import com.frostwork.bgenhance.ui.HookStatusViewModel;
import com.frostwork.bgenhance.ui.UiUtils;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.snackbar.Snackbar;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Edits one application policy with two symmetrical override cards:
 * 1) Anti-Kill override switch + 4-stop slider + fine-tuning row
 * 2) Bidirectional Freeze override switch + 5-stop slider + 4 fine-tuning rows
 */
public final class ResidencyPolicyActivity extends AppCompatActivity {
    public static final String EXTRA_PACKAGE_NAME = "package_name";
    public static final String EXTRA_USER_ID = "user_id";
    private static final String STATE_USER_ID = "user_id";
    private static final String STATE_FORM_READY = "form_ready";
    private static final String STATE_DRAFT = "draft";
    private static final String STATE_PENDING_SECTION = "pending_section";

    private String packageName;
    private int userId;
    private String restoredDraft;
    private ResidencyPolicyEditorContract.Section pendingSection;
    private ResidencyPolicyEditorContract.Section pendingSectionResultSection;
    private Intent pendingSectionResultData;
    private ResidencyPolicyViewModel viewModel;
    private HookStatusViewModel hookStatusViewModel;
    private HookStatusViewModel.State hookStatus;
    private ResidencyAppIconLoader iconLoader;
    private ResidencyPolicyDraft loadedDraft;
    private ResidencyPolicyDraft workingDraft;
    private ResidencyAppItem app;
    private AlertDialog activeDialog;
    private boolean existingRule;
    private boolean bound;
    private boolean formEditable;
    private boolean saving;
    private boolean bindingControls;
    private boolean draggingKillSlider;
    private boolean draggingFreezeSlider;
    private final ModuleApplication.StateListener moduleStateListener = () ->
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) updateApplyNotice();
            });

    private final ActivityResultLauncher<Intent> sectionEditor = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                ResidencyPolicyEditorContract.Section expected = pendingSection;
                pendingSection = null;
                if (result.getResultCode() != RESULT_OK || expected == null) {
                    return;
                }
                if (!bound || workingDraft == null) {
                    pendingSectionResultSection = expected;
                    pendingSectionResultData = result.getData();
                    return;
                }
                if (!isPolicyEditorEditable()) {
                    return;
                }
                applySectionResult(expected, result.getData());
            });

    private MaterialToolbar toolbar;
    private View content;
    private View bottomBar;
    private View errorState;
    private View progress;
    private View enabledRow;
    private MaterialSwitch enabledSwitch;

    // Card 1: Anti-Kill override
    private View killCard;
    private View killOverrideRow;
    private MaterialSwitch killOverrideSwitch;
    private TextView killFollowGlobalSummary;
    private View killOverrideControls;
    private TextView killLevelTitle;
    private TextView killLevelBadge;
    private Slider killSlider;
    private TextView killLevelSummary;

    // Card 2: Bidirectional Freeze override
    private View freezeCard;
    private View freezeOverrideRow;
    private MaterialSwitch freezeOverrideSwitch;
    private TextView freezeFollowGlobalSummary;
    private View freezeOverrideControls;
    private TextView freezeLevelTitle;
    private TextView freezeLevelBadge;
    private Slider freezeSlider;
    private TextView freezeLevelSummary;
    private View riskNotices;
    private View highRiskRow;
    private View experimentalRiskRow;
    private TextView highRiskSummary;
    private TextView experimentalRiskSummary;

    private TextView applyNotice;
    private MaterialButton saveButton;
    private MaterialButton deleteButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        packageName = getIntent().getStringExtra(EXTRA_PACKAGE_NAME);
        userId = getIntent().getIntExtra(EXTRA_USER_ID, AppResidencyPolicy.PRIMARY_USER_ID);
        if (packageName == null || packageName.isEmpty()) {
            finish();
            return;
        }
        if (savedInstanceState != null) {
            if (savedInstanceState.containsKey(STATE_USER_ID)) {
                userId = savedInstanceState.getInt(STATE_USER_ID);
            }
            if (shouldRestoreFormState(savedInstanceState)) {
                restoredDraft = savedInstanceState.getString(STATE_DRAFT);
            }
            pendingSection = parseSection(savedInstanceState.getString(STATE_PENDING_SECTION));
        }
        setContentView(R.layout.activity_residency_policy);
        UiUtils.applyWindowStyle(this);
        iconLoader = new ResidencyAppIconLoader(this);
        bindViews();
        hookStatusViewModel = HookStatusViewModel.create(this);
        hookStatusViewModel.setListener(state -> {
            hookStatus = state;
            updateGlobalSummaries();
            updateApplyNotice();
        });
        hookStatus = hookStatusViewModel.state();
        updateApplyNotice();
        viewModel = new ResidencyPolicyViewModel(getApplicationContext(), packageName, userId);
        viewModel.setListener(this::render);
        bindInteractions();
        viewModel.load();
    }

    @Override
    protected void onStart() {
        super.onStart();
        ModuleApplication.addStateListener(moduleStateListener);
    }

    @Override
    protected void onStop() {
        ModuleApplication.removeStateListener(moduleStateListener);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        ModuleApplication.removeStateListener(moduleStateListener);
        dismissActiveDialog();
        if (viewModel != null) viewModel.close();
        if (hookStatusViewModel != null) hookStatusViewModel.close();
        if (iconLoader != null) iconLoader.close();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hookStatusViewModel != null) {
            hookStatusViewModel.refresh();
            hookStatus = hookStatusViewModel.state();
        }
        updateGlobalSummaries();
        updateApplyNotice();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putInt(STATE_USER_ID, userId);
        outState.putBoolean(STATE_FORM_READY, bound && app != null && workingDraft != null);
        if (workingDraft != null) {
            ResidencyPolicyDraft snapshot = snapshotDraft();
            outState.putString(
                    STATE_DRAFT,
                    ResidencyPolicyEditorContract.encodeDraft(packageName, userId, snapshot));
        }
        if (pendingSection != null) {
            outState.putString(STATE_PENDING_SECTION, pendingSection.name());
        }
        super.onSaveInstanceState(outState);
    }

    private void bindViews() {
        toolbar = findViewById(R.id.toolbar);
        View scrollView = findViewById(R.id.residency_policy_scroll);
        bottomBar = findViewById(R.id.residency_policy_bottom_bar);
        UiUtils.applyEdgeToEdge(this, toolbar, scrollView, bottomBar);

        content = findViewById(R.id.residency_policy_content);
        errorState = findViewById(R.id.residency_policy_error_state);
        progress = findViewById(R.id.residency_policy_progress);
        enabledRow = findViewById(R.id.residency_policy_enabled_row);
        enabledSwitch = findViewById(R.id.residency_policy_enabled);

        killCard = findViewById(R.id.residency_kill_card);
        killOverrideRow = findViewById(R.id.residency_kill_override_row);
        killOverrideSwitch = findViewById(R.id.residency_kill_override_switch);
        killFollowGlobalSummary = findViewById(R.id.residency_kill_follow_global_summary);
        killOverrideControls = findViewById(R.id.residency_kill_override_controls);
        killLevelTitle = findViewById(R.id.residency_kill_level_title);
        killLevelBadge = findViewById(R.id.residency_kill_level_badge);
        killSlider = findViewById(R.id.residency_kill_slider);
        killLevelSummary = findViewById(R.id.residency_kill_level_summary);

        freezeCard = findViewById(R.id.residency_freeze_card);
        freezeOverrideRow = findViewById(R.id.residency_freeze_override_row);
        freezeOverrideSwitch = findViewById(R.id.residency_freeze_override_switch);
        freezeFollowGlobalSummary = findViewById(R.id.residency_freeze_follow_global_summary);
        freezeOverrideControls = findViewById(R.id.residency_freeze_override_controls);
        freezeLevelTitle = findViewById(R.id.residency_freeze_level_title);
        freezeLevelBadge = findViewById(R.id.residency_freeze_level_badge);
        freezeSlider = findViewById(R.id.residency_freeze_slider);
        freezeLevelSummary = findViewById(R.id.residency_freeze_level_summary);

        riskNotices = findViewById(R.id.residency_risk_notices);
        highRiskRow = findViewById(R.id.residency_risk_high_row);
        experimentalRiskRow = findViewById(R.id.residency_risk_experimental_row);
        highRiskSummary = findViewById(R.id.residency_risk_high_summary);
        experimentalRiskSummary = findViewById(R.id.residency_risk_experimental_summary);
        adaptRiskNoticeLayout();

        if (getResources().getConfiguration().fontScale >= 1.5f) {
            findViewById(R.id.residency_freeze_slider_center).setVisibility(View.GONE);
        }

        applyNotice = findViewById(R.id.residency_policy_apply_notice);
        saveButton = findViewById(R.id.residency_policy_save);
        deleteButton = findViewById(R.id.residency_policy_delete);
    }

    private void adaptRiskNoticeLayout() {
        adaptRiskNoticeRow(
                this,
                (LinearLayout) highRiskRow,
                findViewById(R.id.residency_risk_high_badge),
                highRiskSummary,
                getResources().getConfiguration().fontScale);
        adaptRiskNoticeRow(
                this,
                (LinearLayout) experimentalRiskRow,
                findViewById(R.id.residency_risk_experimental_badge),
                experimentalRiskSummary,
                getResources().getConfiguration().fontScale);
    }

    static void adaptRiskNoticeRow(
            android.content.Context context,
            LinearLayout row,
            View badge,
            TextView summary,
            float fontScale) {
        boolean stacked = fontScale >= 1.5f;
        row.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams badgeParams =
                (LinearLayout.LayoutParams) badge.getLayoutParams();
        badgeParams.width = ViewGroup.LayoutParams.WRAP_CONTENT;
        badgeParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        badge.setLayoutParams(badgeParams);

        LinearLayout.LayoutParams summaryParams =
                (LinearLayout.LayoutParams) summary.getLayoutParams();
        summaryParams.width = stacked ? ViewGroup.LayoutParams.MATCH_PARENT : 0;
        summaryParams.weight = stacked ? 0f : 1f;
        summaryParams.setMarginStart(stacked ? 0 : UiUtils.dp(context, 14));
        summaryParams.topMargin = stacked ? UiUtils.dp(context, 8) : 0;
        summary.setLayoutParams(summaryParams);
    }

    private void bindInteractions() {
        toolbar.setNavigationOnClickListener(view -> attemptLeave());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                attemptLeave();
            }
        });
        findViewById(R.id.residency_policy_retry).setOnClickListener(view -> viewModel.load());
        saveButton.setOnClickListener(view -> save());
        deleteButton.setOnClickListener(view -> confirmDelete());

        enabledRow.setOnClickListener(view -> {
            if (isFormEditable() && view.isEnabled() && enabledSwitch.isEnabled()) {
                enabledSwitch.toggle();
            }
        });
        enabledSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!bindingControls && workingDraft != null) {
                workingDraft = workingDraft.withEnabled(checked);
            }
            updatePolicyEditorEnabledState();
            updateApplyNotice();
        });

        killOverrideRow.setOnClickListener(view -> {
            if (isPolicyEditorEditable() && killOverrideSwitch.isEnabled()) {
                killOverrideSwitch.toggle();
            }
        });
        killOverrideSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingControls || workingDraft == null) return;
            if (!isPolicyEditorEditable()) {
                renderKillCard();
                return;
            }
            workingDraft = workingDraft.withKillOverride(checked);
            renderKillCard();
            updateApplyNotice();
        });

        killSlider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider slider) {
                draggingKillSlider = true;
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider slider) {
                draggingKillSlider = false;
                if (!isPolicyEditorEditable() || workingDraft == null
                        || !workingDraft.killOverride()) {
                    renderKillCard();
                    return;
                }
                applyKillSliderTick(Math.round(slider.getValue()));
            }
        });
        killSlider.addOnChangeListener((slider, value, fromUser) -> {
            if (!fromUser || bindingControls || workingDraft == null) return;
            if (!isPolicyEditorEditable() || !workingDraft.killOverride()) {
                renderKillCard();
                return;
            }
            GlobalPolicyPresets.KillLevel level =
                    GlobalPolicyPresets.KillLevel.fromSliderTick(Math.round(value));
            KillPolicy previewPolicy = GlobalPolicyPresets.perAppKillPolicy(level);
            renderKillHeader(level, previewPolicy, false);
            if (!draggingKillSlider) {
                applyKillSliderTick(Math.round(value));
            }
        });

        freezeOverrideRow.setOnClickListener(view -> {
            if (isPolicyEditorEditable() && freezeOverrideSwitch.isEnabled()) {
                freezeOverrideSwitch.toggle();
            }
        });
        freezeOverrideSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingControls || workingDraft == null) return;
            if (!isPolicyEditorEditable()) {
                renderFreezeCard();
                return;
            }
            workingDraft = workingDraft.withFreezeOverride(checked);
            renderFreezeCard();
            updateApplyNotice();
        });

        freezeSlider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider slider) {
                draggingFreezeSlider = true;
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider slider) {
                draggingFreezeSlider = false;
                if (!isPolicyEditorEditable() || workingDraft == null
                        || !workingDraft.freezeOverride()) {
                    renderFreezeCard();
                    return;
                }
                applyFreezeSliderTick(Math.round(slider.getValue()));
            }
        });
        freezeSlider.addOnChangeListener((slider, value, fromUser) -> {
            if (!fromUser || bindingControls || workingDraft == null) return;
            if (!isPolicyEditorEditable() || !workingDraft.freezeOverride()) {
                renderFreezeCard();
                return;
            }
            GlobalPolicyPresets.FreezeLevel level =
                    GlobalPolicyPresets.FreezeLevel.fromSliderTick(Math.round(value));
            renderFreezeHeader(
                    level,
                    GlobalPolicyPresets.freezePolicy(level),
                    GlobalPolicyPresets.wakePolicy(level),
                    ResourcePolicy.followSystem(),
                    GlobalPolicyPresets.refreezePolicy(level),
                    false);
            if (!draggingFreezeSlider) {
                applyFreezeSliderTick(Math.round(value));
            }
        });

        bindSectionRow(R.id.residency_kill_section_row,
                ResidencyPolicyEditorContract.Section.KILL);
        bindSectionRow(R.id.residency_freeze_section_row,
                ResidencyPolicyEditorContract.Section.FREEZE);
        bindSectionRow(R.id.residency_wake_section_row,
                ResidencyPolicyEditorContract.Section.WAKE);
        bindSectionRow(R.id.residency_resource_section_row,
                ResidencyPolicyEditorContract.Section.RESOURCE);
        bindSectionRow(R.id.residency_refreeze_section_row,
                ResidencyPolicyEditorContract.Section.REFREEZE);
    }

    private void applyKillSliderTick(int tick) {
        GlobalPolicyPresets.KillLevel level = GlobalPolicyPresets.KillLevel.fromSliderTick(tick);
        KillPolicy policy = GlobalPolicyPresets.perAppKillPolicy(level);
        workingDraft = workingDraft.withKillPolicy(policy).normalized();
        renderKillCard();
        updateApplyNotice();
    }

    private void applyFreezeSliderTick(int tick) {
        GlobalPolicyPresets.FreezeLevel level =
                GlobalPolicyPresets.FreezeLevel.fromSliderTick(tick);
        workingDraft = workingDraft
                .withFreezePolicy(GlobalPolicyPresets.freezePolicy(level))
                .withWakePolicy(GlobalPolicyPresets.wakePolicy(level))
                .withResourcePolicy(ResourcePolicy.followSystem())
                .withRefreezePolicy(GlobalPolicyPresets.refreezePolicy(level))
                .normalized();
        renderFreezeCard();
        updateApplyNotice();
    }

    private void bindSectionRow(int id, ResidencyPolicyEditorContract.Section section) {
        findViewById(id).setOnClickListener(view -> {
            if (isPolicyEditorEditable() && view.isEnabled()) {
                launchSectionEditor(section);
            }
        });
    }

    void attemptLeave() {
        if (saving) return;
        if (hasUnsavedChanges()) {
            showTrackedDialog(new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.residency_unsaved_title)
                    .setMessage(R.string.residency_unsaved_message)
                    .setPositiveButton(R.string.residency_save, (dialog, which) -> save())
                    .setNegativeButton(R.string.residency_discard, (dialog, which) -> finish())
                    .setNeutralButton(R.string.residency_keep_editing, null)
                    .create());
            return;
        }
        finish();
    }

    boolean hasUnsavedChanges() {
        if (!bound || app == null || app.safety().isRestricted() || loadedDraft == null) {
            return false;
        }
        return !snapshotDraft().equals(loadedDraft);
    }

    private void render(ResidencyPolicyViewModel.State state) {
        switch (state.status()) {
            case LOADING:
                saving = false;
                progress.setVisibility(View.VISIBLE);
                content.setVisibility(View.GONE);
                bottomBar.setVisibility(View.GONE);
                errorState.setVisibility(View.GONE);
                return;
            case READY:
                saving = false;
                progress.setVisibility(View.GONE);
                errorState.setVisibility(View.GONE);
                content.setVisibility(View.VISIBLE);
                bottomBar.setVisibility(View.VISIBLE);
                bindLoadedState(state);
                setBusy(false);
                return;
            case SAVING:
                saving = true;
                progress.setVisibility(View.VISIBLE);
                content.setVisibility(View.VISIBLE);
                bottomBar.setVisibility(View.VISIBLE);
                errorState.setVisibility(View.GONE);
                setBusy(true);
                return;
            case SAVED:
                saving = false;
                Toast.makeText(this, R.string.residency_saved, Toast.LENGTH_SHORT).show();
                setResult(RESULT_OK, new Intent().putExtra(EXTRA_PACKAGE_NAME, packageName));
                finish();
                return;
            case DELETED:
                saving = false;
                Toast.makeText(this, R.string.residency_deleted, Toast.LENGTH_SHORT).show();
                setResult(RESULT_OK, new Intent().putExtra(EXTRA_PACKAGE_NAME, packageName));
                finish();
                return;
            case ERROR:
                saving = false;
                progress.setVisibility(View.GONE);
                if (state.app() == null) {
                    content.setVisibility(View.GONE);
                    bottomBar.setVisibility(View.GONE);
                    errorState.setVisibility(View.VISIBLE);
                } else {
                    content.setVisibility(View.VISIBLE);
                    bottomBar.setVisibility(View.VISIBLE);
                    errorState.setVisibility(View.GONE);
                    setBusy(false);
                    Snackbar.make(
                            findViewById(android.R.id.content),
                            ResidencyUiText.failure(state.failure()),
                            Snackbar.LENGTH_LONG).show();
                }
                return;
            default:
                throw new AssertionError(state.status());
        }
    }

    private void bindLoadedState(ResidencyPolicyViewModel.State state) {
        app = state.app();
        existingRule = state.existingRule();
        loadedDraft = state.draft().normalized();
        if (!bound) {
            bound = true;
            toolbar.setTitle(app.label());
            ((TextView) findViewById(R.id.residency_policy_app_name)).setText(app.label());
            String packageSubtitle = app.userId() > AppResidencyPolicy.PRIMARY_USER_ID
                    ? app.packageName() + " · "
                            + getString(R.string.residency_user_id_label, app.userId())
                    : app.packageName();
            ((TextView) findViewById(R.id.residency_policy_package)).setText(packageSubtitle);
            iconLoader.bind(
                    findViewById(R.id.residency_policy_icon), app.packageName(), app.userId());
            workingDraft = restoreDraftOrDefault(loadedDraft).normalized();
            bindingControls = true;
            enabledSwitch.setChecked(workingDraft.enabled());
            bindingControls = false;

            if (pendingSectionResultSection != null) {
                ResidencyPolicyEditorContract.Section section = pendingSectionResultSection;
                Intent resultData = pendingSectionResultData;
                pendingSectionResultSection = null;
                pendingSectionResultData = null;
                if (!app.safety().isRestricted() && enabledSwitch.isChecked()) {
                    applySectionResult(section, resultData);
                }
            }
            renderKillCard();
            renderFreezeCard();
            restoredDraft = null;
        }
        deleteButton.setVisibility(existingRule ? View.VISIBLE : View.GONE);
        TextView restriction = findViewById(R.id.residency_policy_restriction);
        if (app.safety().isRestricted()) {
            restriction.setText(ResidencyUiText.restriction(app.safety().restriction()));
            restriction.setVisibility(View.VISIBLE);
        } else {
            restriction.setVisibility(View.GONE);
        }
        updateApplyNotice();
    }

    private ResidencyPolicyDraft restoreDraftOrDefault(ResidencyPolicyDraft fallback) {
        if (restoredDraft == null) return fallback;
        try {
            return ResidencyPolicyEditorContract.decodeDraft(packageName, userId, restoredDraft);
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }

    private void renderKillCard() {
        if (workingDraft == null) return;
        boolean override = workingDraft.killOverride();
        bindingControls = true;
        killOverrideSwitch.setChecked(override);
        bindingControls = false;

        killFollowGlobalSummary.setVisibility(override ? View.GONE : View.VISIBLE);
        killOverrideControls.setVisibility(override ? View.VISIBLE : View.GONE);
        updateGlobalSummaries();
        if (!override) return;

        KillPolicy policy = workingDraft.customKillPolicy();
        GlobalPolicyPresets.KillLevel level = GlobalPolicyPresets.matchPerAppKillLevel(policy);
        int count = GlobalPolicyPresets.countKillProtections(policy);
        int tick = level.isFixed()
                ? level.sliderTick()
                : GlobalPolicyPresets.referenceKillTick(count, 8);
        bindingControls = true;
        killSlider.setValue(tick);
        bindingControls = false;

        renderKillHeader(level, policy, !level.isFixed());
        setSectionSummary(R.id.residency_kill_preset_value,
                ResidencyPolicyEditorContract.Section.KILL);
    }

    private void renderKillHeader(
            GlobalPolicyPresets.KillLevel level,
            KillPolicy policy,
            boolean customVisual) {
        int count = GlobalPolicyPresets.countKillProtections(policy);
        killLevelTitle.setText(GlobalPolicyPresets.killLevelLabel(this, level));
        killLevelBadge.setText(count == 0
                ? getString(R.string.kill_level_none)
                : getString(R.string.global_kill_count_badge, count, 8));

        switch (level) {
            case NONE:
                killLevelSummary.setText(R.string.residency_kill_level_summary_none);
                killLevelBadge.setBackgroundResource(R.drawable.bg_residency_badge_neutral);
                killLevelBadge.setTextColor(getColor(R.color.chip_text));
                break;
            case STANDARD:
                killLevelSummary.setText(R.string.residency_kill_level_summary_standard);
                killLevelBadge.setBackgroundResource(R.drawable.bg_mode_balanced);
                killLevelBadge.setTextColor(getColor(R.color.mode_balanced_text));
                break;
            case STRONG:
                killLevelSummary.setText(R.string.residency_kill_level_summary_strong);
                killLevelBadge.setBackgroundResource(R.drawable.bg_mode_low_power);
                killLevelBadge.setTextColor(getColor(R.color.mode_low_power_text));
                break;
            case ALL:
                killLevelSummary.setText(R.string.residency_kill_level_summary_all);
                killLevelBadge.setBackgroundResource(R.drawable.bg_mode_active);
                killLevelBadge.setTextColor(getColor(R.color.mode_active_text));
                break;
            case CUSTOM:
            default:
                killLevelSummary.setText(
                        getString(R.string.residency_kill_level_summary_custom, count));
                killLevelBadge.setBackgroundResource(R.drawable.bg_mode_custom);
                killLevelBadge.setTextColor(getColor(R.color.mode_custom_text));
                break;
        }

        int primary = UiUtils.themeColor(this, androidx.appcompat.R.attr.colorPrimary, R.color.brand);
        int muted = getColor(R.color.item_summary);
        int activeTint = customVisual ? muted : primary;
        killSlider.setTrackActiveTintList(ColorStateList.valueOf(activeTint));
        killSlider.setThumbTintList(ColorStateList.valueOf(activeTint));
        killSlider.setTickActiveTintList(ColorStateList.valueOf(
                UiUtils.ensureContrast(getColor(R.color.card_bg), activeTint)));
    }

    private void renderFreezeCard() {
        if (workingDraft == null) return;
        boolean override = workingDraft.freezeOverride();
        bindingControls = true;
        freezeOverrideSwitch.setChecked(override);
        bindingControls = false;

        freezeFollowGlobalSummary.setVisibility(override ? View.GONE : View.VISIBLE);
        freezeOverrideControls.setVisibility(override ? View.VISIBLE : View.GONE);
        updateGlobalSummaries();
        if (!override) return;

        FreezePolicy freeze = workingDraft.customFreezePolicy();
        WakePolicy wake = workingDraft.customWakePolicy();
        ResourcePolicy resources = workingDraft.customResourcePolicy();
        RefreezePolicy refreeze = workingDraft.customRefreezePolicy();
        GlobalPolicyPresets.FreezeLevel level = GlobalPolicyPresets.matchFreezeComponents(
                freeze, wake, resources, refreeze);
        int tick = level.isFixed()
                ? level.sliderTick()
                : GlobalPolicyPresets.referenceFreezeTick(freeze, wake, refreeze, false);
        bindingControls = true;
        freezeSlider.setValue(tick);
        bindingControls = false;

        renderFreezeHeader(level, freeze, wake, resources, refreeze, !level.isFixed());
        updateRiskNotices(level, freeze, wake, resources);
        setSectionSummary(R.id.residency_freeze_preset_value,
                ResidencyPolicyEditorContract.Section.FREEZE);
        setSectionSummary(R.id.residency_wake_preset_value,
                ResidencyPolicyEditorContract.Section.WAKE);
        setSectionSummary(R.id.residency_resource_preset_value,
                ResidencyPolicyEditorContract.Section.RESOURCE);
        setSectionSummary(R.id.residency_refreeze_preset_value,
                ResidencyPolicyEditorContract.Section.REFREEZE);
    }

    private void renderFreezeHeader(
            GlobalPolicyPresets.FreezeLevel level,
            FreezePolicy freeze,
            WakePolicy wake,
            ResourcePolicy resources,
            RefreezePolicy refreeze,
            boolean customVisual) {
        freezeLevelTitle.setText(GlobalPolicyPresets.freezeLevelLabel(this, level));
        if (level == GlobalPolicyPresets.FreezeLevel.CUSTOM) {
            String traits = GlobalPolicyPresets.summarizeCustomFreeze(
                    this, freeze, wake, resources, refreeze, false);
            freezeLevelSummary.setText(getString(R.string.freeze_level_summary_custom, traits));
        } else {
            freezeLevelSummary.setText(freezeSummaryResource(level));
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
                freezeLevelBadge.setText(R.string.freeze_badge_power_saving);
                freezeLevelBadge.setBackgroundResource(R.drawable.bg_mode_low_power);
                freezeLevelBadge.setTextColor(getColor(R.color.mode_low_power_text));
                break;
            case FAST_FREEZE:
                freezeLevelBadge.setText(R.string.freeze_badge_fast);
                freezeLevelBadge.setBackgroundResource(R.drawable.bg_mode_balanced);
                freezeLevelBadge.setTextColor(getColor(R.color.mode_balanced_text));
                break;
            case SYSTEM_DEFAULT:
                freezeLevelBadge.setText(R.string.freeze_badge_system);
                freezeLevelBadge.setBackgroundResource(R.drawable.bg_residency_badge_neutral);
                freezeLevelBadge.setTextColor(getColor(R.color.chip_text));
                break;
            case SCREEN_ON:
                freezeLevelBadge.setText(R.string.freeze_badge_screen_on);
                freezeLevelBadge.setBackgroundResource(R.drawable.bg_mode_active);
                freezeLevelBadge.setTextColor(getColor(R.color.mode_active_text));
                break;
            case NEVER_FREEZE:
                freezeLevelBadge.setText(R.string.freeze_badge_never);
                freezeLevelBadge.setBackgroundResource(R.drawable.bg_diagnostics_status_warning);
                freezeLevelBadge.setTextColor(getColor(R.color.banner_warning_text));
                break;
            case CUSTOM:
            default:
                freezeLevelBadge.setText(R.string.freeze_level_custom);
                freezeLevelBadge.setBackgroundResource(R.drawable.bg_mode_custom);
                freezeLevelBadge.setTextColor(getColor(R.color.mode_custom_text));
                break;
        }
    }

    private void updateGlobalSummaries() {
        if (killFollowGlobalSummary != null) {
            GlobalPolicyPresets.KillLevel globalKill = GlobalPolicyPresets.deriveGlobalKillLevel(
                    this, this::isNotApplicable);
            int enabled = GlobalPolicyPresets.countEnabled(
                    this, FeatureCatalog.killSpecs(), this::isNotApplicable);
            int visible = GlobalPolicyPresets.countVisible(
                    FeatureCatalog.killSpecs(), this::isNotApplicable);
            String globalKillText = globalKill == GlobalPolicyPresets.KillLevel.NONE
                    ? GlobalPolicyPresets.killLevelLabel(this, globalKill)
                    : getString(R.string.global_kill_preset_with_count,
                            GlobalPolicyPresets.killLevelLabel(this, globalKill),
                            enabled, visible);
            killFollowGlobalSummary.setText(
                    getString(R.string.residency_kill_follow_global_summary, globalKillText));
        }
        if (freezeFollowGlobalSummary != null) {
            GlobalFreezeConfig globalFreeze = ModuleSettings.getGlobalFreezeConfig(this);
            GlobalPolicyPresets.FreezeLevel globalFreezeLevel =
                    GlobalPolicyPresets.deriveFreezeLevel(globalFreeze);
            String globalFreezeText = GlobalPolicyPresets.freezeLevelLabel(this, globalFreezeLevel);
            freezeFollowGlobalSummary.setText(
                    getString(R.string.residency_freeze_follow_global_summary, globalFreezeText));
        }
    }

    private void updateRiskNotices(
            GlobalPolicyPresets.FreezeLevel level,
            FreezePolicy freeze,
            WakePolicy wake,
            ResourcePolicy resources) {
        boolean neverFreeze = level == GlobalPolicyPresets.FreezeLevel.NEVER_FREEZE
                || freeze.fullExemption();
        boolean blocksWake = wake.packet().mode() == WakeMode.BLOCK
                || wake.alarm().mode() == WakeMode.BLOCK
                || !wake.blockedSources().isEmpty();
        boolean keepsResources = resources.keepNetwork() || !resources.keptResources().isEmpty();
        boolean showHigh = neverFreeze || blocksWake || keepsResources
                || level == GlobalPolicyPresets.FreezeLevel.CUSTOM;
        boolean showExperimental = freeze.lcdOnExemption()
                || freeze.customTiming()
                || !freeze.allowFastFreeze()
                || level == GlobalPolicyPresets.FreezeLevel.SCREEN_ON
                || level == GlobalPolicyPresets.FreezeLevel.CUSTOM;

        riskNotices.setVisibility(showHigh || showExperimental ? View.VISIBLE : View.GONE);
        highRiskRow.setVisibility(showHigh ? View.VISIBLE : View.GONE);
        experimentalRiskRow.setVisibility(showExperimental ? View.VISIBLE : View.GONE);
        highRiskSummary.setText(neverFreeze
                ? R.string.residency_risk_active_summary
                : R.string.residency_risk_high_summary);
        experimentalRiskSummary.setText(R.string.residency_risk_experimental_summary);
    }

    private void applySectionResult(
            ResidencyPolicyEditorContract.Section expected, Intent data) {
        try {
            workingDraft = ResidencyPolicyEditorContract.readResult(
                    data, packageName, userId, expected).normalized();
            renderKillCard();
            renderFreezeCard();
            updateApplyNotice();
        } catch (IllegalArgumentException exception) {
            Snackbar.make(
                    findViewById(android.R.id.content),
                    R.string.residency_invalid_policy,
                    Snackbar.LENGTH_LONG).show();
        }
    }

    private void launchSectionEditor(ResidencyPolicyEditorContract.Section section) {
        if (!isPolicyEditorEditable() || workingDraft == null) return;
        pendingSection = section;
        sectionEditor.launch(ResidencyPolicyEditorContract.createIntent(
                this, packageName, userId, section, workingDraft));
    }

    private void setSectionSummary(int viewId, ResidencyPolicyEditorContract.Section section) {
        TextView valueView = findViewById(viewId);
        boolean inactiveUnderNever = workingDraft.customFreezePolicy().fullExemption()
                && (section == ResidencyPolicyEditorContract.Section.WAKE
                        || section == ResidencyPolicyEditorContract.Section.REFREEZE);
        String display = inactiveUnderNever
                ? getString(R.string.freeze_inactive_under_never)
                : buildSectionSummary(section);
        valueView.setText(display);
        valueView.setTextColor(inactiveUnderNever
                ? getColor(R.color.item_summary)
                : UiUtils.accentTextColor(this));
        findViewById(sectionRowId(section)).setContentDescription(getString(
                R.string.residency_section_row_accessibility,
                getString(sectionTitle(section)),
                getString(sectionSummary(section)),
                display));
    }

    private String buildSectionSummary(ResidencyPolicyEditorContract.Section section) {
        String presetLabel = presetLabels(section)[currentPresetIndex(section)];
        switch (section) {
            case KILL: {
                KillPolicy p = workingDraft.customKillPolicy();
                int count = GlobalPolicyPresets.countKillProtections(p);
                if (count == 0) return presetLabel;
                return presetLabel + " · "
                        + getString(R.string.residency_section_summary_kill_count, count, 8);
            }
            case FREEZE: {
                FreezePolicy p = workingDraft.customFreezePolicy();
                if (p.fullExemption()) {
                    return getString(R.string.freeze_level_never);
                }
                List<String> parts = new ArrayList<>();
                int blocked = (p.allowNormalFreeze() ? 0 : 1)
                        + (p.allowFastFreeze() ? 0 : 1)
                        + (p.allowSuperFreeze() ? 0 : 1)
                        + (p.allowPreloadFreeze() ? 0 : 1);
                if (blocked > 0) {
                    parts.add(getString(
                            R.string.residency_section_summary_freeze_blocked, blocked));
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
                return parts.isEmpty() ? presetLabel : String.join(" · ", parts);
            }
            case WAKE: {
                WakePolicy p = workingDraft.customWakePolicy();
                int blockedSources = p.blockedSources().size();
                boolean packetBlocked = p.packet().mode() == WakeMode.BLOCK;
                boolean alarmBlocked = p.alarm().mode() == WakeMode.BLOCK;
                boolean throttled = p.packet().mode() == WakeMode.THROTTLE
                        || p.alarm().mode() == WakeMode.THROTTLE;
                int totalBlocked = blockedSources
                        + (packetBlocked ? 1 : 0)
                        + (alarmBlocked ? 1 : 0);
                if (totalBlocked == 0 && !throttled) return presetLabel;
                List<String> parts = new ArrayList<>();
                if (throttled) {
                    parts.add(getString(R.string.residency_section_summary_wake_throttled));
                }
                if (totalBlocked > 0) {
                    parts.add(getString(
                            R.string.residency_section_summary_wake_blocked, totalBlocked));
                }
                return presetLabel + " · " + String.join(" · ", parts);
            }
            case RESOURCE: {
                ResourcePolicy p = workingDraft.customResourcePolicy();
                int count = (p.keepNetwork() ? 1 : 0) + p.keptResources().size();
                if (count == 0) return presetLabel;
                return presetLabel + " · "
                        + getString(R.string.residency_section_summary_resource_count, count);
            }
            case REFREEZE: {
                RefreezePolicy p = workingDraft.customRefreezePolicy();
                if (p.mode() == RefreezeMode.AFTER_WAKE) {
                    return getString(
                            R.string.residency_section_summary_refreeze_delay,
                            formatSeconds(p.defaultDelayMs()));
                }
                return presetLabel;
            }
            default:
                return presetLabel;
        }
    }

    private static int freezeSummaryResource(GlobalPolicyPresets.FreezeLevel level) {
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

    private static int sectionRowId(ResidencyPolicyEditorContract.Section section) {
        switch (section) {
            case KILL: return R.id.residency_kill_section_row;
            case FREEZE: return R.id.residency_freeze_section_row;
            case WAKE: return R.id.residency_wake_section_row;
            case RESOURCE: return R.id.residency_resource_section_row;
            case REFREEZE: return R.id.residency_refreeze_section_row;
            default: throw new AssertionError(section);
        }
    }

    private static int sectionSummary(ResidencyPolicyEditorContract.Section section) {
        switch (section) {
            case KILL: return R.string.residency_kill_summary;
            case FREEZE: return R.string.residency_freeze_card_summary;
            case WAKE: return R.string.residency_wake_summary;
            case RESOURCE: return R.string.residency_resource_summary;
            case REFREEZE: return R.string.residency_refreeze_summary;
            default: throw new AssertionError(section);
        }
    }

    private int currentPresetIndex(ResidencyPolicyEditorContract.Section section) {
        switch (section) {
            case KILL:
                return ResidencySectionPresets.matchKillPolicy(
                        workingDraft.customKillPolicy()).ordinal();
            case FREEZE:
                return ResidencySectionPresets.matchFreezePolicy(
                        workingDraft.customFreezePolicy()).ordinal();
            case WAKE:
                return ResidencySectionPresets.matchWakePolicy(
                        workingDraft.customWakePolicy()).ordinal();
            case RESOURCE:
                return ResidencySectionPresets.matchResourcePolicy(
                        workingDraft.customResourcePolicy()).ordinal();
            case REFREEZE:
                return ResidencySectionPresets.matchRefreezePolicy(
                        workingDraft.customRefreezePolicy()).ordinal();
            default:
                throw new AssertionError(section);
        }
    }

    private String[] presetLabels(ResidencyPolicyEditorContract.Section section) {
        switch (section) {
            case KILL:
                return getResources().getStringArray(R.array.residency_kill_section_presets);
            case FREEZE:
                return getResources().getStringArray(R.array.residency_freeze_section_presets);
            case WAKE:
                return getResources().getStringArray(R.array.residency_wake_section_presets);
            case RESOURCE:
                return getResources().getStringArray(R.array.residency_resource_section_presets);
            case REFREEZE:
                return getResources().getStringArray(R.array.residency_refreeze_section_presets);
            default:
                throw new AssertionError(section);
        }
    }

    private static int sectionTitle(ResidencyPolicyEditorContract.Section section) {
        switch (section) {
            case KILL: return R.string.residency_kill_title;
            case FREEZE: return R.string.residency_freeze_title;
            case WAKE: return R.string.residency_wake_title;
            case RESOURCE: return R.string.residency_resource_title;
            case REFREEZE: return R.string.residency_refreeze_title;
            default: throw new AssertionError(section);
        }
    }

    private void updateApplyNotice() {
        if (applyNotice == null) return;
        if (app != null && app.safety().isRestricted()) {
            applyNotice.setVisibility(View.GONE);
            return;
        }
        applyNotice.setVisibility(View.VISIBLE);
        ResidencyPolicyDocument residency;
        GlobalFreezeConfig globalFreeze;
        boolean localError = ModuleApplication.hasConfigSyncError();
        try {
            residency = ModuleSettings.getResidencyPolicy(this);
            globalFreeze = ModuleSettings.getGlobalFreezeConfig(this);
        } catch (RuntimeException exception) {
            residency = ResidencyPolicyDocument.empty();
            globalFreeze = GlobalFreezeConfig.followSystem();
            localError = true;
        }
        ResidencyPolicyDocument evaluatedDoc = residency;
        if (bound && workingDraft != null && packageName != null) {
            try {
                AppResidencyPolicy draftPolicy = snapshotDraft().toPolicy(packageName, userId);
                evaluatedDoc = ResidencyRuleMutation.upsert(residency, draftPolicy);
            } catch (RuntimeException ignored) {
                evaluatedDoc = residency;
            }
        }
        int message = ResidencyApplyStatus.message(
                hookStatus,
                ModuleApplication.isServiceConnected(),
                localError,
                ModuleSettings.getConfigRevision(this),
                residency.policyRevision(),
                ModuleSettings.getLocalBoolean(this, ModuleSettings.KEY_MASTER_ENABLE),
                residency.enabled(),
                ResidencyHookRequirements.forDocument(evaluatedDoc, globalFreeze));
        applyNotice.setText(message);
        switch (ResidencyApplyStatus.tone(message)) {
            case SUCCESS:
                applyNotice.setBackgroundResource(R.drawable.bg_notice_success);
                applyNotice.setTextColor(getColor(R.color.status_success_text));
                break;
            case ERROR:
                applyNotice.setBackgroundResource(R.drawable.bg_notice_error);
                applyNotice.setTextColor(getColor(R.color.status_error_text));
                break;
            case WARNING:
                applyNotice.setBackgroundResource(R.drawable.bg_notice_warning);
                applyNotice.setTextColor(getColor(R.color.banner_warning_text));
                break;
            case INFO:
            default:
                applyNotice.setBackgroundResource(R.drawable.bg_notice_info);
                applyNotice.setTextColor(getColor(R.color.item_title));
                break;
        }
    }

    private void save() {
        if (!isFormEditable()) return;
        ResidencyPolicyDraft draft = snapshotDraft();
        if (!ResidencyPolicyFormValidator.isValid(packageName, draft)) {
            Snackbar.make(
                    findViewById(android.R.id.content),
                    R.string.residency_invalid_policy,
                    Snackbar.LENGTH_LONG).show();
            return;
        }
        viewModel.save(draft);
    }

    private ResidencyPolicyDraft snapshotDraft() {
        ResidencyPolicyDraft source = workingDraft == null ? loadedDraft : workingDraft;
        return source.withEnabled(enabledSwitch.isChecked()).normalized();
    }

    private void confirmDelete() {
        if (!existingRule || app == null) return;
        showTrackedDialog(new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.residency_delete_title, app.label()))
                .setMessage(R.string.residency_delete_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.residency_delete, (dialog, which) -> viewModel.delete())
                .create());
    }

    private void showTrackedDialog(AlertDialog dialog) {
        dismissActiveDialog();
        dialog.setOnDismissListener(d -> {
            if (activeDialog == dialog) activeDialog = null;
        });
        activeDialog = dialog;
        dialog.show();
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            if (activeDialog.isShowing()) activeDialog.dismiss();
            activeDialog = null;
        }
    }

    void setBusy(boolean busy) {
        boolean editable = app != null && !app.safety().isRestricted() && !busy;
        formEditable = editable;

        enabledSwitch.setEnabled(editable);
        enabledRow.setEnabled(editable);
        enabledRow.setClickable(editable);
        enabledRow.setFocusable(editable);

        updatePolicyEditorEnabledState();
        saveButton.setEnabled(editable);
        deleteButton.setEnabled(existingRule && !busy);
        if (!busy) progress.setVisibility(View.GONE);
    }

    private boolean isFormEditable() {
        return formEditable && content != null && content.isEnabled();
    }

    private boolean isPolicyEditorEditable() {
        return isFormEditable() && enabledSwitch.isChecked();
    }

    private void updatePolicyEditorEnabledState() {
        boolean editable = isPolicyEditorEditable();
        if (killCard != null) {
            killCard.setAlpha(editable ? 1f : 0.52f);
            setEnabledRecursively(killCard, editable);
        }
        if (freezeCard != null) {
            freezeCard.setAlpha(editable ? 1f : 0.52f);
            setEnabledRecursively(freezeCard, editable);
        }
    }

    private static void setEnabledRecursively(View view, boolean enabled) {
        view.setEnabled(enabled);
        if (!(view instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) view;
        for (int index = 0; index < group.getChildCount(); index++) {
            setEnabledRecursively(group.getChildAt(index), enabled);
        }
    }

    private boolean isNotApplicable(String hookTargetId) {
        return hookStatus != null && hookStatus.isNotApplicable(hookTargetId);
    }

    static EnumSet<WakeSource> preserveUnmanagedWakeSources(Set<WakeSource> original) {
        return ResidencyPolicyDetailActivity.preserveUnmanagedWakeSources(original);
    }

    static boolean shouldRestoreFormState(Bundle state) {
        return state != null && state.getBoolean(STATE_FORM_READY, false);
    }

    static String formatSeconds(long milliseconds) {
        return ResidencyPolicyDetailActivity.formatSeconds(milliseconds);
    }

    private static ResidencyPolicyEditorContract.Section parseSection(String sectionName) {
        if (sectionName == null) return null;
        try {
            return ResidencyPolicyEditorContract.Section.valueOf(sectionName);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
