package app.androidfarming;

import android.app.Activity;
import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shared layout pieces for the bot's admin screens. */
final class BotUi {
    private BotUi() {
    }

    /** Top bar with a back arrow that closes the screen. */
    static LinearLayout topBar(final Activity a, String title) {
        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(a, 10.0f), 0, Ui.dp(a, 10.0f), 0);
        ImageButton back = Ui.iconButton(a, R.drawable.ic_back, R.string.back, R.color.text);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                a.finish();
            }
        });
        top.addView(back);
        top.addView(Ui.text(a, title, 20.0f, R.color.text, true));
        return top;
    }

    /** A root column with the top bar and a scrolling body. Returns the body to fill. */
    static LinearLayout screen(Activity a, String title, LinearLayout[] bodyOut) {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(a, R.color.bg));
        root.addView(topBar(a, title), new LinearLayout.LayoutParams(-1, Ui.dp(a, 56.0f)));
        ScrollView scroll = new ScrollView(a);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, 16.0f);
        body.setPadding(pad, 0, pad, Ui.dp(a, 32.0f));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        bodyOut[0] = body;
        return root;
    }

    static LinearLayout.LayoutParams matchWrap(Context c, float topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(c, topDp);
        return lp;
    }

    static EditText field(Context c, String hint, String value, int inputType) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        e.setInputType(inputType);
        e.setTextColor(Ui.color(c, R.color.text));
        e.setHintTextColor(Ui.color(c, R.color.muted));
        e.setBackground(Ui.shape(Ui.color(c, R.color.chip), Ui.dp(c, 10.0f)));
        int p = Ui.dp(c, 12.0f);
        e.setPadding(p, p, p, p);
        return e;
    }

    static final int NUMBER = InputType.TYPE_CLASS_NUMBER;
    static final int DECIMAL = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
    static final int TEXT = InputType.TYPE_CLASS_TEXT;

    /** A rounded card that holds a list row or a stat. */
    static LinearLayout card(Context c) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(c, Ui.RADIUS_CARD));
        int p = Ui.dp(c, 14.0f);
        card.setPadding(p, p, p, p);
        return card;
    }

    static TextView muted(Context c, String text) {
        return Ui.text(c, text, 13.0f, R.color.muted, false);
    }
}
