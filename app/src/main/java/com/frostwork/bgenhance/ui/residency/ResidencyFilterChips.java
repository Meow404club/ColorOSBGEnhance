package com.frostwork.bgenhance.ui.residency;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Menu;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.graphics.ColorUtils;
import com.frostwork.bgenhance.R;
import com.frostwork.bgenhance.ui.UiUtils;
import com.google.android.material.chip.Chip;

/** Shared lightweight Material 3 FilterChip styling and popup menu helper. */
final class ResidencyFilterChips {
    interface SelectionCallback {
        void onSelected(int index);
    }

    private ResidencyFilterChips() {}

    static void styleChip(
            Chip chip,
            String label,
            boolean active) {
        Context context = chip.getContext();
        chip.setText(label);
        if (active) {
            int container = UiUtils.themeColor(
                    context,
                    com.google.android.material.R.attr.colorPrimaryContainer,
                    R.color.brand_soft);
            int onContainer = UiUtils.themeColor(
                    context,
                    com.google.android.material.R.attr.colorOnPrimaryContainer,
                    R.color.item_title);
            int safeText = UiUtils.ensureContrast(onContainer, container);
            int stroke = ColorUtils.setAlphaComponent(safeText, 0x66);
            chip.setChipBackgroundColor(ColorStateList.valueOf(container));
            chip.setChipStrokeColor(ColorStateList.valueOf(stroke));
            chip.setTextColor(safeText);
        } else {
            chip.setChipBackgroundColor(ColorStateList.valueOf(context.getColor(R.color.card_bg)));
            chip.setChipStrokeColor(ColorStateList.valueOf(context.getColor(R.color.card_stroke)));
            chip.setTextColor(context.getColor(R.color.item_title));
        }
    }

    static void showMenu(
            Chip anchor,
            String[] options,
            int selectedIndex,
            SelectionCallback callback) {
        PopupMenu menu = new PopupMenu(anchor.getContext(), anchor);
        Menu target = menu.getMenu();
        for (int index = 0; index < options.length; index++) {
            String text = index == selectedIndex ? "✓ " + options[index] : options[index];
            target.add(Menu.NONE, index, index, text);
        }
        menu.setOnMenuItemClickListener(item -> {
            callback.onSelected(item.getItemId());
            return true;
        });
        menu.show();
    }
}
