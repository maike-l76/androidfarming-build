package app.androidfarming;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * In-app information page for the Bangladesh-focused, authentic audience-promotion service.
 * Order placement is intentionally unavailable until an approved provider/API is configured.
 */
public class BangladeshServiceActivity extends BaseActivity {
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(buildUi());
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 18), 0);
        ImageButton back = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        back.setOnClickListener(v -> finish());
        header.addView(back);
        TextView title = Ui.text(this, "বাংলাদেশি সার্ভিস", Ui.TEXT_HEADLINE, R.color.text, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1);
        titleLp.leftMargin = Ui.dp(this, 8);
        header.addView(title, titleLp);
        root.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, 58)));
        root.addView(Ui.divider(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 18);
        content.setPadding(pad, pad, pad, pad * 2);

        LinearLayout country = new LinearLayout(this);
        country.setOrientation(LinearLayout.HORIZONTAL);
        country.setGravity(Gravity.CENTER_VERTICAL);
        country.setPadding(pad, pad, pad, pad);
        country.setBackground(Ui.card(this, Ui.RADIUS_CARD));
        TextView flag = Ui.text(this, "🇧🇩", 34, R.color.text, false);
        country.addView(flag, new LinearLayout.LayoutParams(Ui.dp(this, 52), -2));
        LinearLayout countryText = new LinearLayout(this);
        countryText.setOrientation(LinearLayout.VERTICAL);
        countryText.addView(Ui.text(this, "Bangladesh", Ui.TEXT_TITLE, R.color.text, true));
        countryText.addView(Ui.text(this, "বাংলাদেশি অডিয়েন্স", Ui.TEXT_SMALL, R.color.muted, false));
        LinearLayout.LayoutParams countryTextLp = new LinearLayout.LayoutParams(0, -2, 1);
        countryTextLp.leftMargin = Ui.dp(this, 8);
        country.addView(countryText, countryTextLp);
        content.addView(country);

        LinearLayout service = new LinearLayout(this);
        service.setOrientation(LinearLayout.VERTICAL);
        service.setPadding(pad, pad, pad, pad);
        service.setBackground(Ui.card(this, Ui.RADIUS_CARD));
        LinearLayout.LayoutParams serviceLp = new LinearLayout.LayoutParams(-1, -2);
        serviceLp.topMargin = Ui.dp(this, 14);
        content.addView(service, serviceLp);

        service.addView(Ui.text(this, "🇧🇩  বাংলাদেশি Facebook Followers", Ui.TEXT_TITLE, R.color.text, true));
        TextView subtitle = Ui.text(this,
                "বাংলাদেশের প্রকৃত দর্শকের কাছে আপনার Facebook Page পৌঁছানোর প্রচারণা।",
                Ui.TEXT_BODY, R.color.muted, false);
        subtitle.setPadding(0, Ui.dp(this, 8), 0, 0);
        service.addView(subtitle);

        TextView status = Ui.text(this, "সার্ভিস সংযোগ এখনো সেটআপ করা হয়নি", Ui.TEXT_SMALL, R.color.warn, true);
        status.setBackground(Ui.shape(Ui.color(this, R.color.warn_soft), Ui.dp(this, 8)));
        status.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-1, -2);
        statusLp.topMargin = Ui.dp(this, 14);
        service.addView(status, statusLp);

        TextView note = Ui.text(this,
                "অর্ডার ও ডেলিভারি চালু করতে অনুমোদিত সার্ভিস প্রোভাইডারের API/সংযোগ প্রয়োজন। সংযোগ যাচাই না হওয়া পর্যন্ত কোনো অর্ডার বাটন দেখানো হবে না।",
                Ui.TEXT_SMALL, R.color.muted, false);
        note.setPadding(0, Ui.dp(this, 12), 0, 0);
        service.addView(note);

        TextView policy = Ui.text(this,
                "এই অংশটি প্রকৃত দর্শকের কাছে বৈধ প্রচারণার জন্য। কৃত্রিম বা ভুয়া ফলোয়ার অর্ডার/ডেলিভারি স্বয়ংক্রিয় করে না।",
                Ui.TEXT_SMALL, R.color.muted, false);
        policy.setPadding(0, Ui.dp(this, 16), 0, 0);
        content.addView(policy);

        TextView footer = Ui.text(this, "© Android Farming", Ui.TEXT_SMALL, R.color.muted, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, Ui.dp(this, 28), 0, Ui.dp(this, 8));
        content.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }
}
