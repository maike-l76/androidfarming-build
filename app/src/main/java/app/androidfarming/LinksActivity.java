package app.androidfarming;

import android.app.Dialog;
import android.content.ClipData;
import android.content.Context;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import app.androidfarming.RunStore;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/* loaded from: classes.dex */
public class LinksActivity extends BaseActivity {
    static final String EXTRA_PLACE = "place";
    /** The Work Place this screen shows and adds links to. */
    private String place = WorkPlaceStore.DEFAULT_ID;
    /** Current search text (lower case). Empty shows every link of the Work Place. */
    private String query = "";
    private TextView titleView;
    private EditText searchView;
    private TextView countView;
    private View emptyView;
    private LinkStore links;
    private LinearLayout list;
    private TextView runButton;
    private TextView runNote;
    private final List<Account> runAccounts = new ArrayList();
    private final List<Boolean> runChecked = new ArrayList();
    private final HashMap<String, TextView> statusViews = new HashMap<>();
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() { // from class: app.androidfarming.LinksActivity.1
        @Override // java.lang.Runnable
        public void run() {
            LinksActivity.this.updateStatus();
            LinksActivity.this.ticker.postDelayed(this, 2000L);
        }
    };

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public /* bridge */ /* synthetic */ void setContentView(View view) {
        super.setContentView(view);
    }

