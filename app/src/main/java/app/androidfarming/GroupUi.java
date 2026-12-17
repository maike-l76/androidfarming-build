package app.androidfarming;

import android.app.Activity;
import android.app.Dialog;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Account groups (tags): the picker that puts accounts in a group, and the filter chips on the Accounts list. */
final class GroupUi {
    /** Filter value that shows every account. */
    static final String ALL = null;
    /** Filter value that shows the accounts that are in no group. */
    static final String NONE = "";

    interface Pick {
        void onPick(String filter);
    }

    private GroupUi() {
    }

    /** Bottom sheet: choose an existing group, type a new one, or take the accounts out of their group. */
    static void choose(final Activity host, final AccountStore store, final Collection<String> ids, final Runnable done) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 24.0f);
        box.setPadding(pad, Ui.dp(host, 14.0f), pad, Ui.dp(host, 20.0f));
        box.addView(Ui.text(host, ids.size() == 1 ? "Group" : "Group for " + ids.size() + " accounts", 19.0f, R.color.text, true));
        TextView note = Ui.text(host, "Groups keep your accounts sorted. You can filter the list by group.", 14.0f, R.color.muted, false);
        note.setLineSpacing(0.0f, 1.2f);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1, -2);
        noteLp.topMargin = Ui.dp(host, 6.0f);
        noteLp.bottomMargin = Ui.dp(host, 12.0f);
        box.addView(note, noteLp);

        final Dialog sheet = Ui.sheet(host, box);
        if (sheet.getWindow() != null) {
            sheet.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        List<String> groups = store.groups();
        if (!groups.isEmpty()) {
            LinearLayout existing = new LinearLayout(host);
            existing.setOrientation(LinearLayout.VERTICAL);
            for (final String name : groups) {
                TextView item = Ui.tonalButton(host, name);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.bottomMargin = Ui.dp(host, 8.0f);
                existing.addView(item, lp);
                item.setOnClickListener(v -> {
                    store.setGroup(ids, name);
                    sheet.dismiss();
                    done.run();
                });
            }
            ScrollView scroll = new ScrollView(host);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(existing);
            box.addView(scroll, new LinearLayout.LayoutParams(-1, groups.size() > 4 ? Ui.dp(host, 4 * 58.0f) : -2));
        }

        final EditText input = new EditText(host);
        input.setSingleLine(true);
        input.setHint("New group name");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setTextSize(2, 16.0f);
        input.setTextColor(Ui.color(host, R.color.text));
        input.setHintTextColor(Ui.color(host, R.color.muted));
        input.setBackground(Ui.card(host, 14.0f));
        input.setPadding(Ui.dp(host, 16.0f), 0, Ui.dp(host, 16.0f), 0);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(-1, Ui.dp(host, 48.0f));
        inputLp.topMargin = Ui.dp(host, 6.0f);
        box.addView(input, inputLp);

        TextView create = Ui.primaryButton(host, "Create and add", R.color.primary);
        LinearLayout.LayoutParams createLp = new LinearLayout.LayoutParams(-1, -2);
        createLp.topMargin = Ui.dp(host, 10.0f);
        box.addView(create, createLp);
        create.setOnClickListener(v -> {
            String name = input.getText().toString().trim();
            if (name.isEmpty()) {
                input.setError("Type a group name");
                return;
            }
            if (name.length() > 30) {
                name = name.substring(0, 30);
            }
            store.setGroup(ids, name);
            sheet.dismiss();
            done.run();
        });

        TextView remove = Ui.textButton(host, "Remove from group", R.color.muted);
        box.addView(remove, new LinearLayout.LayoutParams(-1, -2));
        remove.setOnClickListener(v -> {
            store.setGroup(ids, null);
            sheet.dismiss();
            done.run();
        });
        sheet.show();
    }

    /**
     * A row of chips: All, one per group, and "No group" when some accounts have none. Each chip shows its
     * count. Returns null when no account is in a group, so the list stays as clean as before.
     */
    static View chips(final Activity host, List<Account> accounts, final String current, final Pick pick) {
        java.util.TreeMap<String, Integer> counts = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        int none = 0;
        int total = 0;
        for (Account a : accounts) {
            if (a.isPage()) {
                continue;
            }
            total++;
            if (a.group == null) {
                none++;
            } else {
                Integer n = counts.get(a.group);
                counts.put(a.group, n == null ? 1 : n + 1);
            }
        }
        if (counts.isEmpty()) {
            return null;
        }
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(chip(host, "All  " + total, current == ALL, () -> pick.onPick(ALL)));
        for (final java.util.Map.Entry<String, Integer> entry : counts.entrySet()) {
            row.addView(chip(host, entry.getKey() + "  " + entry.getValue(), entry.getKey().equals(current), () -> pick.onPick(entry.getKey())));
        }
        if (none > 0) {
            row.addView(chip(host, "No group  " + none, NONE.equals(current), () -> pick.onPick(NONE)));
        }
        HorizontalScrollView scroll = new HorizontalScrollView(host);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(row);
        return scroll;
    }

    private static View chip(Activity host, String text, boolean on, final Runnable click) {
        TextView chip = Ui.text(host, text, 13.0f, on ? R.color.on_primary : R.color.primary_text, true);
        chip.setGravity(17);
        chip.setClickable(true);
        chip.setMinHeight(Ui.dp(host, 36.0f));
        chip.setPadding(Ui.dp(host, 14.0f), Ui.dp(host, 6.0f), Ui.dp(host, 14.0f), Ui.dp(host, 6.0f));
        chip.setBackground(Ui.ripple(host, Ui.shape(Ui.color(host, on ? R.color.primary : R.color.primary_soft), Ui.dp(host, 18.0f)), 18.0f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.dp(host, 8.0f);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(v -> click.run());
        return chip;
    }

    /** The accounts of the list that match the chosen filter (ALL keeps every account). */
    static List<Account> apply(List<Account> accounts, String filter) {
        if (filter == ALL) {
            return accounts;
        }
        List<Account> out = new ArrayList<>();
        for (Account a : accounts) {
            if (filter.equals(Servers.FILTER_SERVERS)) {
                if (!a.isPage() && Servers.isServer(a.group)) {
                    out.add(a);
                }
            } else if (filter.equals(Servers.FILTER_SAFE)) {
                if (!a.isPage() && Servers.SAFE_AREA.equals(a.group)) {
                    out.add(a);
                }
            } else if (filter.isEmpty() ? a.group == null : filter.equals(a.group)) {
                out.add(a);
            }
        }
        return out;
    }
}
