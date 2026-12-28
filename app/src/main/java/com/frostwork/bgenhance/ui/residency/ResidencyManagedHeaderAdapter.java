package com.frostwork.bgenhance.ui.residency;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import com.frostwork.bgenhance.R;
import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.TextInputEditText;
import java.util.List;
import java.util.Objects;

/** Scrollable heading, search field, and compact FilterChip bar shown before managed rules. */
final class ResidencyManagedHeaderAdapter
        extends RecyclerView.Adapter<ResidencyManagedHeaderAdapter.HeaderViewHolder> {
    private static final Object PAYLOAD_RESULT_COUNT = new Object();
    private static final Object PAYLOAD_GLOBAL_BANNER = new Object();
    private static final Object PAYLOAD_FILTER_CHIPS = new Object();

    interface Listener {
        void onQueryChanged(String query);
        void onKillFilterChanged(int position);
        void onFreezeFilterChanged(int position);
        void onStatusFilterChanged(int position);
    }

    private final Listener listener;
    private String query;
    private int killFilterIndex;
    private int freezeFilterIndex;
    private int statusFilterIndex;
    private boolean filtersVisible;
    @Nullable private String resultCount;
    @Nullable private String globalBanner;
    private boolean globalBannerWarning;

    ResidencyManagedHeaderAdapter(
            String query,
            int killFilterIndex,
            int freezeFilterIndex,
            int statusFilterIndex,
            Listener listener) {
        this.query = query == null ? "" : query;
        this.killFilterIndex = killFilterIndex;
        this.freezeFilterIndex = freezeFilterIndex;
        this.statusFilterIndex = statusFilterIndex;
        this.listener = Objects.requireNonNull(listener, "listener");
    }

    @NonNull
    @Override
    public HeaderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new HeaderViewHolder(LayoutInflater.from(parent.getContext()).inflate(
                R.layout.item_residency_apps_header, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull HeaderViewHolder holder, int position) {
        holder.bind();
    }

    @Override
    public void onBindViewHolder(
            @NonNull HeaderViewHolder holder,
            int position,
            @NonNull List<Object> payloads) {
        if (!payloads.isEmpty() && containsOnlyPartialPayloads(payloads)) {
            for (Object payload : payloads) {
                if (payload == PAYLOAD_RESULT_COUNT) {
                    holder.bindResultCount();
                } else if (payload == PAYLOAD_GLOBAL_BANNER) {
                    holder.bindGlobalBanner();
                } else if (payload == PAYLOAD_FILTER_CHIPS) {
                    holder.bindChips();
                }
            }
            return;
        }
        onBindViewHolder(holder, position);
    }

    @Override
    public int getItemCount() {
        return 1;
    }

    String query() { return query; }
    int killFilterIndex() { return killFilterIndex; }
    int freezeFilterIndex() { return freezeFilterIndex; }
    int statusFilterIndex() { return statusFilterIndex; }

    boolean hasActiveFilters() {
        return !query.isEmpty()
                || killFilterIndex != 0
                || freezeFilterIndex != 0
                || statusFilterIndex != 0;
    }

    void setPresentation(boolean filtersVisible, @Nullable String resultCount) {
        boolean filtersChanged = this.filtersVisible != filtersVisible;
        boolean resultCountChanged = !Objects.equals(this.resultCount, resultCount);
        if (!filtersChanged && !resultCountChanged) return;

        this.filtersVisible = filtersVisible;
        this.resultCount = resultCount;
        if (filtersChanged) {
            notifyItemChanged(0);
        } else {
            notifyItemChanged(0, PAYLOAD_RESULT_COUNT);
        }
    }

    void setGlobalBanner(@Nullable String text, boolean warning) {
        if (Objects.equals(this.globalBanner, text) && this.globalBannerWarning == warning) {
            return;
        }
        this.globalBanner = text;
        this.globalBannerWarning = warning;
        notifyItemChanged(0, PAYLOAD_GLOBAL_BANNER);
    }

    private static boolean containsOnlyPartialPayloads(List<Object> payloads) {
        for (Object payload : payloads) {
            if (payload != PAYLOAD_RESULT_COUNT
                    && payload != PAYLOAD_GLOBAL_BANNER
                    && payload != PAYLOAD_FILTER_CHIPS) {
                return false;
            }
        }
        return true;
    }

    void resetFilters() {
        if (!hasActiveFilters()) return;
        query = "";
        killFilterIndex = 0;
        freezeFilterIndex = 0;
        statusFilterIndex = 0;
        notifyItemChanged(0);
        listener.onQueryChanged("");
        listener.onKillFilterChanged(0);
        listener.onFreezeFilterChanged(0);
        listener.onStatusFilterChanged(0);
    }

    final class HeaderViewHolder extends RecyclerView.ViewHolder {
        private final View filters;
        private final TextInputEditText search;
        private final Chip killChip;
        private final Chip freezeChip;
        private final Chip statusChip;
        private final Chip resetChip;
        private final TextView count;
        @Nullable private final TextView banner;
        private final String[] killOptions;
        private final String[] freezeOptions;
        private final String[] statusOptions;
        private boolean binding;

        HeaderViewHolder(View itemView) {
            super(itemView);
            filters = itemView.findViewById(R.id.residency_filters);
            search = itemView.findViewById(R.id.residency_search);
            killChip = itemView.findViewById(R.id.chip_filter_kill);
            freezeChip = itemView.findViewById(R.id.chip_filter_freeze);
            statusChip = itemView.findViewById(R.id.chip_filter_status);
            resetChip = itemView.findViewById(R.id.chip_filter_reset);
            count = itemView.findViewById(R.id.residency_result_count);
            banner = itemView.findViewById(R.id.residency_global_banner);
            killOptions = itemView.getResources().getStringArray(
                    R.array.residency_kill_filter_options);
            freezeOptions = itemView.getResources().getStringArray(
                    R.array.residency_freeze_filter_options);
            statusOptions = itemView.getResources().getStringArray(
                    R.array.residency_status_filter_options);

            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(
                        CharSequence text, int start, int count, int after) {}

                @Override public void onTextChanged(
                        CharSequence text, int start, int before, int count) {
                    if (binding) return;
                    query = text == null ? "" : text.toString();
                    bindChips();
                    listener.onQueryChanged(query);
                }

                @Override public void afterTextChanged(Editable editable) {}
            });

            killChip.setOnClickListener(view -> ResidencyFilterChips.showMenu(
                    killChip, killOptions, killFilterIndex, index -> {
                        killFilterIndex = index;
                        bindChips();
                        listener.onKillFilterChanged(index);
                    }));
            freezeChip.setOnClickListener(view -> ResidencyFilterChips.showMenu(
                    freezeChip, freezeOptions, freezeFilterIndex, index -> {
                        freezeFilterIndex = index;
                        bindChips();
                        listener.onFreezeFilterChanged(index);
                    }));
            statusChip.setOnClickListener(view -> ResidencyFilterChips.showMenu(
                    statusChip, statusOptions, statusFilterIndex, index -> {
                        statusFilterIndex = index;
                        bindChips();
                        listener.onStatusFilterChanged(index);
                    }));
            resetChip.setOnClickListener(view -> resetFilters());
        }

        void bind() {
            binding = true;
            String current = search.getText() == null ? "" : search.getText().toString();
            if (!Objects.equals(current, query)) {
                search.setText(query);
                search.setSelection(search.length());
            }
            filters.setVisibility(filtersVisible ? View.VISIBLE : View.GONE);
            bindChips();
            bindGlobalBanner();
            bindResultCount();
            binding = false;
        }

        void bindChips() {
            Context context = itemView.getContext();
            ResidencyFilterChips.styleChip(
                    killChip,
                    killFilterIndex == 0
                            ? context.getString(R.string.residency_filter_chip_kill_default)
                            : context.getString(R.string.residency_filter_chip_kill_active,
                                    killOptions[killFilterIndex]),
                    killFilterIndex != 0);
            ResidencyFilterChips.styleChip(
                    freezeChip,
                    freezeFilterIndex == 0
                            ? context.getString(R.string.residency_filter_chip_freeze_default)
                            : context.getString(R.string.residency_filter_chip_freeze_active,
                                    freezeOptions[freezeFilterIndex]),
                    freezeFilterIndex != 0);
            ResidencyFilterChips.styleChip(
                    statusChip,
                    statusFilterIndex == 0
                            ? context.getString(R.string.residency_filter_chip_status_default)
                            : context.getString(R.string.residency_filter_chip_status_active,
                                    statusOptions[statusFilterIndex]),
                    statusFilterIndex != 0);
            resetChip.setVisibility(hasActiveFilters() ? View.VISIBLE : View.GONE);
        }

        void bindResultCount() {
            count.setText(resultCount == null ? "" : resultCount);
            count.setVisibility(resultCount == null ? View.GONE : View.VISIBLE);
        }

        void bindGlobalBanner() {
            if (banner == null) return;
            if (globalBanner == null || globalBanner.isEmpty()) {
                banner.setVisibility(View.GONE);
                return;
            }
            banner.setVisibility(View.VISIBLE);
            banner.setText(globalBanner);
            banner.setBackgroundResource(globalBannerWarning
                    ? R.drawable.bg_notice_warning : R.drawable.bg_notice_info);
            banner.setTextColor(banner.getContext().getColor(globalBannerWarning
                    ? R.color.banner_warning_text : R.color.status_info_text));
        }
    }
}