    @Override // app.androidfarming.BaseActivity
    public void styleSystemBars() {
        super.styleSystemBars();
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        this.links = LinkStore.get(this);
        String requested = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_PLACE);
        if (requested != null && WorkPlaceStore.find(this, requested) != null) {
            this.place = requested;
        }
        setContentView(buildUi());
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onResume() {
        super.onResume();
        refresh();
        this.ticker.removeCallbacks(this.tick);
        this.ticker.postDelayed(this.tick, 2000L);
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onPause() {
        this.ticker.removeCallbacks(this.tick);
        super.onPause();
    }

    /** One line for a link box: state, counts, and the reason when some pages are waiting. */
    private static String statusText(Context c, RunStore.Run run, Set<String> set) {
        int floating = 0;
        for (String id : run.ids) {
            if (set.contains(id)) {
                floating++;
            }
        }
        boolean complete = run.total() > 0 && run.waiting() == 0 && run.openedCount() >= run.total();
        String state = c.getString(complete ? R.string.ui_complete : R.string.ui_processing);
        String text = state + "  ·  " + c.getString(R.string.status_counts, run.openedCount(), run.total(), run.waiting(), floating);
        if (!complete && run.waiting() > 0) {
            String reason = waitingReason(c, run, floating);
            if (reason != null) {
                text += "\n" + reason;
            }
        }
        if (run.skipped > 0) {
            text += "  ·  " + c.getString(R.string.status_skipped, run.skipped);
        }
        return text;
    }

    /** Why pages are waiting, in plain words. Null when they will open on their own. */
    private static String waitingReason(Context c, RunStore.Run run, int floating) {
        if (Prefs.isLinkHeld(c, run.linkId)) {
            return c.getString(R.string.status_reason_held);
        }
        if (floating >= Popups.maxFloats(c)) {
            return c.getString(R.string.status_reason_full);
        }
        return null;
    }

    public void updateStatus() {
        BgWork.run(() -> {
            Set<String> floatingOwners = Popups.floatingOwners(this);
            HashMap<String, RunStore.Run> hashMap = new HashMap<>();
            for (RunStore.Run run : RunStore.all(this)) {
                hashMap.put(run.linkId, run);
            }
            ticker.post(() -> {
                for (Map.Entry<String, TextView> entry : this.statusViews.entrySet()) {
                    RunStore.Run run2 = hashMap.get(entry.getKey());
                    if (run2 == null || run2.total() == 0) {
                        entry.getValue().setVisibility(8);
                    } else {
                        entry.getValue().setText(statusText(this, run2, floatingOwners));
                        entry.getValue().setVisibility(0);
                    }
                }
            });
        });
    }


    private View buildUi() {
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setBackgroundColor(Ui.color(this, R.color.bg));
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 20.0f), 0);
        ImageButton iconButton = Ui.iconButton(this, R.drawable.ic_back, R.string.back, R.color.text);
        iconButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.2
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                LinksActivity.this.finish();
            }
        });
        linearLayout2.addView(iconButton);
        TextView text = this.titleView = Ui.text(this, placeName(), 20.0f, R.color.text, true);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.leftMargin = Ui.dp(this, 8.0f);
        linearLayout2.addView(text, layoutParams);
        this.countView = Ui.text(this, "", 13.0f, R.color.muted, true);
        linearLayout2.addView(this.countView);
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-1, Ui.dp(this, 56.0f)));
        this.searchView = new EditText(this);
        this.searchView.setHint(getString(R.string.ui_search_links));
        this.searchView.setHintTextColor(Ui.color(this, R.color.muted));
        this.searchView.setTextColor(Ui.color(this, R.color.text));
        this.searchView.setTextSize(15.0f);
        this.searchView.setSingleLine(true);
        this.searchView.setBackground(Ui.card(this, 12.0f));
        this.searchView.setPadding(Ui.dp(this, 14.0f), Ui.dp(this, 10.0f), Ui.dp(this, 14.0f), Ui.dp(this, 10.0f));
        this.searchView.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                LinksActivity.this.query = s.toString().trim().toLowerCase(Locale.ROOT);
                LinksActivity.this.refresh();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(-1, -2);
        searchParams.leftMargin = Ui.sidePad(this, 16.0f);
        searchParams.rightMargin = Ui.sidePad(this, 16.0f);
        searchParams.bottomMargin = Ui.dp(this, 6.0f);
        linearLayout.addView(this.searchView, searchParams);
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOverScrollMode(2);
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(1);
        linearLayout3.setPadding(Ui.sidePad(this, 16.0f), Ui.dp(this, 8.0f), Ui.sidePad(this, 16.0f), Ui.dp(this, 88.0f));
        scrollView.addView(linearLayout3, new FrameLayout.LayoutParams(-1, -2));
        this.list = new LinearLayout(this);
        this.list.setOrientation(1);
        linearLayout3.addView(this.list, new LinearLayout.LayoutParams(-1, -2));
        this.emptyView = buildEmpty();
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams2.topMargin = Ui.dp(this, 48.0f);
        linearLayout3.addView(this.emptyView, layoutParams2);
        linearLayout.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        frameLayout.addView(linearLayout, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout frameLayout2 = new FrameLayout(this);
        frameLayout2.setBackgroundColor(Ui.color(this, R.color.bg));
        frameLayout2.setPadding(Ui.sidePad(this, 16.0f), Ui.dp(this, 8.0f), Ui.sidePad(this, 16.0f), Ui.dp(this, 12.0f));
        TextView primaryButton = Ui.primaryButton(this, "+  " + getString(R.string.links_add), R.color.primary);
        primaryButton.setTextSize(16.0f);
        primaryButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                LinksActivity.this.showEditor(null);
            }
        });
        frameLayout2.addView(primaryButton, new FrameLayout.LayoutParams(-1, Ui.dp(this, 44.0f)));
        frameLayout.addView(frameLayout2, new FrameLayout.LayoutParams(-1, -2, 80));
        return frameLayout;
    }

    private View buildEmpty() {
        TextView title = Ui.text(this, getString(R.string.links_empty_title), Ui.TEXT_HEADLINE, R.color.text, true);
        TextView body = Ui.text(this, getString(R.string.links_empty_body), Ui.TEXT_BODY + 1f, R.color.muted, false);
        return Ui.emptyState(this, R.drawable.ic_link, title, body);
    }

    /** Name of the Work Place shown in the title. */
    private String placeName() {
        WorkPlaceStore.WorkPlace found = WorkPlaceStore.find(this, this.place);
        return found == null ? getString(R.string.ui_target_link) : found.name;
    }

    /** Links of this Work Place, filtered by the search text (title or URL). */
    private List<SavedLink> visibleLinks() {
        List<SavedLink> inPlace = LinkStore.inPlace(this.links.all(), this.place);
        if (this.query.length() == 0) {
            return inPlace;
        }
        ArrayList<SavedLink> out = new ArrayList<>();
        for (SavedLink link : inPlace) {
            String title = link.title == null ? "" : link.title.toLowerCase(Locale.ROOT);
            if (title.contains(this.query) || link.url.toLowerCase(Locale.ROOT).contains(this.query)) {
                out.add(link);
            }
        }
        return out;
    }

    public void refresh() {
        if (this.titleView != null) {
            this.titleView.setText(placeName());
        }
        List<SavedLink> all = LinkStore.inPlace(this.links.all(), this.place);
        List<SavedLink> shown = visibleLinks();
        this.list.removeAllViews();
        this.statusViews.clear();
        this.emptyView.setVisibility(all.isEmpty() ? 0 : 8);
        this.countView.setVisibility(all.isEmpty() ? 8 : 0);
        this.countView.setText(getString(R.string.n_links, new Object[]{Integer.valueOf(all.size())}));
        Iterator<SavedLink> it = shown.iterator();
        while (it.hasNext()) {
            this.list.addView(buildCard(it.next()));
        }
        if (!all.isEmpty() && shown.isEmpty()) {
            TextView none = Ui.text(this, getString(R.string.ui_no_match), 14.0f, R.color.muted, false);
            none.setGravity(17);
            this.list.addView(none, new LinearLayout.LayoutParams(-1, -2));
        }
        updateStatus();
    }

    private View buildCard(final SavedLink savedLink) {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 12.0f), Ui.dp(this, 8.0f), Ui.dp(this, 14.0f));
        linearLayout.setBackground(Ui.card(this, Ui.RADIUS_CARD));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(1);
        TextView text = Ui.text(this, savedLink.display(), 16.0f, R.color.text, true);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        linearLayout3.addView(text);
        TextView text2 = Ui.text(this, Links.label(savedLink.url) + (savedLink.orderId != null ? "  ·  " + savedLink.orderId : ""), 13.0f, R.color.muted, false);
        text2.setSingleLine(true);
        text2.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 3.0f);
        linearLayout3.addView(text2, layoutParams);
        TextView label = CardUi.label(this, "", 14.0f, R.color.primary_text, true);
        label.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 6.0f), Ui.dp(this, 12.0f), Ui.dp(this, 6.0f));
        label.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 8.0f)));
        label.setVisibility(8);
        label.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                LinksActivity.this.showStatus(savedLink);
            }
        });
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams2.topMargin = Ui.dp(this, 8.0f);
        linearLayout3.addView(label, layoutParams2);
        this.statusViews.put(savedLink.id, label);
        linearLayout2.addView(linearLayout3, new LinearLayout.LayoutParams(0, -2, 1.0f));
        final ImageButton iconButton = Ui.iconButton(this, R.drawable.ic_more, R.string.more, R.color.muted);
        iconButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                LinksActivity.this.showMenu(iconButton, savedLink);
            }
        });
        linearLayout2.addView(iconButton);
        linearLayout.addView(linearLayout2);
        LinearLayout linearLayout4 = new LinearLayout(this);
        linearLayout4.setOrientation(0);
        linearLayout4.setGravity(16);
        TextView primaryButton = Ui.primaryButton(this, getString(R.string.links_run_all), R.color.primary);
        primaryButton.setCompoundDrawablePadding(Ui.dp(this, 8.0f));
        primaryButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                LinksActivity.this.showRun(savedLink);
            }
        });
        linearLayout4.addView(primaryButton, new LinearLayout.LayoutParams(0, Ui.dp(this, 38.0f), 1.0f));
        TextView detailsButton = Ui.tonalButton(this, getString(R.string.ui_details));
        detailsButton.setOnClickListener(new View.OnClickListener() {
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                LinksActivity.this.showDetails(savedLink);
            }
        });
        LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(-2, Ui.dp(this, 38.0f));
        detailsParams.leftMargin = Ui.dp(this, 8.0f);
        linearLayout4.addView(detailsButton, detailsParams);
        final boolean heldNow = Prefs.isLinkHeld(this, savedLink.id);
        TextView holdButton = Ui.tonalButton(this, getString(heldNow ? R.string.link_restart_short : R.string.link_stop_short));
        holdButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                // Only this link: Stop closes all its open windows together; Restart opens the waiting pages.
                Haptics.heavy(view);
                final boolean nowHeld = !Prefs.isLinkHeld(LinksActivity.this, savedLink.id);
                final String linkId = savedLink.id;
                final Context app = LinksActivity.this.getApplicationContext();
                if (!nowHeld) {
                    showRestartChoice(linkId);
                    return;
                }
                BgWork.runNow(() -> Popups.stopLink(app, linkId));
                Ui.toast(LinksActivity.this, R.string.link_held_toast);
                LinksActivity.this.refresh();
            }
        });
        LinearLayout.LayoutParams holdParams = new LinearLayout.LayoutParams(-2, Ui.dp(this, 38.0f));
        holdParams.leftMargin = Ui.dp(this, 8.0f);
        linearLayout4.addView(holdButton, holdParams);
        if (savedLink.phone != null) {
            ImageButton whatsApp = new ImageButton(this);
            whatsApp.setImageResource(R.drawable.ic_whatsapp);
            whatsApp.setBackground(Ui.card(this, Ui.RADIUS_CARD));
            whatsApp.setPadding(Ui.dp(this, 9.0f), Ui.dp(this, 9.0f), Ui.dp(this, 9.0f), Ui.dp(this, 9.0f));
            whatsApp.setContentDescription(getString(R.string.whatsapp_send));
            whatsApp.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    showWhatsAppChoice(savedLink);
                }
            });
            LinearLayout.LayoutParams waParams = new LinearLayout.LayoutParams(Ui.dp(this, 42.0f), Ui.dp(this, 38.0f));
            waParams.leftMargin = Ui.dp(this, 8.0f);
            linearLayout4.addView(whatsApp, waParams);
        }
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams3.topMargin = Ui.dp(this, 10.0f);
        layoutParams3.rightMargin = Ui.dp(this, 8.0f);
        linearLayout.addView(linearLayout4, layoutParams3);
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams4.bottomMargin = Ui.dp(this, 8.0f);
        linearLayout.setLayoutParams(layoutParams4);
        return linearLayout;
    }

    /** Restart asks: only the stopped windows, or them plus the remaining pages on the server. */
    private void showRestartChoice(final String linkId) {
        String[] labels = {getString(R.string.restart_only_stopped), getString(R.string.restart_with_server)};
        final Context app = getApplicationContext();
        Prompt.choose(this, getString(R.string.restart_title), labels, which -> {
            BgWork.run(() -> Popups.restartLink(app, linkId, which == 0));
            Ui.toast(LinksActivity.this, R.string.link_resumed_toast);
            LinksActivity.this.refresh();
        }).show();
    }

    /** Keeps only the digits of a typed number, so 017… and +880 17… both work with wa.me. */
    static String digitsOnly(String text) {
        return text == null ? "" : text.replaceAll("[^0-9]", "");
    }

    /**
     * Full international form for WhatsApp. A typed local number gets the country code automatically:
     * 01XXXXXXXXX -> 8801XXXXXXXXX, 1XXXXXXXXX (10 digits) -> 8801XXXXXXXXX. A number that already has 880 is kept.
     */
    static String fullNumber(String typed) {
        String digits = digitsOnly(typed);
        if (digits.startsWith("00")) {
            digits = digits.substring(2);
        }
        if (digits.startsWith("880")) {
            return digits;
        }
        if (digits.startsWith("0")) {
            return "880" + digits.substring(1);
        }
        if (digits.length() == 10) {
            return "880" + digits;
        }
        return digits;
    }

    /** Two choices: the order submission message, or the completion message. Nothing is sent until the user confirms in WhatsApp. */
    private void showWhatsAppChoice(final SavedLink savedLink) {
        if (savedLink.orderId == null) {
            Ui.toast(this, R.string.order_need_phone);
            return;
        }
        String[] labels = {getString(R.string.wa_send_submitted), getString(R.string.wa_send_completed)};
        Prompt.choose(this, savedLink.orderId, labels, which -> {
            if (which == 0) {
                openWhatsApp(savedLink.phone, getString(R.string.order_submitted_msg, savedLink.orderId));
            } else {
                openWhatsApp(savedLink.phone, getString(R.string.order_completed_msg, savedLink.orderId));
            }
        }).show();
    }

    /** Opens WhatsApp with the message ready to send. */
    private void openWhatsApp(String phone, String message) {
        phone = fullNumber(phone);
        try {
            String url = "https://wa.me/" + phone + "?text=" + java.net.URLEncoder.encode(message, "UTF-8");
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
        } catch (Exception e) {
            Ui.toast(this, R.string.no_browser);
        }
    }

    public void showMenu(View view, final SavedLink savedLink) {
        PopupMenu popupMenu = new PopupMenu(this, view);
        Menu menu = popupMenu.getMenu();
        menu.add(0, 1, 0, R.string.menu_edit);
        menu.add(0, 2, 1, R.string.menu_copy_link);
        menu.add(0, 4, 2, getString(R.string.ui_details));
        menu.add(0, 3, 3, R.string.menu_remove_link);
        final boolean held = Prefs.isLinkHeld(this, savedLink.id);
        menu.add(0, 5, 4, held ? R.string.link_resume : R.string.link_hold);
        popupMenu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() { // from class: app.androidfarming.LinksActivity.7
            @Override // android.widget.PopupMenu.OnMenuItemClickListener
            public boolean onMenuItemClick(MenuItem menuItem) {
                switch (menuItem.getItemId()) {
                    case 1:
                        LinksActivity.this.showEditor(savedLink);
                        return true;
                    case 4:
                        LinksActivity.this.showDetails(savedLink);
                        return true;
                    case 5:
                        final boolean nowHeld = !Prefs.isLinkHeld(LinksActivity.this, savedLink.id);
                        final Context app = LinksActivity.this.getApplicationContext();
                        BgWork.run(() -> {
                            Prefs.setLinkHeld(app, savedLink.id, nowHeld);
                            if (!nowHeld) {
                                Popups.pump(app, 0);
                            }
                        });
                        Ui.toast(LinksActivity.this, nowHeld ? R.string.link_held_toast : R.string.link_resumed_toast);
                        LinksActivity.this.refresh();
                        return true;
                    case 2:
                        ClipboardManager clipboardManager = (ClipboardManager) LinksActivity.this.getSystemService("clipboard");
                        if (clipboardManager != null) {
                            clipboardManager.setPrimaryClip(ClipData.newPlainText("link", savedLink.url));
                            Ui.toast(LinksActivity.this, R.string.link_copied);
                            return true;
                        }
                        return true;
                    default:
                        LinksActivity.this.confirmDelete(savedLink);
                        return true;
                }
            }
        });
        popupMenu.show();
    }

    public void confirmDelete(final SavedLink savedLink) {
        LinearLayout dialogBox = dialogBox();
        dialogBox.addView(Ui.text(this, getString(R.string.link_delete_title), 19.0f, R.color.text, true));
        TextView text = Ui.text(this, savedLink.display(), 15.0f, R.color.muted, false);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 10.0f);
        dialogBox.addView(text, layoutParams);
        LinearLayout buttonRow = buttonRow();
        TextView textButton = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
        TextView primaryButton = Ui.primaryButton(this, getString(R.string.remove), R.color.danger);
        buttonRow.addView(textButton);
        buttonRow.addView(primaryButton);
        dialogBox.addView(buttonRow);
        final Dialog modal = Ui.modal(this, dialogBox);
        textButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.8
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                modal.dismiss();
            }
        });
        primaryButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.9
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                modal.dismiss();
                LinksActivity.this.links.remove(savedLink.id);
                LinkHistory.clear(LinksActivity.this, savedLink.id);
                RunStore.remove(LinksActivity.this, savedLink.id);
                LinksActivity.this.refresh();
            }
        });
        modal.show();
    }

    private LinearLayout dialogBox() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        int dp = Ui.dp(this, 24.0f);
        linearLayout.setPadding(dp, dp, dp, Ui.dp(this, 12.0f));
        return linearLayout;
    }

    private LinearLayout buttonRow() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(8388629);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 16.0f);
        linearLayout.setLayoutParams(layoutParams);
        return linearLayout;
    }

    private EditText field(String str, boolean z) {
        EditText editText = new EditText(this);
        editText.setHint(str);
        editText.setSingleLine(true);
        editText.setInputType(z ? 17 : 16385);
        editText.setTextSize(16.0f);
        editText.setTextColor(Ui.color(this, R.color.text));
        editText.setHintTextColor(Ui.color(this, R.color.muted));
        int dp = Ui.dp(this, 14.0f);
        editText.setPadding(dp, Ui.dp(this, 12.0f), dp, Ui.dp(this, 12.0f));
        editText.setBackground(Ui.card(this, 10.0f));
        return editText;
    }

    private String clipboardLink() {
        try {
            ClipboardManager clipboardManager = (ClipboardManager) getSystemService("clipboard");
            if (clipboardManager == null || !clipboardManager.hasPrimaryClip() || clipboardManager.getPrimaryClip() == null || clipboardManager.getPrimaryClip().getItemCount() == 0) {
                return null;
            }
            CharSequence text = clipboardManager.getPrimaryClip().getItemAt(0).getText();
            return text != null ? Links.safe(text.toString()) : null;
        } catch (Exception e) {
            return null;
        }
    }

    public void showEditor(final SavedLink savedLink) {
        LinearLayout dialogBox = dialogBox();
        dialogBox.addView(Ui.text(this, getString(savedLink == null ? R.string.links_new_title : R.string.links_edit_title), 19.0f, R.color.text, true));
        final EditText field = field(getString(R.string.links_url_hint), true);
        final EditText field2 = field(getString(R.string.links_name_hint), false);
        final EditText phoneField = field(getString(R.string.links_phone_hint), false);
        phoneField.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        if (savedLink != null) {
            field.setText(savedLink.url);
            if (savedLink.title != null) {
                field2.setText(savedLink.title);
            }
            if (savedLink.phone != null) {
                phoneField.setText(savedLink.phone);
            }
        } else {
            String clipboardLink = clipboardLink();
            if (clipboardLink != null) {
                field.setText(clipboardLink);
            }
        }
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 16.0f);
        dialogBox.addView(field, layoutParams);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams2.topMargin = Ui.dp(this, 10.0f);
        dialogBox.addView(field2, layoutParams2);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams3.topMargin = Ui.dp(this, 10.0f);
        dialogBox.addView(phoneField, layoutParams3);
        LinearLayout buttonRow = buttonRow();
        TextView textButton = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
        TextView primaryButton = Ui.primaryButton(this, getString(R.string.save), R.color.primary);
        buttonRow.addView(textButton);
        buttonRow.addView(primaryButton);
        dialogBox.addView(buttonRow);
        final Dialog modal = Ui.modal(this, dialogBox);
        textButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.10
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                modal.dismiss();
            }
        });
        primaryButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.11
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                String normalize = Links.normalize(field.getText().toString());
                if (normalize == null) {
                    Ui.toast(LinksActivity.this, R.string.link_invalid);
                    return;
                }
                if (Links.isBlocked(normalize)) {
                    Ui.toast(LinksActivity.this, R.string.link_unsafe);
                    return;
                }
                String trim = field2.getText().toString().trim();
                if (trim.length() > 60) {
                    trim = trim.substring(0, 60);
                }
                final String phone = fullNumber(phoneField.getText().toString());
                if (phone.length() > 0 && phone.length() < 8) {
                    Ui.toast(LinksActivity.this, R.string.links_phone_invalid);
                    return;
                }
                if (savedLink == null) {
                    int add = LinksActivity.this.links.add(LinksActivity.this.getApplicationContext(), trim, normalize, LinksActivity.this.place, phone.length() > 0 ? phone : null);
                    if (add == 2) {
                        Ui.toast(LinksActivity.this, R.string.link_exists);
                        return;
                    } else if (add == 3) {
                        Ui.toast(LinksActivity.this, R.string.link_full);
                        return;
                    }
                } else {
                    if (!normalize.equals(savedLink.url)) {
                        // a different URL is a different link: start its history fresh
                        LinkHistory.clear(LinksActivity.this, savedLink.id);
                    }
                    LinksActivity.this.links.update(savedLink.id, trim, normalize);
                    final String linkId = savedLink.id;
                    final Context app = LinksActivity.this.getApplicationContext();
                    BgWork.run(() -> LinkStore.get(app).setContact(linkId, phone.length() > 0 ? phone : null, app));
                }
                modal.dismiss();
                LinksActivity.this.refresh();
            }
        });
        if (modal.getWindow() != null) {
            modal.getWindow().setSoftInputMode(4);
        }
        modal.show();
        field.requestFocus();
    }

    private static List<Account> pagesOf(List<Account> list, String str) {
        ArrayList arrayList = new ArrayList();
        for (Account account : list) {
            if (account.plat() == Platform.FACEBOOK && account.isPage() && str.equals(account.parentId)) {
                arrayList.add(account);
            }
        }
        return arrayList;
    }

    public void showRun(SavedLink savedLink) {
        if (!Popups.supported()) {
            Ui.toast(this, R.string.popup_old_android);
            return;
        }
        if (!Popups.canDraw(this)) {
            Ui.toast(this, R.string.popup_need_permission);
            Popups.askPermission(this);
            return;
        }
        String safe = Links.safe(savedLink.url);
        if (safe == null) {
            Ui.toast(this, R.string.link_unsafe);
        } else {
            showTargetDialog(savedLink, safe);
        }
    }

    private List<Account> allPages() {
        List<Account> all = AccountStore.get(this).all();
        ArrayList arrayList = new ArrayList();
        for (Account account : all) {
            if (account.plat() == Platform.FACEBOOK && !account.isPage()) {
                arrayList.addAll(pagesOf(all, account.id));
            }
        }
        for (Account account2 : all) {
            if (account2.plat() == Platform.FACEBOOK && account2.isPage() && !arrayList.contains(account2)) {
                arrayList.add(account2);
            }
        }
        return arrayList;
    }

    private void showTargetDialog(final SavedLink savedLink, final String str) {
        int i;
        List<Account> everyPage = allPages();
        if (everyPage.isEmpty()) {
            Toast.makeText(this, getString(R.string.ui_no_pages_found), 1).show();
            return;
        }
        // pages that already opened this link are left out; only the rest are offered
        Set<String> usedIds = LinkHistory.usedAccountIds(this, savedLink.id);
        final List<Account> allPages = new ArrayList<>();
        for (Account candidate : everyPage) {
            if (!usedIds.contains(candidate.id)) {
                allPages.add(candidate);
            }
        }
        final int usedCount = everyPage.size() - allPages.size();
        if (allPages.isEmpty()) {
            Toast.makeText(this, getString(R.string.ui_all_used, everyPage.size()), 1).show();
            showDetails(savedLink);
            return;
        }
        int i2 = 0;
        Iterator<Account> it = allPages.iterator();
        while (true) {
            i = i2;
            if (!it.hasNext()) {
                break;
            } else {
                i2 = it.next().signedIn() ? i + 1 : i;
            }
        }
        final SharedPreferences sharedPreferences = getSharedPreferences("target_run", 0);
        LinearLayout pickerBox = pickerBox(getString(R.string.ui_open_target), savedLink);
        View label = CardUi.label(this, (usedCount > 0 ? getString(R.string.ui_remaining_used, allPages.size(), usedCount) : getString(R.string.ui_total_pages, allPages.size())) + "   ·   " + getString(R.string.ui_signed_in_count, i), 16.0f, R.color.text, true);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 16.0f);
        pickerBox.addView(label, layoutParams);
        final EditText field = field("1", false);
        field.setInputType(2);
        field.setText(usedCount > 0 ? "1" : String.valueOf(Math.min(allPages.size(), Math.max(0, sharedPreferences.getInt("start_" + savedLink.id, 1)))));
        final EditText field2 = field("", false);
        field2.setInputType(2);
        field2.setText(usedCount > 0 ? String.valueOf(allPages.size()) : String.valueOf(Math.min(allPages.size(), sharedPreferences.getInt("count_" + savedLink.id, allPages.size()))));
        final EditText field3 = field("", false);
        field3.setInputType(2);
        field3.setText(String.valueOf(Prefs.floatMax(this)));
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        String[] strArr = {getString(R.string.ui_start_from), getString(R.string.ui_pages_to_open), getString(R.string.ui_at_a_time)};
        EditText[] editTextArr = {field, field2, field3};
        for (int i3 = 0; i3 < 3; i3++) {
            LinearLayout linearLayout2 = new LinearLayout(this);
            linearLayout2.setOrientation(1);
            linearLayout2.addView(CardUi.label(this, strArr[i3], 13.0f, R.color.muted, false));
            linearLayout2.addView(editTextArr[i3]);
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, -2, 1.0f);
            if (i3 > 0) {
                layoutParams2.leftMargin = Ui.dp(this, 10.0f);
            }
            linearLayout.addView(linearLayout2, layoutParams2);
        }
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams3.topMargin = Ui.dp(this, 12.0f);
        pickerBox.addView(linearLayout, layoutParams3);
        final TextView label2 = CardUi.label(this, "", 14.0f, R.color.primary_text, true);
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams4.topMargin = Ui.dp(this, 12.0f);
        pickerBox.addView(label2, layoutParams4);
        LinearLayout buttonRow = buttonRow();
        TextView textButton = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
        final TextView primaryButton = Ui.primaryButton(this, getString(R.string.ui_open), R.color.primary);
        buttonRow.addView(textButton);
        buttonRow.addView(primaryButton);
        pickerBox.addView(buttonRow);
        final Runnable runnable = new Runnable() { // from class: app.androidfarming.LinksActivity.12
            @Override // java.lang.Runnable
            public void run() {
                int i4;
                List selectionOf = LinksActivity.this.selectionOf(allPages, field, field2);
                Iterator it2 = selectionOf.iterator();
                int i5 = 0;
                while (it2.hasNext()) {
                    i5 = ((Account) it2.next()).signedIn() ? i5 + 1 : i5;
                }
                try {
                    i4 = Math.max(1, Integer.parseInt(field.getText().toString().trim()));
                } catch (Exception e) {
                    i4 = 1;
                }
                label2.setText(getString(R.string.ui_will_open, selectionOf.size(), allPages.size(), selectionOf.isEmpty() ? getString(R.string.ui_none) : i4 + "–" + ((i4 + selectionOf.size()) - 1)));
                primaryButton.setText(getString(R.string.ui_open_count, i5));
                primaryButton.setEnabled(i5 > 0);
                primaryButton.setAlpha(i5 > 0 ? 1.0f : 0.5f);
            }
        };
        TextWatcher textWatcher = new TextWatcher() { // from class: app.androidfarming.LinksActivity.13
            @Override // android.text.TextWatcher
            public void beforeTextChanged(CharSequence charSequence, int i4, int i5, int i6) {
            }

            @Override // android.text.TextWatcher
            public void onTextChanged(CharSequence charSequence, int i4, int i5, int i6) {
            }

            @Override // android.text.TextWatcher
            public void afterTextChanged(Editable editable) {
                runnable.run();
            }
        };
        field.addTextChangedListener(textWatcher);
        field2.addTextChangedListener(textWatcher);
        runnable.run();
        final Dialog modal = Ui.modal(this, pickerBox);
        textButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.14
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                modal.dismiss();
            }
        });
        final boolean[] modeChosen = {false};
        primaryButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.15
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (!modeChosen[0]) {
                    // First ask how to run: floating windows or background.
                    final View start = view;
                    new android.app.AlertDialog.Builder(LinksActivity.this)
                            .setTitle(R.string.start_mode_title)
                            .setItems(new CharSequence[]{getString(R.string.start_mode_floating), getString(R.string.start_mode_background)}, new android.content.DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(android.content.DialogInterface dialog, int which) {
                                    if (which == 0) {
                                        modeChosen[0] = true;
                                        start.performClick();
                                    } else {
                                        Ui.toast(LinksActivity.this, R.string.start_mode_background_soon);
                                    }
                                }
                            })
                            .show();
                    return;
                }
                modeChosen[0] = false;
                int i4;
                int i5;
                try {
                    i4 = Integer.parseInt(field3.getText().toString().trim());
                } catch (Exception e) {
                    i4 = 0;
                }
                if (i4 < 1 || i4 > 16) {
                    Toast.makeText(LinksActivity.this, getString(R.string.ui_at_a_time_range), 0).show();
                    return;
                }
                modal.dismiss();
                List selectionOf = LinksActivity.this.selectionOf(allPages, field, field2);
                try {
                    i5 = Math.max(0, Integer.parseInt(field.getText().toString().trim()));
                } catch (Exception e2) {
                    i5 = 1;
                }
                Prefs.setFloatMax(LinksActivity.this, i4);
                sharedPreferences.edit().putInt("start_" + savedLink.id, i5).putInt("count_" + savedLink.id, selectionOf.size()).putLong("last_" + savedLink.id, System.currentTimeMillis()).commit();
                // Pages whose window was already closed for this link are finished: say so instead of starting nothing.
                java.util.Set<String> finishedIds = OpenedStore.opened(LinksActivity.this, savedLink.id);
                int left = 0;
                for (Object o : selectionOf) {
                    if (o instanceof Account && !finishedIds.contains(((Account) o).id)) {
                        left++;
                    }
                }
                if (left == 0 && !selectionOf.isEmpty()) {
                    Ui.toast(LinksActivity.this, R.string.all_pages_finished);
                    return;
                }
                int[] startRun = Popups.startRun(LinksActivity.this, savedLink.id, savedLink.display(), str, null, selectionOf);
                if (startRun[0] == 0) {
                    Ui.toast(LinksActivity.this, R.string.popup_signin_first);
                } else {
                    Toast.makeText(LinksActivity.this, getString(R.string.ui_run_started, startRun[0], Math.min(i4, startRun[0])), 1).show();
                }
                LinksActivity.this.updateStatus();
            }
        });
        modal.show();
    }

    private LinearLayout pickerBox(String str, SavedLink savedLink) {
        LinearLayout dialogBox = dialogBox();
        dialogBox.addView(CardUi.label(this, str, 20.0f, R.color.text, true));
        TextView label = CardUi.label(this, savedLink.display(), 14.0f, R.color.muted, false);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Ui.dp(this, 4.0f);
        dialogBox.addView(label, layoutParams);
        return dialogBox;
    }


    /* JADX INFO: Access modifiers changed from: private */
    public List<Account> selectionOf(List<Account> list, EditText editText, EditText editText2) {
        int i;
        int i2;
        int size = list.size();
        try {
            i = Integer.parseInt(editText.getText().toString().trim());
        } catch (Exception e) {
            i = 1;
        }
        try {
            i2 = Integer.parseInt(editText2.getText().toString().trim());
        } catch (Exception e2) {
            i2 = size;
        }
        int i3 = i >= 1 ? i : 1;
        if (i2 < 0) {
            i2 = 0;
        }
        int min = Math.min(i3 - 1, size);
        return new ArrayList(list.subList(min, Math.min(size, i2 + min)));
    }

    public void showStatus(final SavedLink savedLink) {
        String str;
        int i;
        RunStore.Run find = RunStore.find(this, savedLink.id);
        if (find != null && find.total() != 0) {
            Set<String> floatingOwners = Popups.floatingOwners(this);
            List<Account> all = AccountStore.get(this).all();
            final Dialog[] dialogArr = new Dialog[1];
            LinearLayout dialogBox = dialogBox();
            dialogBox.addView(CardUi.label(this, getString(R.string.ui_floating_progress), 20.0f, R.color.text, true));
            View label = CardUi.label(this, savedLink.display(), 14.0f, R.color.muted, false);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
            layoutParams.topMargin = Ui.dp(this, 4.0f);
            dialogBox.addView(label, layoutParams);
            TextView text = Ui.text(this, statusText(this, find, floatingOwners) + "\n" + getString(R.string.ui_max_floating, Popups.maxFloats(this)), 15.0f, R.color.text, true);
            text.setLineSpacing(0.0f, 1.2f);
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
            layoutParams2.topMargin = Ui.dp(this, 12.0f);
            dialogBox.addView(text, layoutParams2);
            LinearLayout linearLayout = new LinearLayout(this);
            linearLayout.setOrientation(1);
            for (String str2 : find.ids) {
                Account byId = AccountStore.byId(all, str2);
                String str3 = byId == null ? str2 : byId.name;
                if (floatingOwners.contains(str2)) {
                    str = getString(R.string.ui_floating);
                    i = R.color.success;
                } else if (find.opened.contains(str2)) {
                    str = getString(R.string.ui_opened);
                    i = R.color.primary_text;
                } else {
                    str = getString(R.string.ui_waiting);
                    i = R.color.muted;
                }
                LinearLayout linearLayout2 = new LinearLayout(this);
                linearLayout2.setOrientation(0);
                linearLayout2.setGravity(16);
                linearLayout2.setPadding(0, Ui.dp(this, 8.0f), 0, Ui.dp(this, 8.0f));
                linearLayout2.addView(CardUi.label(this, str3, 15.0f, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
                linearLayout2.addView(CardUi.label(this, str, 14.0f, i, true));
                linearLayout.addView(linearLayout2);
            }
            ScrollView scrollView = new ScrollView(this);
            scrollView.setVerticalScrollBarEnabled(false);
            scrollView.addView(linearLayout);
            int i2 = (int) (getResources().getDisplayMetrics().heightPixels * 0.4f);
            if (Ui.dp(this, 44.0f) * find.total() <= i2) {
                i2 = -2;
            }
            LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, i2);
            layoutParams3.topMargin = Ui.dp(this, 10.0f);
            dialogBox.addView(scrollView, layoutParams3);
            LinearLayout buttonRow = buttonRow();
            TextView textButton = Ui.textButton(this, getString(R.string.ui_reset), R.color.danger);
            TextView textButton2 = Ui.textButton(this, getString(R.string.ui_stop_waiting), R.color.danger);
            TextView primaryButton = Ui.primaryButton(this, getString(R.string.ui_close), R.color.primary);
            buttonRow.addView(textButton);
            if (find.waiting() > 0) {
                buttonRow.addView(textButton2);
            }
            buttonRow.addView(primaryButton);
            dialogBox.addView(buttonRow);
            dialogArr[0] = Ui.modal(this, dialogBox);
            textButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.16
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    RunStore.remove(LinksActivity.this, savedLink.id);
                    dialogArr[0].dismiss();
                    LinksActivity.this.updateStatus();
                }
            });
            textButton2.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.17
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    RunStore.stopWaiting(LinksActivity.this, savedLink.id);
                    dialogArr[0].dismiss();
                    LinksActivity.this.updateStatus();
                }
            });
            primaryButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.18
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    dialogArr[0].dismiss();
                }
            });
            dialogArr[0].show();
        }
    }

    private static String stamp(long time) {
        if (time <= 0) {
            return "-";
        }
        return new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(new Date(time));
    }

    public void showDetails(final SavedLink savedLink) {
        List<LinkHistory.Entry> history = LinkHistory.forLink(this, savedLink.id);
        List<Account> accounts = AccountStore.get(this).all();
        int totalPages = allPages().size();
        java.util.HashSet<String> usedIds = new java.util.HashSet<>();
        for (LinkHistory.Entry entry : history) {
            usedIds.add(entry.accountId);
        }
        LinearLayout dialogBox = dialogBox();
        dialogBox.addView(CardUi.label(this, getString(R.string.ui_link_details), 20.0f, R.color.text, true));
        TextView name = CardUi.label(this, savedLink.display(), 14.0f, R.color.muted, false);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(-1, -2);
        nameParams.topMargin = Ui.dp(this, 4.0f);
        dialogBox.addView(name, nameParams);
        String summary;
        if (history.isEmpty()) {
            summary = getString(R.string.ui_not_opened_yet);
        } else {
            int usedExisting = 0;
            for (Account page : allPages()) {
                if (usedIds.contains(page.id)) {
                    usedExisting++;
                }
            }
            int remaining = Math.max(0, totalPages - usedExisting);
            summary = getString(R.string.ui_used_summary, usedExisting, totalPages, remaining, history.size());
        }
        TextView summaryView = Ui.text(this, summary, 15.0f, R.color.text, true);
        summaryView.setLineSpacing(0.0f, 1.2f);
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(-1, -2);
        summaryParams.topMargin = Ui.dp(this, 12.0f);
        dialogBox.addView(summaryView, summaryParams);
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(1);
        for (LinkHistory.Entry entry : history) {
            Account account = AccountStore.byId(accounts, entry.accountId);
            String pageName = account != null && account.name != null && account.name.length() > 0 ? account.name : (entry.accountName != null && entry.accountName.length() > 0 ? entry.accountName : getString(R.string.ui_removed_page));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(1);
            row.setPadding(0, Ui.dp(this, 8.0f), 0, Ui.dp(this, 8.0f));
            row.addView(CardUi.label(this, pageName, 15.0f, R.color.text, true));
            row.addView(CardUi.label(this, stamp(entry.time), 13.0f, R.color.muted, false));
            rows.addView(row);
        }
        if (!history.isEmpty()) {
            ScrollView scrollView = new ScrollView(this);
            scrollView.setVerticalScrollBarEnabled(false);
            scrollView.addView(rows);
            int maxHeight = (int) (getResources().getDisplayMetrics().heightPixels * 0.4f);
            if (Ui.dp(this, 52.0f) * history.size() <= maxHeight) {
                maxHeight = -2;
            }
            LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(-1, maxHeight);
            listParams.topMargin = Ui.dp(this, 10.0f);
            dialogBox.addView(scrollView, listParams);
        }
        LinearLayout buttonRow = buttonRow();
        final TextView resetButton = Ui.textButton(this, getString(R.string.ui_reset), R.color.danger);
        TextView closeButton = Ui.primaryButton(this, getString(R.string.ui_close), R.color.primary);
        if (!history.isEmpty()) {
            buttonRow.addView(resetButton);
        }
        buttonRow.addView(closeButton);
        dialogBox.addView(buttonRow);
        final Dialog modal = Ui.modal(this, dialogBox);
        final boolean[] armed = new boolean[1];
        resetButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.19
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (!armed[0]) {
                    armed[0] = true;
                    resetButton.setText(getString(R.string.ui_tap_reset_again));
                    return;
                }
                LinkHistory.clear(LinksActivity.this, savedLink.id);
                modal.dismiss();
                Toast.makeText(LinksActivity.this, getString(R.string.ui_history_reset), 0).show();
            }
        });
        closeButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.LinksActivity.20
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                modal.dismiss();
            }
        });
        modal.show();
    }

}
