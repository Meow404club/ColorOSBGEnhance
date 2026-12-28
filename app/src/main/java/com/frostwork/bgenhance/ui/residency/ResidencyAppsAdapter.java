package com.frostwork.bgenhance.ui.residency;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;
import com.frostwork.bgenhance.R;
import com.frostwork.bgenhance.residency.model.AppResidencyPolicy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** RecyclerView adapter shared by managed applications and the application picker. */
public final class ResidencyAppsAdapter
        extends RecyclerView.Adapter<ResidencyAppsAdapter.AppViewHolder>
        implements AutoCloseable {
    public interface Listener {
        void onAppSelected(ResidencyAppItem item);
    }

    public interface LongClickListener {
        void onAppLongClicked(ResidencyAppItem item);
    }

    private final ResidencyAppIconLoader iconLoader;
    private final Listener listener;
    @Nullable private final LongClickListener longClickListener;
    private final boolean roundedGroup;
    private List<ResidencyAppItem> items = new ArrayList<>();

    public ResidencyAppsAdapter(Context context, Listener listener) {
        this(context, listener, false, null);
    }

    ResidencyAppsAdapter(Context context, Listener listener, boolean roundedGroup) {
        this(context, listener, roundedGroup, null);
    }

    ResidencyAppsAdapter(
            Context context,
            Listener listener,
            boolean roundedGroup,
            @Nullable LongClickListener longClickListener) {
        this.iconLoader = new ResidencyAppIconLoader(context);
        this.listener = Objects.requireNonNull(listener, "listener");
        this.longClickListener = longClickListener;
        this.roundedGroup = roundedGroup;
        setHasStableIds(true);
    }

    public void submitList(List<ResidencyAppItem> nextItems) {
        List<ResidencyAppItem> replacement = new ArrayList<>(nextItems);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new AppDiff(items, replacement));
        items = replacement;
        diff.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public AppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_residency_app, parent, false);
        return new AppViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AppViewHolder holder, int position) {
        holder.bind(items.get(position), position == 0, position == items.size() - 1);
    }

    @Override
    public void onViewRecycled(@NonNull AppViewHolder holder) {
        iconLoader.cancel(holder.icon);
        super.onViewRecycled(holder);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @Override
    public long getItemId(int position) {
        ResidencyAppItem item = items.get(position);
        return (((long) item.packageName().hashCode()) << 32)
                ^ (item.userId() & 0xffffffffL);
    }

    @Override
    public void close() {
        iconLoader.close();
    }

    final class AppViewHolder extends RecyclerView.ViewHolder {
        private final ImageView icon;
        private final TextView name;
        private final TextView packageName;
        private final TextView status;
        private final ImageView chevron;
        private final View divider;

        AppViewHolder(View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.residency_app_icon);
            name = itemView.findViewById(R.id.residency_app_name);
            packageName = itemView.findViewById(R.id.residency_app_package);
            status = itemView.findViewById(R.id.residency_app_status);
            chevron = itemView.findViewById(R.id.residency_app_chevron);
            divider = itemView.findViewById(R.id.residency_app_divider);
        }

        void bind(ResidencyAppItem item, boolean first, boolean last) {
            Context context = itemView.getContext();
            if (roundedGroup) {
                itemView.setBackgroundResource(groupBackground(first, last));
                itemView.setClipToOutline(true);
            } else {
                itemView.setBackgroundResource(R.color.card_bg);
                itemView.setClipToOutline(false);
            }
            name.setText(item.label());
            String subtitle = item.packageName();
            if (item.userId() != 0) {
                subtitle = item.packageName() + " · " + context.getString(
                        R.string.residency_user_id_label, item.userId());
            }
            packageName.setText(subtitle);
            iconLoader.bind(icon, item.packageName(), item.userId());
            String statusText = statusText(context, item);
            status.setText(statusText);
            applyStatusStyle(context, item);
            boolean restricted = item.safety().isRestricted();
            itemView.setAlpha(restricted ? 0.58f : 1f);
            if (chevron != null) {
                chevron.setVisibility(restricted ? View.INVISIBLE : View.VISIBLE);
            }
            divider.setVisibility(last ? View.GONE : View.VISIBLE);
            String descTarget = item.userId() != 0
                    ? item.packageName() + "，" + context.getString(
                            R.string.residency_user_id_label, item.userId())
                    : item.packageName();
            itemView.setContentDescription(context.getString(
                    R.string.residency_app_content_description,
                    item.label(), descTarget, statusText));
            itemView.setOnClickListener(view -> listener.onAppSelected(item));
            if (longClickListener != null && item.policy() != null && !restricted) {
                itemView.setLongClickable(true);
                itemView.setOnLongClickListener(view -> {
                    longClickListener.onAppLongClicked(item);
                    return true;
                });
            } else {
                itemView.setLongClickable(false);
                itemView.setOnLongClickListener(null);
            }
        }

        private void applyStatusStyle(Context context, ResidencyAppItem item) {
            if (item.safety().isRestricted()) {
                status.setBackgroundResource(R.drawable.bg_diagnostics_status_error);
                status.setTextColor(context.getColor(R.color.status_error_text));
                return;
            }
            AppResidencyPolicy policy = item.policy();
            if (policy == null || !policy.enabled()) {
                status.setBackgroundResource(R.drawable.bg_residency_badge_neutral);
                status.setTextColor(context.getColor(R.color.chip_text));
                return;
            }
            ResidencyAxisMapper.BadgeTone tone = ResidencyAxisMapper.badgeTone(policy);
            switch (tone) {
                case BALANCED:
                    status.setBackgroundResource(R.drawable.bg_mode_balanced);
                    status.setTextColor(context.getColor(R.color.mode_balanced_text));
                    break;
                case LOW_POWER:
                    status.setBackgroundResource(R.drawable.bg_mode_low_power);
                    status.setTextColor(context.getColor(R.color.mode_low_power_text));
                    break;
                case ACTIVE:
                    status.setBackgroundResource(R.drawable.bg_mode_active);
                    status.setTextColor(context.getColor(R.color.mode_active_text));
                    break;
                case WARNING:
                    status.setBackgroundResource(R.drawable.bg_diagnostics_status_warning);
                    status.setTextColor(context.getColor(R.color.banner_warning_text));
                    break;
                case CUSTOM:
                    status.setBackgroundResource(R.drawable.bg_mode_custom);
                    status.setTextColor(context.getColor(R.color.mode_custom_text));
                    break;
                case NEUTRAL:
                default:
                    status.setBackgroundResource(R.drawable.bg_residency_badge_neutral);
                    status.setTextColor(context.getColor(R.color.chip_text));
                    break;
            }
        }
    }

    private static int groupBackground(boolean first, boolean last) {
        if (first && last) return R.drawable.bg_residency_app_group_single;
        if (first) return R.drawable.bg_residency_app_group_top;
        if (last) return R.drawable.bg_residency_app_group_bottom;
        return R.drawable.bg_residency_app_group_middle;
    }

    private static String statusText(Context context, ResidencyAppItem item) {
        if (item.safety().isRestricted()) {
            return context.getString(R.string.residency_status_restricted);
        }
        AppResidencyPolicy policy = item.policy();
        if (policy == null) return context.getString(R.string.residency_status_unmanaged);
        if (!policy.enabled()) return context.getString(R.string.residency_status_disabled);
        return ResidencyAxisMapper.formatSummary(context, policy);
    }

    private static final class AppDiff extends DiffUtil.Callback {
        private final List<ResidencyAppItem> oldItems;
        private final List<ResidencyAppItem> newItems;

        AppDiff(List<ResidencyAppItem> oldItems, List<ResidencyAppItem> newItems) {
            this.oldItems = oldItems;
            this.newItems = newItems;
        }

        @Override
        public int getOldListSize() { return oldItems.size(); }

        @Override
        public int getNewListSize() { return newItems.size(); }

        @Override
        public boolean areItemsTheSame(int oldPosition, int newPosition) {
            ResidencyAppItem oldItem = oldItems.get(oldPosition);
            ResidencyAppItem newItem = newItems.get(newPosition);
            return oldItem.packageName().equals(newItem.packageName())
                    && oldItem.userId() == newItem.userId();
        }

        @Override
        public boolean areContentsTheSame(int oldPosition, int newPosition) {
            ResidencyAppItem oldItem = oldItems.get(oldPosition);
            ResidencyAppItem newItem = newItems.get(newPosition);
            return (oldPosition == 0) == (newPosition == 0)
                    && (oldPosition == oldItems.size() - 1)
                            == (newPosition == newItems.size() - 1)
                    && oldItem.label().equals(newItem.label())
                    && oldItem.userId() == newItem.userId()
                    && oldItem.uid() == newItem.uid()
                    && oldItem.installed() == newItem.installed()
                    && oldItem.systemApp() == newItem.systemApp()
                    && oldItem.launchable() == newItem.launchable()
                    && oldItem.safety().restriction() == newItem.safety().restriction()
                    && Objects.equals(oldItem.policy(), newItem.policy());
        }
    }
}
