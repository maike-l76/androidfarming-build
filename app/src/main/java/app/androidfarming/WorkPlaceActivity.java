package app.androidfarming;

import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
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

/**
 * Work Places. Tapping one opens its target links straight away, where a new link can be added at once.
 * Long-press opens the few extra actions (rename, delete).
 */
public class WorkPlaceActivity extends BaseActivity {
    private LinearLayout list;
    private TextView subtitleView;

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        setContentView(buildUi());
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onResume() {
        super.onResume();
        refresh();
    }

    private View buildUi() {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Ui.color(this, R.color.bg));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(1);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(0);
        header.setGravity(16);
        header.setPadding(Ui.dp(this, 8.0f), Ui.dp(this, 10.0f), Ui.dp(this, 16.0f), Ui.dp(this, 6.0f));
        ImageButton back = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                finish();
            }
        });
        header.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(1);
        titles.setPadding(Ui.dp(this, 4.0f), 0, 0, 0);
        titles.addView(Ui.text(this, "Work Place", 22.0f, R.color.text, true));
        this.subtitleView = Ui.text(this, "", 13.0f, R.color.muted, false);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-2, -2);
        subParams.topMargin = Ui.dp(this, 2.0f);
        titles.addView(this.subtitleView, subParams);
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1.0f));
        column.addView(header, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(2);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(1);
        body.setPadding(Ui.sidePad(this, 16.0f), Ui.dp(this, 8.0f), Ui.sidePad(this, 16.0f), Ui.dp(this, 88.0f));
        this.list = new LinearLayout(this);
        this.list.setOrientation(1);
        body.addView(this.list, new LinearLayout.LayoutParams(-1, -2));
        scroll.addView(body, new FrameLayout.LayoutParams(-1, -2));
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        frame.addView(column, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout bottom = new FrameLayout(this);
        bottom.setBackgroundColor(Ui.color(this, R.color.bg));
        bottom.setPadding(Ui.sidePad(this, 16.0f), Ui.dp(this, 8.0f), Ui.sidePad(this, 16.0f), Ui.dp(this, 12.0f));
        TextView add = Ui.primaryButton(this, "+  " + getString(R.string.wp_add), R.color.primary);
        add.setTextSize(16.0f);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showNameDialog(null);
            }
        });
        Ui.pressFeedback(add);
        bottom.addView(add, new FrameLayout.LayoutParams(-1, Ui.dp(this, 48.0f)));
        frame.addView(bottom, new FrameLayout.LayoutParams(-1, -2, 80));
        return frame;
    }

    private void refresh() {
        this.list.removeAllViews();
        List<SavedLink> links = LinkStore.get(this).all();
        List<WorkPlaceStore.WorkPlace> places = WorkPlaceStore.all(this);
        this.subtitleView.setText(places.size() + (places.size() == 1 ? " Work Place" : " Work Places"));
        int index = 0;
        for (final WorkPlaceStore.WorkPlace place : places) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = Ui.dp(this, 10.0f);
            View card = card(place, LinkStore.countIn(links, place.id));
            // Cards glide in one after another; only the first few are animated to keep long lists light.
            Ui.enter(card, index);
            this.list.addView(card, params);
            index++;
        }
    }

    private View card(final WorkPlaceStore.WorkPlace place, int count) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(0);
        row.setGravity(16);
        row.setClickable(true);
        row.setBackground(Ui.ripple(this, Ui.card(this, 14.0f), 14.0f));
        row.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 14.0f), Ui.dp(this, 12.0f), Ui.dp(this, 14.0f));

        // Initial badge: a calm soft-blue tile with the first letter of the name.
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 12.0f)));
        TextView initial = Ui.text(this, initialOf(place.name), 18.0f, R.color.primary_text, true);
        initial.setGravity(17);
        badge.addView(initial, new FrameLayout.LayoutParams(-1, -1, 17));
        row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 44.0f), Ui.dp(this, 44.0f)));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(1);
        text.setPadding(Ui.dp(this, 12.0f), 0, Ui.dp(this, 8.0f), 0);
        TextView name = Ui.text(this, place.name, 17.0f, R.color.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(name);
        String detail = count + " target link" + (count == 1 ? "" : "s");
        if (place.created > 0) {
            detail += "  ·  created " + java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(new java.util.Date(place.created));
        }
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-2, -2);
        subParams.topMargin = Ui.dp(this, 3.0f);
        text.addView(Ui.text(this, detail, 13.0f, R.color.muted, false), subParams);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));

        row.addView(Ui.icon(this, R.drawable.ic_forward, 18, R.color.muted), new LinearLayout.LayoutParams(Ui.dp(this, 18.0f), Ui.dp(this, 18.0f)));

        // Tap: straight into this Work Place's links (add a link right away).
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openTargetLinks(place);
            }
        });
        // Long-press: rename or delete.
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                showOptions(place);
                return true;
            }
        });
        return row;
    }

    private static String initialOf(String name) {
        String trimmed = name == null ? "" : name.trim();
        return trimmed.isEmpty() ? "W" : trimmed.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
    }

    /** Long-press actions of one Work Place: rename and delete only. */
    private void showOptions(final WorkPlaceStore.WorkPlace place) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(1);
        box.setPadding(Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 16.0f));
        box.addView(Ui.text(this, place.name, 19.0f, R.color.text, true));
        final Dialog[] holder = new Dialog[1];
        box.addView(option(getString(R.string.wp_run_each), getString(R.string.wp_run_each_desc), new Runnable() {
            @Override
            public void run() {
                holder[0].dismiss();
                runEachLinkInOwnWindow(place);
            }
        }));
        box.addView(Ui.divider(this));
        box.addView(option("Rename", "Change the name of this Work Place", new Runnable() {
            @Override
            public void run() {
                holder[0].dismiss();
                showNameDialog(place);
            }
        }));
        box.addView(Ui.divider(this));
        box.addView(option("Delete", "Remove this Work Place and its target links", new Runnable() {
            @Override
            public void run() {
                holder[0].dismiss();
                confirmDelete(place);
            }
        }));
        holder[0] = Ui.sheet(this, box);
        holder[0].show();
    }

    private View option(String title, String description, final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(1);
        row.setClickable(true);
        row.setBackground(Ui.ripple(this, null, 12.0f));
        row.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 12.0f), Ui.dp(this, 12.0f), Ui.dp(this, 12.0f));
        row.addView(Ui.text(this, title, 16.0f, R.color.text, true));
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(-2, -2);
        descParams.topMargin = Ui.dp(this, 2.0f);
        row.addView(Ui.text(this, description, 13.0f, R.color.muted, false), descParams);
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
        final List<SavedLink> links = LinkStore.inPlace(LinkStore.get(this).all(), place.id);
        if (links.isEmpty()) {
            say("Add a target link to this Work Place first");
            return;
        }
        List<Account> pages = new java.util.ArrayList<>();
        for (Account account : AccountStore.get(this).all()) {
            if (account.plat() == Platform.FACEBOOK && account.isPage() && account.signedIn()) {
                pages.add(account);
            }
        }
        if (pages.isEmpty()) {
            say("No signed-in pages to open");
            return;
        }
        // A page that already opened a link is never sent to that link again (even after a restore).
        List<java.util.Set<String>> usedPerLink = new java.util.ArrayList<>();
        for (SavedLink link : links) {
            usedPerLink.add(LinkHistory.usedAccountIds(this, link.id));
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
            started += Popups.startRun(this, link.id, link.display(), link.url, null, groups.get(j))[0];
        }
        if (started == 0) {
            say(skipped > 0 ? "Every signed-in page already opened these links" : "Sign in to the pages first");
        } else {
            String note = skipped > 0 ? " (" + skipped + " skipped, already opened)" : "";
            say(started + " pages queued" + note + ", " + Popups.maxFloats(this) + " windows at a time");
        }
    }

    private void openTargetLinks(WorkPlaceStore.WorkPlace place) {
        WorkPlaceStore.setCurrent(this, place.id);
        Intent intent = new Intent(this, LinksActivity.class);
        intent.putExtra(LinksActivity.EXTRA_PLACE, place.id);
        startActivity(intent);
    }

    /** Name dialog: a new Work Place when place is null, otherwise a rename. */
    private void showNameDialog(final WorkPlaceStore.WorkPlace place) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(1);
        box.setPadding(Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 16.0f));
        box.addView(Ui.text(this, place == null ? "New Work Place" : "Rename Work Place", 19.0f, R.color.text, true));
        final EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint("Work Place name");
        field.setHintTextColor(Ui.color(this, R.color.muted));
        field.setTextColor(Ui.color(this, R.color.text));
        if (place != null) {
            field.setText(place.name);
        }
        LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(-1, -2);
        fieldParams.topMargin = Ui.dp(this, 16.0f);
        box.addView(field, fieldParams);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(0);
        buttons.setGravity(Gravity.END);
        final TextView cancel = Ui.textButton(this, "Cancel", R.color.muted);
        final TextView save = Ui.primaryButton(this, "Save", R.color.primary);
        buttons.addView(cancel);
        buttons.addView(save);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(-1, -2);
        buttonsParams.topMargin = Ui.dp(this, 14.0f);
        box.addView(buttons, buttonsParams);
        final Dialog modal = Ui.modal(this, box);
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
                    say("Enter a name");
                    return;
                }
                boolean ok;
                if (place == null) {
                    ok = WorkPlaceStore.add(WorkPlaceActivity.this, name) != null;
                    if (!ok) {
                        say("You can have up to " + WorkPlaceStore.MAX + " Work Places");
                        return;
                    }
                } else {
                    ok = WorkPlaceStore.rename(WorkPlaceActivity.this, place.id, name);
                    if (!ok) {
                        say("Could not save. Try again");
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
            say("The first Work Place cannot be deleted");
            return;
        }
        final int count = LinkStore.countIn(LinkStore.get(this).all(), place.id);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(1);
        box.setPadding(Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 16.0f));
        box.addView(Ui.text(this, "Delete “" + place.name + "”?", 19.0f, R.color.text, true));
        LinearLayout.LayoutParams msgParams = new LinearLayout.LayoutParams(-1, -2);
        msgParams.topMargin = Ui.dp(this, 8.0f);
        box.addView(Ui.text(this, count == 0
                ? "This Work Place has no links."
                : "Its " + count + " target link" + (count == 1 ? "" : "s") + " will be deleted too.", 14.0f, R.color.muted, false), msgParams);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(0);
        buttons.setGravity(Gravity.END);
        final TextView cancel = Ui.textButton(this, "Cancel", R.color.muted);
        final TextView delete = Ui.primaryButton(this, "Delete", R.color.danger);
        buttons.addView(cancel);
        buttons.addView(delete);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(-1, -2);
        buttonsParams.topMargin = Ui.dp(this, 14.0f);
        box.addView(buttons, buttonsParams);
        final Dialog modal = Ui.modal(this, box);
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
                    LinkStore.get(WorkPlaceActivity.this).removeIn(place.id);
                }
                modal.dismiss();
                if (WorkPlaceStore.remove(WorkPlaceActivity.this, place.id)) {
                    refresh();
                } else {
                    say("Could not delete. Try again");
                }
            }
        });
        modal.show();
    }

    private void say(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
