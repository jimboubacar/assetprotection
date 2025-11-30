package com.example.assetprotection.ui;

import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.assetprotection.R;
import com.example.assetprotection.model.AppInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AppListAdapter extends ListAdapter<AppInfo, AppListAdapter.VH> {

    public interface OnChanged { void onChanged(); }

    // Payload markers for partial UI updates
    private static final Object PAYLOAD_LOCK_STATE = new Object();
    private static final Object PAYLOAD_SELECTION  = new Object();

    // Keep (unfiltered) data for search
    private final List<AppInfo> original = new ArrayList<>();
    private final OnChanged onChanged;

    // Icon cache + loader
    private final android.util.LruCache<String, Drawable> iconCache =
            new android.util.LruCache<>(120);
    private final ExecutorService iconExec = Executors.newFixedThreadPool(2);

    // “Protect all” lock state
    private boolean protectAllLocked = false;

    public AppListAdapter(@NonNull OnChanged onChanged) {
        super(DIFF);
        this.onChanged = onChanged;
        setHasStableIds(true);
    }



    // Replace the full data set (resets filter base).
    public void setItems(List<AppInfo> list) {
        original.clear();
        if (list != null) original.addAll(list);
        submitList(new ArrayList<>(original));
    }

    // Filter the current list by label or package (case-insensitive).
    public void filter(String q) {
        List<AppInfo> newList = new ArrayList<>();
        if (q == null || q.trim().isEmpty()) {
            newList.addAll(original);
        } else {
            String qq = q.toLowerCase();
            for (AppInfo ai : original) {
                String lbl = ai.label == null ? "" : ai.label.toLowerCase();
                String pkg = ai.pkg == null ? "" : ai.pkg.toLowerCase();
                if (lbl.contains(qq) || pkg.contains(qq)) newList.add(ai);
            }
        }
        submitList(newList);
    }

    // Lock/unlock rows when “Protect All” is enabled.
    public void setProtectAllLocked(boolean locked) {
        if (this.protectAllLocked == locked) return;
        this.protectAllLocked = locked;
        int count = getItemCount();
        if (count > 0) notifyItemRangeChanged(0, count, PAYLOAD_LOCK_STATE);
    }

    // Current (filtered) list copy.
    public List<AppInfo> getItems() { return new ArrayList<>(getCurrentList()); }
    // Full (unfiltered) list copy.
    public List<AppInfo> getAllItems() { return new ArrayList<>(original); }



    @Override public long getItemId(int position) {
        AppInfo ai = getItem(position);
        String pkg = ai == null ? null : ai.pkg;
        return pkg != null ? pkg.hashCode() : position;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.list_item_app, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position, @NonNull List<Object> payloads) {
        if (!payloads.isEmpty()) {
            if (payloads.contains(PAYLOAD_LOCK_STATE) || payloads.contains(PAYLOAD_SELECTION)) {
                applyLockUi(h);
                AppInfo ai = getItem(position);
                if (ai != null) {
                    h.cb.setOnCheckedChangeListener(null);
                    h.cb.setChecked(ai.selected);
                    h.cb.setOnCheckedChangeListener((buttonView, isChecked) ->
                            onRowCheckedChanged(h));
                }
                return;
            }
        }
        super.onBindViewHolder(h, position, payloads);
        onBindViewHolder(h, position);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        AppInfo ai = getItem(pos);
        if (ai == null) return;

        final String pkg = ai.pkg;

        // Label
        CharSequence labelText = ai.label != null ? ai.label : pkg;
        h.label.setText(labelText);


        h.cb.setOnCheckedChangeListener(null);
        h.cb.setChecked(ai.selected);
        h.cb.setContentDescription(labelText);

        // Lock state UI
        applyLockUi(h);

        h.cb.setOnCheckedChangeListener((buttonView, isChecked) -> onRowCheckedChanged(h));

        // Row tap toggles selection unless locked
        h.itemView.setOnClickListener(v -> {
            if (protectAllLocked) return;
            h.cb.toggle(); // triggers listener above
        });


        if (ai.icon != null) {
            h.icon.setImageDrawable(ai.icon);
        } else if (pkg != null) {
            Drawable cached = iconCache.get(pkg);
            if (cached != null) {
                h.icon.setImageDrawable(cached);
            } else {
                h.icon.setImageDrawable(null);
                iconExec.execute(() -> {
                    try {
                        PackageManager pm = h.itemView.getContext().getPackageManager();
                        Drawable d = pm.getApplicationIcon(pkg);
                        iconCache.put(pkg, d);
                        h.itemView.post(() -> {
                            int adapterPos = h.getBindingAdapterPosition();
                            if (adapterPos == RecyclerView.NO_POSITION) return;
                            AppInfo current = getItem(adapterPos);
                            if (current != null && pkg.equals(current.pkg)) {
                                h.icon.setImageDrawable(d);
                            }
                        });
                    } catch (Exception ignored) {  }
                });
            }
        } else {
            h.icon.setImageDrawable(null);
        }
    }

    @Override public void onDetachedFromRecyclerView(@NonNull RecyclerView rv) {
        super.onDetachedFromRecyclerView(rv);
        iconExec.shutdownNow();
    }



    private void onRowCheckedChanged(@NonNull VH h) {
        if (protectAllLocked) return;

        int pos = h.getBindingAdapterPosition();
        if (pos == RecyclerView.NO_POSITION) return;

        // Rebuild list immutably for DiffUtil
        List<AppInfo> current = new ArrayList<>(getCurrentList());


        AppInfo updated = new AppInfo(
                // keep whatever icon we currently hold (may be null)
        );

        current.set(pos, updated);
        submitList(current, () -> notifyItemChanged(pos, PAYLOAD_SELECTION));

        if (onChanged != null) onChanged.onChanged();
    }


    private void applyLockUi(@NonNull VH viewHolder) {
        boolean isGloballyLocked = protectAllLocked;

        viewHolder.cb.setEnabled(!isGloballyLocked);
        viewHolder.itemView.setAlpha(isGloballyLocked ? 0.6f : 1f);
    }




    private static final DiffUtil.ItemCallback<AppInfo> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull AppInfo a, @NonNull AppInfo b) {
            return Objects.equals(a.pkg, b.pkg);
        }

        @Override
        public boolean areContentsTheSame(@NonNull AppInfo a, @NonNull AppInfo b) {
            // Ignore icon object to avoid unnecessary churn; compare selection + label.
            return a.selected == b.selected &&
                    Objects.equals(a.label, b.label);
        }
    };



    public static class VH extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView label;
        final CheckBox cb;
        public VH(@NonNull View v) {
            super(v);
            icon = v.findViewById(R.id.imgIcon);
            label = v.findViewById(R.id.tvLabel);
            cb = v.findViewById(R.id.cbSelected);
        }
    }
}
