package app.androidfarming;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

/** Work Places, shown inside the main screen as the "Work Place" tab (no separate window). */
public class WorkPlaceView extends FrameLayout {
    private LinearLayout list;

    public WorkPlaceView(Context context) {
        super(context);
        setBackgroundColor(Ui.color(context, R.color.bg));
        buildUi();
    }

    private void buildUi() {
        FrameLayout frame = new FrameLayout(getContext());
        frame.setBackgroundColor(Ui.color(getContext(), R.color.bg));
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(1);


        ScrollView scroll = new ScrollView(getContext());
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(2);
        LinearLayout body = new LinearLayout(getContext());
        body.setOrientation(1);
        body.setPadding(Ui.sidePad(getContext(), 16.0f), Ui.dp(getContext(), 8.0f), Ui.sidePad(getContext(), 16.0f), Ui.dp(getContext(), 88.0f));
        body.addView(Ui.sectionTitle(getContext(), getContext().getString(R.string.ui_your_work_places)));
        this.list = new LinearLayout(getContext());
        this.list.setOrientation(1);
        body.addView(this.list, new LinearLayout.LayoutParams(-1, -2));
        scroll.addView(body, new FrameLayout.LayoutParams(-1, -2));
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        frame.addView(column, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout bottom = new FrameLayout(getContext());
        bottom.setBackgroundColor(Ui.color(getContext(), R.color.bg));
        bottom.setPadding(Ui.sidePad(getContext(), 16.0f), Ui.dp(getContext(), 8.0f), Ui.sidePad(getContext(), 16.0f), Ui.dp(getContext(), 12.0f));
        TextView add = Ui.primaryButton(getContext(), "+  Add Work Place", R.color.primary);
        add.setTextSize(16.0f);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showNameDialog(null);
            }
        });
        bottom.addView(add, new FrameLayout.LayoutParams(-1, Ui.dp(getContext(), 44.0f)));
        frame.addView(bottom, new FrameLayout.LayoutParams(-1, -2, 80));
        addView(frame, new FrameLayout.LayoutParams(-1, -1));
    }

    public void refresh() {
        this.list.removeAllViews();
        List<SavedLink> links = LinkStore.get(getContext()).all();
        int index = 0;
        for (final WorkPlaceStore.WorkPlace place : WorkPlaceStore.all(getContext())) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = Ui.dp(getContext(), 10.0f);
            View card = card(place, LinkStore.countIn(links, place.id));
            // Cards glide in one after another; only the first few are animated to keep long lists light.
            Ui.enter(card, index);
            this.list.addView(card, params);
            index++;
        }
    }

    private View card(final WorkPlaceStore.WorkPlace place, int count) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(0);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setBackground(Ui.ripple(getContext(), Ui.card(getContext(), Ui.RADIUS_CARD), Ui.RADIUS_CARD));
        row.setPadding(Ui.dp(getContext(), 14.0f), Ui.dp(getContext(), 14.0f), Ui.dp(getContext(), 12.0f), Ui.dp(getContext(), 14.0f));

        FrameLayout badge = new FrameLayout(getContext());
        badge.setBackground(Ui.shape(Ui.color(getContext(), R.color.primary_soft), Ui.dp(getContext(), 12.0f)));
        badge.addView(Ui.icon(getContext(), R.drawable.ic_place, 22, R.color.primary_text),
                new FrameLayout.LayoutParams(Ui.dp(getContext(), 22.0f), Ui.dp(getContext(), 22.0f), Gravity.CENTER));
        row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(getContext(), 44.0f), Ui.dp(getContext(), 44.0f)));

        LinearLayout text = new LinearLayout(getContext());
        text.setOrientation(1);
        TextView name = Ui.text(getContext(), place.name, Ui.TEXT_LARGE, R.color.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(name);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-2, -2);
        subParams.topMargin = Ui.dp(getContext(), 3.0f);
        String detail = count + " target link" + (count == 1 ? "" : "s");
        if (place.created > 0) {
            detail += "  ·  created " + java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(new java.util.Date(place.created));
        }
        text.addView(Ui.text(getContext(), detail, Ui.TEXT_SMALL, R.color.muted, false), subParams);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        textParams.leftMargin = Ui.dp(getContext(), 12.0f);
        row.addView(text, textParams);

        row.addView(Ui.icon(getContext(), R.drawable.ic_forward, 20, R.color.muted), new LinearLayout.LayoutParams(Ui.dp(getContext(), 20.0f), Ui.dp(getContext(), 20.0f)));
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showOptions(place);
            }
        });
        return row;
    }

    /** Options of one Work Place: its Target Link list, rename and delete. */
    private void showOptions(final WorkPlaceStore.WorkPlace place) {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(1);
        box.setPadding(Ui.dp(getContext(), 20.0f), Ui.dp(getContext(), 20.0f), Ui.dp(getContext(), 20.0f), Ui.dp(getContext(), 16.0f));
        box.addView(Ui.text(getContext(), place.name, Ui.TEXT_HEADLINE, R.color.text, true));
        final Dialog[] holder = new Dialog[1];
        box.addView(option(getContext().getString(R.string.ui_target_link), getContext().getString(R.string.ui_opt_links), new Runnable() {
            @Override
            public void run() {
                holder[0].dismiss();
                openTargetLinks(place);
            }
        }));
        box.addView(Ui.divider(getContext()));
        box.addView(option(getContext().getString(R.string.ui_rename), getContext().getString(R.string.ui_opt_rename), new Runnable() {
            @Override
            public void run() {
                holder[0].dismiss();
                showNameDialog(place);
            }
        }));
        box.addView(Ui.divider(getContext()));
        box.addView(option(getContext().getString(R.string.ui_delete), getContext().getString(R.string.ui_opt_delete), new Runnable() {
            @Override
            public void run() {
                holder[0].dismiss();
                confirmDelete(place);
            }
        }));
        holder[0] = Ui.sheet(getContext(), box);
        holder[0].show();
    }

    private View option(String title, String description, final Runnable action) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(1);
        row.setClickable(true);
        row.setBackground(Ui.ripple(getContext(), null, 12.0f));
        row.setPadding(Ui.dp(getContext(), 12.0f), Ui.dp(getContext(), 12.0f), Ui.dp(getContext(), 12.0f), Ui.dp(getContext(), 12.0f));
        row.addView(Ui.text(getContext(), title, Ui.TEXT_LARGE, R.color.text, true));
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(-2, -2);
        descParams.topMargin = Ui.dp(getContext(), 2.0f);
        row.addView(Ui.text(getContext(), description, Ui.TEXT_SMALL, R.color.muted, false), descParams);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                action.run();
            }
        });
        return row;
    }

    /**
     * Spreads the signed-in pages over this Work Place's links (page 1 gets link 1, page 2 link 2, ...
     * then back to link 1). Each link runs as its own queue, so every floating window shows its own link.
     */
    private void runEachLinkInOwnWindow(WorkPlaceStore.WorkPlace place) {
        final List<SavedLink> links = LinkStore.inPlace(LinkStore.get(getContext()).all(), place.id);
        if (links.isEmpty()) {
            say(getContext().getString(R.string.ui_need_link));
            return;
        }
        List<Account> pages = new java.util.ArrayList<>();
        for (Account account : AccountStore.get(getContext()).all()) {
            if (account.plat() == Platform.FACEBOOK && account.isPage() && account.signedIn()) {
                pages.add(account);
            }
        }
        if (pages.isEmpty()) {
            say(getContext().getString(R.string.ui_no_pages));
            return;
        }
        // A page that already opened a link is never sent to that link again (even after a restore).
        List<java.util.Set<String>> usedPerLink = new java.util.ArrayList<>();
        for (SavedLink link : links) {
            usedPerLink.add(LinkHistory.usedAccountIds(getContext(), link.id));
        }
        List<List<Account>> groups = new java.util.ArrayList<>();
        for (int j = 0; j < links.size(); j++) {
            groups.add(new java.util.ArrayList<Account>());
        }
        int skipped = 0;
        int next = 0;
        for (Account page : pages) {
            boolean placed = false;
            for (int k = 0; k < links.size() && !placed; k++) {
                int j = (next + k) % links.size();
                if (!usedPerLink.get(j).contains(page.id)) {
                    groups.get(j).add(page);
                    next = j + 1;
                    placed = true;
                }
            }
            if (!placed) {
                skipped++;
            }
        }
        int started = 0;
        for (int j = 0; j < links.size(); j++) {
            if (groups.get(j).isEmpty()) {
                continue;
            }
            SavedLink link = links.get(j);
            started += Popups.startRun(getContext(), link.id, link.display(), link.url, null, groups.get(j))[0];
        }
        if (started == 0) {
            say(skipped > 0 ? "Every signed-in page already opened these links" : getContext().getString(R.string.ui_sign_in_first));
        } else {
            String note = skipped > 0 ? " (" + skipped + " skipped, already opened)" : "";
            say(started + " pages queued" + note + ", " + Popups.maxFloats(getContext()) + " windows at a time");
        }
    }

    private void openTargetLinks(WorkPlaceStore.WorkPlace place) {
        WorkPlaceStore.setCurrent(getContext(), place.id);
        Intent intent = new Intent(getContext(), LinksActivity.class);
        intent.putExtra(LinksActivity.EXTRA_PLACE, place.id);
        getContext().startActivity(intent);
    }

    /** Name dialog: a new Work Place when place is null, otherwise a rename. */
    private void showNameDialog(final WorkPlaceStore.WorkPlace place) {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(1);
        box.setPadding(Ui.dp(getContext(), 20.0f), Ui.dp(getContext(), 20.0f), Ui.dp(getContext(), 20.0f), Ui.dp(getContext(), 16.0f));
        box.addView(Ui.text(getContext(), place == null ? getContext().getString(R.string.ui_new_wp) : getContext().getString(R.string.ui_rename_wp), Ui.TEXT_HEADLINE, R.color.text, true));
        final EditText field = new EditText(getContext());
        field.setSingleLine(true);
        field.setHint(getContext().getString(R.string.ui_wp_name_hint));
        field.setHintTextColor(Ui.color(getContext(), R.color.muted));
        field.setTextColor(Ui.color(getContext(), R.color.text));
        if (place != null) {
            field.setText(place.name);
        }
        LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(-1, -2);
        fieldParams.topMargin = Ui.dp(getContext(), 16.0f);
        box.addView(field, fieldParams);
        LinearLayout buttons = new LinearLayout(getContext());
        buttons.setOrientation(0);
        buttons.setGravity(Gravity.END);
        final TextView cancel = Ui.textButton(getContext(), getContext().getString(R.string.ui_cancel), R.color.muted);
        final TextView save = Ui.primaryButton(getContext(), getContext().getString(R.string.ui_save), R.color.primary);
        buttons.addView(cancel);
        buttons.addView(save);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(-1, -2);
        buttonsParams.topMargin = Ui.dp(getContext(), 14.0f);
        box.addView(buttons, buttonsParams);
        final Dialog modal = Ui.modal(getContext(), box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                modal.dismiss();
            }
        });
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String name = field.getText().toString().trim();
                if (name.length() == 0) {
                    say(getContext().getString(R.string.ui_enter_name));
                    return;
                }
                boolean ok;
                if (place == null) {
                    ok = WorkPlaceStore.add(WorkPlaceView.this.getContext(), name) != null;
                    if (!ok) {
                        say(getContext().getString(R.string.ui_wp_limit, WorkPlaceStore.MAX));
                        return;
                    }
                } else {
                    ok = WorkPlaceStore.rename(WorkPlaceView.this.getContext(), place.id, name);
                    if (!ok) {
                        say(getContext().getString(R.string.ui_save_failed));
                        return;
                    }
                }
                modal.dismiss();
                refresh();
            }
        });
        modal.show();
        field.requestFocus();
    }

    private void confirmDelete(final WorkPlaceStore.WorkPlace place) {
        if (WorkPlaceStore.DEFAULT_ID.equals(place.id)) {
            say(getContext().getString(R.string.ui_first_locked));
            return;
        }
        final int count = LinkStore.countIn(LinkStore.get(getContext()).all(), place.id);
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(1);
        box.setPadding(Ui.dp(getContext(), 20.0f), Ui.dp(getContext(), 20.0f), Ui.dp(getContext(), 20.0f), Ui.dp(getContext(), 16.0f));
        box.addView(Ui.text(getContext(), getContext().getString(R.string.ui_delete_title, place.name), Ui.TEXT_HEADLINE, R.color.text, true));
        LinearLayout.LayoutParams msgParams = new LinearLayout.LayoutParams(-1, -2);
        msgParams.topMargin = Ui.dp(getContext(), 8.0f);
        box.addView(Ui.text(getContext(), count == 0
                ? getContext().getString(R.string.ui_delete_nolinks)
                : getContext().getString(R.string.ui_delete_links, count), 14.0f, R.color.muted, false), msgParams);
        LinearLayout buttons = new LinearLayout(getContext());
        buttons.setOrientation(0);
        buttons.setGravity(Gravity.END);
        final TextView cancel = Ui.textButton(getContext(), getContext().getString(R.string.ui_cancel), R.color.muted);
        final TextView delete = Ui.primaryButton(getContext(), getContext().getString(R.string.ui_delete), R.color.danger);
        buttons.addView(cancel);
        buttons.addView(delete);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(-1, -2);
        buttonsParams.topMargin = Ui.dp(getContext(), 14.0f);
        box.addView(buttons, buttonsParams);
        final Dialog modal = Ui.modal(getContext(), box);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                modal.dismiss();
            }
        });
        delete.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (count > 0) {
                    LinkStore.get(WorkPlaceView.this.getContext()).removeIn(place.id);
                }
                modal.dismiss();
                if (WorkPlaceStore.remove(WorkPlaceView.this.getContext(), place.id)) {
                    refresh();
                } else {
                    say(getContext().getString(R.string.ui_delete_failed));
                }
            }
        });
        modal.show();
    }

    private void say(String text) {
        Toast.makeText(getContext(), text, Toast.LENGTH_SHORT).show();
    }
}
