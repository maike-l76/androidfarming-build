package app.androidfarming;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/* loaded from: classes.dex */
public final class CardUi {
    private CardUi() {
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static TextView label(Context context, CharSequence charSequence, float f, int i, boolean z) {
        TextView text = Ui.text(context, charSequence, f, i, true);
        text.setTypeface(Typeface.create("sans-serif-medium", z ? 1 : 0));
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        return text;
    }

    /** Adds a small line under the card's text column (used for "Last login"). The card is built by build(). */
    public static void addFooter(Context context, LinearLayout card, String text) {
        addFooter(context, card, text, R.color.muted);
    }

    public static void addFooter(Context context, LinearLayout card, String text, int colorRes) {
        if (card.getChildCount() < 2 || !(card.getChildAt(1) instanceof LinearLayout)) {
            return;
        }
        LinearLayout column = (LinearLayout) card.getChildAt(1);
        Object tag = column.getTag();
        if (!(tag instanceof Boolean) || !((Boolean) tag).booleanValue()) {
            View divider = new View(context);
            divider.setBackgroundColor(context.getResources().getColor(R.color.outline, context.getTheme()));
            LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(context, 1.0f)));
            dividerLp.topMargin = Ui.dp(context, 8.0f);
            column.addView(divider, dividerLp);
            column.setTag(Boolean.TRUE);
        }
        TextView footer = Ui.text(context, text, Ui.TEXT_CAPTION, colorRes, false);
        footer.setLineSpacing(0.0f, 1.25f);
        footer.setMaxLines(2);
        footer.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = Ui.dp(context, 6.0f);
        column.addView(footer, params);
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static View check(Context context, boolean z) {
        FrameLayout frameLayout = new FrameLayout(context);
        FrameLayout frameLayout2 = new FrameLayout(context);
        int color = Ui.color(context, R.color.primary);
        GradientDrawable shape = Ui.shape(z ? color : 0, Ui.dp(context, 16.0f));
        int dp = Ui.dp(context, 2.0f);
        if (!z) {
            color = Ui.color(context, R.color.outline_strong);
        }
        shape.setStroke(dp, color);
        frameLayout2.setBackground(shape);
        if (z) {
            frameLayout2.addView(Ui.icon(context, R.drawable.ic_check, 20, R.color.on_primary), new FrameLayout.LayoutParams(Ui.dp(context, 20.0f), Ui.dp(context, 20.0f), 17));
        }
        frameLayout.addView(frameLayout2, new FrameLayout.LayoutParams(Ui.dp(context, 32.0f), Ui.dp(context, 32.0f), 17));
        return frameLayout;
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    public static LinearLayout build(Context context, Account account, String str, String str2, boolean z, String str3, String str4, View view, boolean z2) {
        return build(context, account, account.name, str, str2, z, str3, str4, view, z2, false, false);
    }

    /**
     * One account or page row. z = signed in (green status, otherwise amber), z2 = selected,
     * z3 = compact layout (ID on the left, status on the right), z4 = starred title.
     */
    /* JADX INFO: Access modifiers changed from: package-private */
    public static LinearLayout build(Context context, Account account, String str, String str2, String str3, boolean z, String str4, String str5, View view, boolean z2, boolean z3, boolean z4) {
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setClickable(true);
        linearLayout.setMinimumHeight(Ui.dp(context, 72.0f));
        linearLayout.setPadding(Ui.dp(context, 12.0f), Ui.dp(context, 10.0f), Ui.dp(context, 12.0f), Ui.dp(context, 10.0f));
        if (z2) {
            GradientDrawable shape = Ui.shape(Ui.color(context, R.color.primary_soft), Ui.dp(context, Ui.RADIUS_CARD));
            shape.setStroke(Ui.dp(context, 2.0f), Ui.color(context, R.color.primary));
            linearLayout.setBackground(Ui.ripple(context, shape, Ui.RADIUS_CARD));
        } else {
            linearLayout.setBackground(Ui.ripple(context, Ui.card(context, Ui.RADIUS_CARD), Ui.RADIUS_CARD));
        }
        linearLayout.setElevation(z2 ? 0.0f : Ui.dp(context, 2.0f));
        AvatarView avatarView = new AvatarView(context);
        avatarView.bind(account.id, account.name, null);
        linearLayout.addView(avatarView, new LinearLayout.LayoutParams(Ui.dp(context, 48.0f), Ui.dp(context, 52.0f)));
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(1);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.leftMargin = Ui.dp(context, 14.0f);
        linearLayout.addView(linearLayout2, layoutParams);
        LinearLayout linearLayout3 = new LinearLayout(context);
        linearLayout3.setOrientation(0);
        linearLayout3.setGravity(16);
        TextView title = label(context, str, Ui.TEXT_LARGE, R.color.text, true);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        linearLayout3.addView(title, new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (z4) {
            TextView star = label(context, "★", Ui.TEXT_LARGE - 1f, R.color.primary, true);
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
            layoutParams2.leftMargin = Ui.dp(context, 6.0f);
            linearLayout3.addView(star, layoutParams2);
        }
        linearLayout2.addView(linearLayout3, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout linearLayout4 = new LinearLayout(context);
        linearLayout4.setOrientation(0);
        linearLayout4.setGravity(16);
        TextView statusLabel = label(context, str4, Ui.TEXT_CAPTION, z ? R.color.success : R.color.danger, true);
        statusLabel.setEllipsize(null);
        // Status as a small pill: green when signed in, red when the account needs to sign in.
        statusLabel.setTextColor(Ui.color(context, z ? R.color.success : R.color.danger));
        statusLabel.setBackground(Ui.shape(Ui.color(context, z ? R.color.success_soft : R.color.danger_soft), Ui.dp(context, Ui.RADIUS_PILL)));
        statusLabel.setPadding(Ui.dp(context, 10.0f), Ui.dp(context, 4.0f), Ui.dp(context, 10.0f), Ui.dp(context, 4.0f));
        if (z3) {
            linearLayout4.addView(label(context, str2 + str3, Ui.TEXT_SMALL, R.color.muted, false), new LinearLayout.LayoutParams(0, -2, 1.0f));
            LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-2, -2);
            layoutParams3.leftMargin = Ui.dp(context, 10.0f);
            linearLayout4.addView(statusLabel, layoutParams3);
        } else {
            linearLayout4.addView(statusLabel);
            // ID first so it is never the part cut off when the line is long; last-used follows it
            linearLayout4.addView(label(context, "   " + str2 + str3 + (str5 != null ? "  ·  " + str5 : ""), Ui.TEXT_SMALL, R.color.muted, false), new LinearLayout.LayoutParams(0, -2, 1.0f));
        }
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams4.topMargin = Ui.dp(context, 4.0f);
        linearLayout2.addView(linearLayout4, layoutParams4);
        if (view != null) {
            if ((view instanceof ImageView) && !(view instanceof ImageButton)) {
                view.setPadding(Ui.dp(context, 10.0f), Ui.dp(context, 10.0f), Ui.dp(context, 10.0f), Ui.dp(context, 10.0f));
            }
            // A plain icon keeps its 48dp square; a group of buttons (Open and ⋮) takes the width it needs.
            LinearLayout.LayoutParams layoutParams5 = (view instanceof LinearLayout) ? new LinearLayout.LayoutParams(-2, -2) : new LinearLayout.LayoutParams(Ui.dp(context, 48.0f), Ui.dp(context, 48.0f));
            layoutParams5.leftMargin = Ui.dp(context, 4.0f);
            linearLayout.addView(view, layoutParams5);
        }
        return linearLayout;
    }
}
