package app.androidfarming;

import android.app.Dialog;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Dialogs drawn with the app's own card (Ui.modal), so their colours follow the app's tokens.
 * System AlertDialogs are not used: they ignore the app's colours.
 */
public final class Prompt {
    private Prompt() {
    }

    /** A title, an optional message and one button per action. The last button is the filled one. */
    public static Dialog actions(Context c, String title, String message, String[] labels, Runnable[] runs) {
        LinearLayout box = card(c);
        box.addView(Ui.text(c, title, 19.0f, R.color.text, true));
        if (message != null && !message.isEmpty()) {
            box.addView(Ui.text(c, message, 14.0f, R.color.muted, false), margin(c, 10));
        }
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < labels.length; i++) {
            TextView b = i == labels.length - 1
                    ? Ui.primaryButton(c, labels[i], R.color.primary)
                    : Ui.tonalButton(c, labels[i]);
            final Runnable run = runs == null || i >= runs.length ? null : runs[i];
            b.setOnClickListener(v -> {
                holder[0].dismiss();
                if (run != null) {
                    run.run();
                }
            });
            box.addView(b, margin(c, 10));
        }
        holder[0] = Ui.modal(c, box);
        return holder[0];
    }

    /** Cancel and a filled confirm button. */
    public static Dialog confirm(Context c, String title, String message, String yes, Runnable onYes) {
        return actions(c, title, message, new String[]{"Cancel", yes}, new Runnable[]{null, onYes});
    }

    /** A list of choices; the chosen index is passed to onPick. */
    public static Dialog choose(Context c, String title, String[] labels, final Pick onPick) {
        LinearLayout box = card(c);
        box.addView(Ui.text(c, title, 19.0f, R.color.text, true));
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView b = Ui.tonalButton(c, labels[i]);
            b.setOnClickListener(v -> {
                holder[0].dismiss();
                onPick.on(index);
            });
            box.addView(b, margin(c, 10));
        }
        holder[0] = Ui.modal(c, box);
        return holder[0];
    }

    /** A form: custom content (for example an EditText), then Cancel and a filled confirm button. */
    public static Dialog form(Context c, String title, View content, String yes, Runnable onYes) {
        LinearLayout box = card(c);
        box.addView(Ui.text(c, title, 19.0f, R.color.text, true));
        box.addView(content, margin(c, 12));
        final Dialog[] holder = new Dialog[1];
        TextView cancel = Ui.tonalButton(c, "Cancel");
        cancel.setOnClickListener(v -> holder[0].dismiss());
        TextView ok = Ui.primaryButton(c, yes, R.color.primary);
        ok.setOnClickListener(v -> {
            holder[0].dismiss();
            onYes.run();
        });
        box.addView(cancel, margin(c, 16));
        box.addView(ok, margin(c, 10));
        holder[0] = Ui.modalScroll(c, box);
        return holder[0];
    }

    public interface Pick {
        void on(int index);
    }

    private static LinearLayout card(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(c, 22.0f);
        box.setPadding(pad, pad, pad, pad);
        return box;
    }

    private static LinearLayout.LayoutParams margin(Context c, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(c, topDp);
        return lp;
    }
}
