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

/** Work Places. Each one keeps its own Target Link list. */
public class WorkPlaceActivity extends BaseActivity {
    private LinearLayout list;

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
        header.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 20.0f), 0);
        ImageButton back = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                finish();
            }
        });
        header.addView(back);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        titleParams.leftMargin = Ui.dp(this, 8.0f);
        header.addView(Ui.text(this, "Work Place", 20.0f, R.color.text, true), titleParams);
        column.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56.0f)));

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
        TextView add = Ui.primaryButton(this, "+  Add Work Place", R.color.primary);
        add.setTextSize(16.0f);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showNameDialog(null);
            }
        });
        bottom.addView(add, new FrameLayout.LayoutParams(-1, Ui.dp(this, 44.0f)));
        frame.addView(bottom, new FrameLayout.LayoutParams(-1, -2, 80));
        return frame;
    }

    private void refresh() {
        this.list.removeAllViews();
        List<SavedLink> links = LinkStore.get(this).all();
        for (final WorkPlaceStore.WorkPlace place : WorkPlaceStore.all(this)) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = Ui.dp(this, 10.0f);
            this.list.addView(card(place, LinkStore.countIn(links, place.id)), params);
        }
    }

    private View card(final WorkPlaceStore.WorkPlace place, int count) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(1);
        row.setClickable(true);
        row.setBackground(Ui.ripple(this, Ui.card(this, 14.0f), 14.0f));
        row.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 14.0f), Ui.dp(this, 16.0f), Ui.dp(this, 14.0f));
        row.addView(Ui.text(this, place.name, 17.0f, R.color.text, true));
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-2, -2);
        subParams.topMargin = Ui.dp(this, 3.0f);
        row.addView(Ui.text(this, count + " target link" + (count == 1 ? "" : "s"), 13.0f, R.color.muted, false), subParams);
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
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(1);
        box.setPadding(Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 20.0f), Ui.dp(this, 16.0f));
        box.addView(Ui.text(this, place.name, 19.0f, R.color.text, true));
        final Dialog[] holder = new Dialog[1];
        box.addView(option("Target Link", "Save and manage the links of this Work Place", new Runnable() {
            @Override
            public void run() {
                holder[0].dismiss();
                openTargetLinks(place);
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
        box.addView(option("Delete", "Remove this Work Place. Its links must be removed first", new Runnable() {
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

    private void confirmDelete(WorkPlaceStore.WorkPlace place) {
        if (WorkPlaceStore.DEFAULT_ID.equals(place.id)) {
            say("The first Work Place cannot be deleted");
            return;
        }
        int count = LinkStore.countIn(LinkStore.get(this).all(), place.id);
        if (count > 0) {
            say("Remove its " + count + " target link(s) first");
            return;
        }
        if (WorkPlaceStore.remove(this, place.id)) {
            refresh();
        } else {
            say("Could not delete. Try again");
        }
    }

    private void say(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
