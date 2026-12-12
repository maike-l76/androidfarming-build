package app.androidfarming;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONObject;

/**
 * The Panel section on the main screen, laid out like an SMM dashboard: four stat cards, a platform grid,
 * New Order / Mass Order / History tabs, and one order form. Panel/API details are not shown here.
 */
final class SmmPanelView extends ScrollView {
    private static final int OUT_DONE = 1;
    private static final int OUT_NO_BALANCE = 2;
    private static final int OUT_BALANCE_ERROR = 3;
    private static final int MAX_BATCH = 100;

    private static final String SEC_NEW = "new";
    private static final String SEC_MASS = "mass";
    private static final String SEC_HISTORY = "history";
    private static final int MAX_HISTORY = 100;
    private static final int MAX_SYNC = 40;

    private static final int VIOLET = Color.parseColor("#8B5CF6");

    /** A platform shown in the grid and the category list: logo, brand colours and words that identify it in a service name. */
    private static final class Plat {
        final String key;
        final String name;
        final int bg;
        final int fg;
        final int icon;
        final String[] words;

        Plat(String key, String name, String bg, String fg, int icon, String... words) {
            this.key = key;
            this.name = name;
            this.bg = Color.parseColor(bg);
            this.fg = Color.parseColor(fg);
            this.icon = icon;
            this.words = words;
        }
    }

    private static final Plat[] PLATFORMS = {
            new Plat("facebook", "Facebook", "#1877F2", "#FFFFFF", R.drawable.ic_p_facebook, "facebook", " fb "),
            new Plat("instagram", "Instagram", "#E1306C", "#FFFFFF", R.drawable.ic_p_instagram, "instagram", "insta "),
            new Plat("youtube", "YouTube", "#FF0000", "#FFFFFF", R.drawable.ic_p_youtube, "youtube", " yt "),
            new Plat("tiktok", "TikTok", "#111827", "#FFFFFF", R.drawable.ic_p_tiktok, "tiktok", "tik tok"),
            new Plat("telegram", "Telegram", "#229ED9", "#FFFFFF", R.drawable.ic_p_telegram, "telegram"),
            new Plat("twitter", "X / Twitter", "#111827", "#FFFFFF", R.drawable.ic_p_x, "twitter", "tweet"),
            new Plat("whatsapp", "WhatsApp", "#25D366", "#FFFFFF", R.drawable.ic_p_whatsapp, "whatsapp"),
            new Plat("spotify", "Spotify", "#1DB954", "#FFFFFF", R.drawable.ic_p_spotify, "spotify"),
            new Plat("linkedin", "LinkedIn", "#0A66C2", "#FFFFFF", R.drawable.ic_p_linkedin, "linkedin"),
            new Plat("snapchat", "Snapchat", "#FFFC00", "#111827", R.drawable.ic_p_snapchat, "snapchat"),
            new Plat("discord", "Discord", "#5865F2", "#FFFFFF", R.drawable.ic_p_discord, "discord"),
            new Plat("threads", "Threads", "#111827", "#FFFFFF", R.drawable.ic_p_threads, "threads"),
            new Plat("kick", "Kick", "#53FC18", "#111827", R.drawable.ic_p_kick, " kick"),
            new Plat("shopee", "Shopee", "#EE4D2D", "#FFFFFF", R.drawable.ic_p_shopee, "shopee"),
            new Plat("pinterest", "Pinterest", "#E60023", "#FFFFFF", R.drawable.ic_p_pinterest, "pinterest"),
            new Plat("reddit", "Reddit", "#FF4500", "#FFFFFF", R.drawable.ic_p_reddit, "reddit"),
            new Plat("twitch", "Twitch", "#9146FF", "#FFFFFF", R.drawable.ic_p_twitch, "twitch"),
            new Plat("other", "Other", "#6366F1", "#FFFFFF", R.drawable.ic_globe),
    };

    /** Chooses one entry from a list; called with the chosen index. */
    interface Pick {
        void on(int index);
    }

    /** A scroll area that wraps its content up to a maximum height and keeps scroll gestures to itself. */
    private static final class MaxScroll extends ScrollView {
        private final int maxPx;

        MaxScroll(Context c, int maxPx) {
            super(c);
            this.maxPx = maxPx;
            setVerticalScrollBarEnabled(false);
        }

        @Override
        protected void onMeasure(int w, int h) {
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(maxPx, MeasureSpec.AT_MOST));
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(canScrollVertically(-1) || canScrollVertically(1));
            }
            return super.dispatchTouchEvent(e);
        }
    }

    /** A field that opens a list right under it, like a web dropdown. */
    private final class Dropdown {
        final LinearLayout root = new LinearLayout(host);
        final LinearLayout header = new LinearLayout(host);
        final LinearLayout slot = new LinearLayout(host);
        final ImageView caret;
        final MaxScroll scroll;
        final LinearLayout list = new LinearLayout(host);
        final Runnable onOpen;
        boolean open;

        Dropdown(Runnable onOpen) {
            this.onOpen = onOpen;
            root.setOrientation(LinearLayout.VERTICAL);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setClickable(true);
            header.setMinimumHeight(Ui.dp(host, 52.0f));
            header.setPadding(Ui.dp(host, 12.0f), Ui.dp(host, 6.0f), Ui.dp(host, 10.0f), Ui.dp(host, 6.0f));
            slot.setOrientation(LinearLayout.HORIZONTAL);
            slot.setGravity(Gravity.CENTER_VERTICAL);
            header.addView(slot, new LinearLayout.LayoutParams(0, -2, 1.0f));
            caret = iconView(R.drawable.ic_chevron_down, 22, Ui.color(host, R.color.muted));
            header.addView(caret, new LinearLayout.LayoutParams(Ui.dp(host, 22.0f), Ui.dp(host, 22.0f)));
            root.addView(header, new LinearLayout.LayoutParams(-1, -2));

            list.setOrientation(LinearLayout.VERTICAL);
            scroll = new MaxScroll(host, Ui.dp(host, 300.0f));
            scroll.addView(list);
            GradientDrawable border = Ui.shape(Ui.color(host, R.color.surface), Ui.dp(host, 12.0f));
            border.setStroke(Ui.dp(host, 1.0f), Ui.color(host, R.color.outline_strong));
            scroll.setBackground(border);
            scroll.setVisibility(GONE);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
            sp.topMargin = Ui.dp(host, 6.0f);
            root.addView(scroll, sp);
            header.setOnClickListener(v -> setOpen(!open));
            paint();
        }

        void setOpen(boolean on) {
            if (on && onOpen != null) {
                onOpen.run();
            }
            open = on;
            scroll.setVisibility(on ? VISIBLE : GONE);
            caret.setRotation(on ? 180.0f : 0.0f);
            paint();
        }

        private void paint() {
            GradientDrawable bg = Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 12.0f));
            if (open) {
                bg.setStroke(Ui.dp(host, 2.0f), Ui.color(host, R.color.primary));
            }
            header.setBackground(bg);
        }

        void content(View v) {
            slot.removeAllViews();
            slot.addView(v, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private final Activity host;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LinearLayout content;

    private List<SmmStore.Panel> panels = new ArrayList<>();
    private List<SmmStore.Service> services = new ArrayList<>();
    private SmmStore.Panel panel;
    private SmmStore.Service service;
    private String platformKey = "";
    private boolean placing;
    private boolean checkingBalance;
    private boolean refreshing;
    private boolean syncing;
    private boolean showBdt;
    private boolean balanceHidden;
    private ImageView eyeBtn;
    private String balanceRaw;
    private String balanceError;
    private String balanceCur = "USD";
    private double balanceValue = Double.NaN;
    private double spentSum;
    private int ordersCount;
    private String section = SEC_NEW;

    private TextView panelPick;
    private TextView noPanelText;
    private TextView panelNameText;
    private TextView heroAmount;
    private TextView heroHint;
    private TextView heroRefresh;
    private TextView curToggle;
    private TextView spentText;
    private TextView ordersText;
    private LinearLayout platformCard;
    private LinearLayout platformBox;
    private TextView segNew;
    private TextView segMass;
    private TextView segHistory;
    private LinearLayout orderPane;
    private LinearLayout historyPane;
    private TextView noServiceText;
    private LinearLayout formBody;
    private TextView categoryLabel;
    /** True when the Bangladeshi own service is picked: a link is taken and started in a Work Place. */
    private boolean ownMode;
    private LinearLayout apiBox;
    private TextView serverLine;
    private TextView pagesRow;
    /** Shows the Work Place own-service links are saved to; tap to choose another. */
    private TextView placeRow;
    /** Own-server orders waiting to be worked on, listed right here in own-service mode. */
    /** Pages the next run dialog starts with (the order's quantity); 0 means all pages. */
    private int wantedPages;
    /** How many pages the own-service run opens at the same time. */
    private int ownAtOnce = 1;

    private Dropdown categoryDd;
    private Dropdown serviceDd;
    private LinearLayout formRest;
    private TextView linksLabel;
    private EditText linksField;
    /** How many pages to open for the link(s) typed here. Empty means all the pages the server has. */
    private TextView linkCount;
    private EditText qtyField;
    private TextView rangeText;
    private EditText phoneField;
    private TextView placeBtn;
    private LinearLayout resultCard;
    private TextView historyRefreshBtn;
    private LinearLayout historyList;
    private TextView historyEmpty;

    SmmPanelView(Activity host) {
        super(host);
        this.host = host;
        setBackgroundColor(Ui.color(host, R.color.bg));
        setVerticalScrollBarEnabled(false);
        setFillViewport(true);

        content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        int side = Ui.dp(host, 16.0f);
        content.setPadding(side, Ui.dp(host, 12.0f), side, Ui.dp(host, 32.0f));
        addView(content, new ScrollView.LayoutParams(-1, -2));

        panelPick = pickerRow();
        panelPick.setOnClickListener(v -> openPanelPicker());
        content.addView(panelPick, lp(-1, -2, 0, 0, 0, 12));
        noPanelText = CardUi.label(host, s(R.string.smm_no_panels_yet), 14.0f, R.color.muted, false);
        content.addView(noPanelText, lp(-1, -2, 0, 0, 0, 12));

        // The panel and balance cards are removed. Their widgets are still built so the order checks keep working.
        buildStats();

        platformCard = new LinearLayout(host);
        platformCard.setOrientation(LinearLayout.VERTICAL);
        platformCard.setBackground(Ui.card(host, 20.0f));
        int pp = Ui.dp(host, 12.0f);
        platformCard.setPadding(pp, pp, pp, pp);
        platformCard.setVisibility(GONE);
        platformBox = new LinearLayout(host);
        platformBox.setOrientation(LinearLayout.VERTICAL);
        platformCard.addView(platformBox);
        content.addView(platformCard, lp(-1, -2, 0, 0, 0, 12));

        content.addView(buildSegments(), lp(-1, -2, 0, 0, 0, 12));
        orderPane = buildOrderPane();
        content.addView(orderPane, lp(-1, -2, 0, 0, 0, 0));
        historyPane = buildHistoryPane();
        content.addView(historyPane, lp(-1, -2, 0, 0, 0, 0));

        balanceHidden = SmmStore.balanceHidden(host);
        select(SEC_NEW);
    }

    /** Called each time the Panel section is shown: reloads panels, services, balance and history. */
    void activate() {
        panels = SmmStore.panels(host);
        if (panels.isEmpty()) {
            panel = null;
            service = null;
            services = new ArrayList<>();
        } else {
            int idx = 0;
            if (panel != null) {
                for (int i = 0; i < panels.size(); i++) {
                    if (panels.get(i).id.equals(panel.id)) {
                        idx = i;
                    }
                }
            }
            boolean changed = panel == null || !panels.get(idx).id.equals(panel.id);
            panel = panels.get(idx);
            if (changed) {
                balanceRaw = null;
                balanceError = null;
                balanceValue = Double.NaN;
            }
            loadServices();
        }
        renderPlatforms();
        bindHeaders();
        refresh();
        refreshStats();
        fetchBalance();
        renderHistory();
    }

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow()) {
                return;
            }
            if (isShown() && !host.isFinishing()) {
                fetchBalance(true);
                if (historyPane != null && historyPane.getVisibility() == VISIBLE) {
                    refreshStatuses(true);
                }
            }
            ui.postDelayed(this, 5000L);
        }
    };

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ui.removeCallbacks(ticker);
        ui.postDelayed(ticker, 5000L);
        SmmWatch.schedule(host);
    }

    @Override
    protected void onDetachedFromWindow() {
        ui.removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    // ---------- small builders ----------

    private ImageView iconView(int res, int sizeDp, int color) {
        ImageView v = new ImageView(host);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    private static int blend(int accent, int base, float t) {
        int r = Math.round(Color.red(accent) * t + Color.red(base) * (1 - t));
        int g = Math.round(Color.green(accent) * t + Color.green(base) * (1 - t));
        int b = Math.round(Color.blue(accent) * t + Color.blue(base) * (1 - t));
        return Color.rgb(r, g, b);
    }

    /** Flat fill in the given colour (the app uses solid colours, not gradients). */
    private GradientDrawable gradient(int from, int to, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(from);
        g.setCornerRadius(Ui.dp(host, radiusDp));
        return g;
    }

    /** A rounded square with a white glyph on a two-colour gradient. */
    private View glyphTile(int icon, int from, int to, int sizeDp, float radiusDp, int iconDp, int iconColor) {
        FrameLayout tile = new FrameLayout(host);
        tile.setBackground(gradient(from, to, radiusDp));
        ImageView iv = iconView(icon, iconDp, iconColor);
        tile.addView(iv, new FrameLayout.LayoutParams(Ui.dp(host, iconDp), Ui.dp(host, iconDp), Gravity.CENTER));
        tile.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(host, sizeDp), Ui.dp(host, sizeDp)));
        return tile;
    }

    private View platTile(Plat p, int sizeDp, float radiusDp, int iconDp) {
        return glyphTile(p.icon, blend(Color.WHITE, p.bg, 0.16f), p.bg, sizeDp, radiusDp, iconDp, p.fg);
    }

    private TextView pickerRow() {
        TextView t = Ui.text(host, "", 15.0f, R.color.text, true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(host, 14.0f);
        t.setPadding(pad, 0, pad, 0);
        t.setMinHeight(Ui.dp(host, 52.0f));
        t.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 14.0f)));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setCompoundDrawablesWithIntrinsicBounds(0, 0, android.R.drawable.arrow_down_float, 0);
        t.setCompoundDrawablePadding(Ui.dp(host, 8.0f));
        t.setClickable(true);
        return t;
    }

    // ---------- stats ----------

    /** Two rows of two stat cards: panel, balance, total spent, orders. */
    private LinearLayout buildStats() {
        LinearLayout grid = new LinearLayout(host);
        grid.setOrientation(LinearLayout.VERTICAL);

        panelNameText = statValue();
        LinearLayout panelCard = statCard(R.drawable.ic_s_user, "#3B82F6", "#6366F1", panelNameText,
                statLabel(s(R.string.smm_stat_panel)), null);

        heroAmount = statValue();
        heroAmount.setEllipsize(null);
        heroAmount.setTextSize(16.0f);
        heroHint = statLabel("");
        heroRefresh = Ui.textButton(host, "↻", R.color.primary);
        heroRefresh.setPadding(0, 0, 0, 0);
        heroRefresh.setMinHeight(0);
        heroRefresh.setMinimumHeight(0);
        heroRefresh.setOnClickListener(v -> fetchBalance());
        curToggle = Ui.pill(host, "USD", R.color.success_soft, R.color.success);
        curToggle.setClickable(true);
        curToggle.setOnClickListener(v -> {
            showBdt = !showBdt;
            showBalance();
        });
        LinearLayout actions = new LinearLayout(host);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setGravity(Gravity.CENTER_HORIZONTAL);
        actions.addView(curToggle, new LinearLayout.LayoutParams(-2, -2));
        eyeBtn = iconView(R.drawable.ic_s_eye, 20, Ui.color(host, R.color.muted));
        eyeBtn.setPadding(Ui.dp(host, 4.0f), Ui.dp(host, 4.0f), Ui.dp(host, 4.0f), Ui.dp(host, 4.0f));
        eyeBtn.setClickable(true);
        eyeBtn.setContentDescription(s(R.string.smm_balance_label));
        eyeBtn.setOnClickListener(v -> {
            balanceHidden = !balanceHidden;
            SmmStore.setBalanceHidden(host, balanceHidden);
            showBalance();
        });
        LinearLayout tools = new LinearLayout(host);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.addView(eyeBtn, new LinearLayout.LayoutParams(Ui.dp(host, 28.0f), Ui.dp(host, 28.0f)));
        actions.addView(tools, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout balanceCard = statCard(R.drawable.ic_s_wallet, "#10B981", "#059669", heroAmount, heroHint, actions);

        spentText = statValue();
        ordersText = statValue();

        LinearLayout row1 = new LinearLayout(host);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pw = weight(0, 5);
        pw.weight = 0.8f;
        LinearLayout.LayoutParams bw = weight(5, 0);
        bw.weight = 1.2f;
        row1.addView(panelCard, pw);
        row1.addView(balanceCard, bw);
        grid.addView(row1, lp(-1, -2, 0, 0, 0, 0));
        return grid;
    }

    private TextView statValue() {
        TextView t = Ui.text(host, "—", 17.0f, R.color.text, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private TextView statLabel(String text) {
        TextView t = Ui.text(host, text, 12.0f, R.color.muted, false);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private LinearLayout statCard(int icon, String from, String to, TextView value, TextView label, View right) {
        int a = Color.parseColor(from);
        int b = Color.parseColor(to);
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int surface = Ui.color(host, R.color.surface);
        GradientDrawable bg = Ui.shape(surface, Ui.dp(host, 14.0f));
        bg.setStroke(Math.max(1, Ui.dp(host, 1.0f)), Ui.color(host, R.color.outline));
        card.setBackground(bg);
        int pad = Ui.dp(host, 12.0f);
        card.setPadding(pad, pad, pad, pad);
        card.setMinimumHeight(Ui.dp(host, 76.0f));

        card.addView(glyphTile(icon, a, b, 44, 14.0f, 24, Color.WHITE));

        LinearLayout col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_VERTICAL);
        col.addView(value);
        if (label != null) {
            col.addView(label);
        }
        LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        colParams.leftMargin = Ui.dp(host, 10.0f);
        card.addView(col, colParams);
        if (right != null) {
            card.addView(right);
        }
        return card;
    }

    // ---------- tabs ----------

    private LinearLayout buildSegments() {
        LinearLayout seg = new LinearLayout(host);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 16.0f)));
        seg.setPadding(Ui.dp(host, 4.0f), Ui.dp(host, 4.0f), Ui.dp(host, 4.0f), Ui.dp(host, 4.0f));
        segNew = segment(s(R.string.smm_tab_new));
        segMass = segment(s(R.string.smm_tab_mass));
        segHistory = segment(s(R.string.smm_tab_history));
        segNew.setOnClickListener(v -> select(SEC_NEW));
        segMass.setOnClickListener(v -> select(SEC_MASS));
        segHistory.setOnClickListener(v -> select(SEC_HISTORY));
        seg.addView(segNew, weight(0, 4));
        seg.addView(segMass, weight(0, 4));
        seg.addView(segHistory, weight(0, 0));
        return seg;
    }

    private TextView segment(String text) {
        TextView t = Ui.text(host, text, 13.0f, R.color.muted, true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(Ui.dp(host, 4.0f), Ui.dp(host, 11.0f), Ui.dp(host, 4.0f), Ui.dp(host, 11.0f));
        t.setClickable(true);
        return t;
    }

    private boolean mass() {
        return SEC_MASS.equals(section);
    }

    private void select(String which) {
        section = which;
        boolean history = SEC_HISTORY.equals(which);
        style(segNew, SEC_NEW.equals(which));
        style(segMass, SEC_MASS.equals(which));
        style(segHistory, history);
        if (orderPane != null) {
            orderPane.setVisibility(history ? GONE : VISIBLE);
        }
        if (historyPane != null) {
            historyPane.setVisibility(history ? VISIBLE : GONE);
        }
        if (history) {
            renderHistory();
        } else {
            applyMode();
            refresh();
        }
    }

    private void style(TextView t, boolean on) {
        t.setTextColor(on ? Color.WHITE : Ui.color(host, R.color.muted));
        t.setBackground(on
                ? gradient(Ui.color(host, R.color.primary), blend(VIOLET, Ui.color(host, R.color.primary), 0.6f), 12.0f)
                : Ui.shape(0, Ui.dp(host, 12.0f)));
    }

    /** New Order takes one link on one line; Mass Order takes many, one per line. */
    private void applyMode() {
        if (linksField == null) {
            return;
        }
        boolean many = mass();
        linksLabel.setText(many ? s(R.string.smm_field_links) : s(R.string.smm_field_link));
        linksField.setHint(many ? s(R.string.smm_links_hint) : "https://");
        if (many) {
            linksField.setSingleLine(false);
            linksField.setMinLines(4);
            linksField.setGravity(Gravity.TOP);
            linksField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_VARIATION_URI);
        } else {
            linksField.setMinLines(1);
            linksField.setSingleLine(true);
            linksField.setGravity(Gravity.CENTER_VERTICAL);
            linksField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        }
    }

    // ---------- order form ----------

    private LinearLayout buildOrderPane() {
        LinearLayout pane = new LinearLayout(host);
        pane.setOrientation(LinearLayout.VERTICAL);

        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(host, 20.0f));
        int pad = Ui.dp(host, 16.0f);
        card.setPadding(pad, pad, pad, pad);

        noServiceText = CardUi.label(host, s(R.string.smm_no_services_yet), 14.0f, R.color.muted, false);
        card.addView(noServiceText);

        formBody = new LinearLayout(host);
        formBody.setOrientation(LinearLayout.VERTICAL);

        categoryLabel = fieldLabel(s(R.string.smm_field_category));
        formBody.addView(categoryLabel, lp(-1, -2, 0, 14, 0, 6));
        categoryDd = new Dropdown(() -> {
            serviceDd.setOpen(false);
            buildCategoryList();
        });
        formBody.addView(categoryDd.root, lp(-1, -2, 0, 0, 0, 0));

        formBody.addView(fieldLabel(s(R.string.smm_field_service)), lp(-1, -2, 0, 14, 0, 6));
        serviceDd = new Dropdown(this::buildServiceList);
        formBody.addView(serviceDd.root, lp(-1, -2, 0, 0, 0, 0));

        formRest = new LinearLayout(host);
        formRest.setOrientation(LinearLayout.VERTICAL);

        serverLine = CardUi.label(host, "\u2713  Server selected", 14.0f, R.color.primary_text, true);
        serverLine.setGravity(Gravity.CENTER);
        serverLine.setPadding(Ui.dp(host, 12.0f), Ui.dp(host, 12.0f), Ui.dp(host, 12.0f), Ui.dp(host, 12.0f));
        serverLine.setBackground(Ui.shape(Ui.color(host, R.color.primary_soft), Ui.dp(host, 10.0f)));
        formRest.addView(serverLine, lp(-1, -2, 0, 14, 0, 0));
        placeRow = CardUi.label(host, "", 14.0f, R.color.text, true);
        placeRow.setPadding(Ui.dp(host, 12.0f), Ui.dp(host, 12.0f), Ui.dp(host, 12.0f), Ui.dp(host, 12.0f));
        placeRow.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 10.0f)));
        placeRow.setOnClickListener(v -> pickWorkPlace());
        formRest.addView(placeRow, lp(-1, -2, 0, 10, 0, 0));
        pagesRow = CardUi.label(host, "", 14.0f, R.color.text, true);
        pagesRow.setPadding(Ui.dp(host, 12.0f), Ui.dp(host, 12.0f), Ui.dp(host, 12.0f), Ui.dp(host, 12.0f));
        pagesRow.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 10.0f)));
        pagesRow.setOnClickListener(v -> pickAtOnce());
        formRest.addView(pagesRow, lp(-1, -2, 0, 10, 0, 0));

        linksLabel = fieldLabel(s(R.string.smm_field_link));
        formRest.addView(linksLabel, lp(-1, -2, 0, 14, 0, 6));
        linksField = field("https://");
        linksField.setSingleLine(false);
        linksField.setMaxLines(6);
        linksField.addTextChangedListener(watcher(this::refresh));
        linksField.addTextChangedListener(watcher(this::rebuildLinkBoxes));
        // Holds the text of all link boxes (one link per line). The boxes below are what the user edits.
        linksField.setVisibility(View.GONE);
        formRest.addView(linksField, lp(-1, -2, 0, 0, 0, 0));

        linkBoxes = new LinearLayout(host);
        linkBoxes.setOrientation(LinearLayout.VERTICAL);
        formRest.addView(linkBoxes, lp(-1, -2, 0, 6, 0, 0));
        // "+" sits below the link boxes, the same width and height as one box, and adds another link box.
        TextView plusBtn = new TextView(host);
        plusBtn.setText("+  Add link");
        plusBtn.setGravity(Gravity.CENTER);
        plusBtn.setTextSize(15.0f);
        plusBtn.setTextColor(Ui.color(host, R.color.primary_text));
        plusBtn.setBackground(Ui.shape(Ui.color(host, R.color.primary_soft), Ui.dp(host, 8.0f)));
        plusBtn.setPadding(Ui.dp(host, 10.0f), Ui.dp(host, 6.0f), Ui.dp(host, 10.0f), Ui.dp(host, 6.0f));
        plusBtn.setOnClickListener(v -> addLinkBox());
        formRest.addView(plusBtn, lp(-1, Ui.dp(host, 40.0f), 0, 0, 0, 0));
        rebuildLinkBoxes();
        linkCount = CardUi.label(host, "", 12.0f, R.color.muted, false);
        formRest.addView(linkCount, lp(-1, -2, 0, 6, 0, 0));

        formRest.addView(fieldLabel(s(R.string.smm_field_qty)), lp(-1, -2, 0, 10, 0, 6));
        qtyField = field("");
        qtyField.setInputType(InputType.TYPE_CLASS_NUMBER);
        qtyField.addTextChangedListener(watcher(this::refresh));
        apiBox = new LinearLayout(host);
        apiBox.setOrientation(LinearLayout.VERTICAL);
        apiBox.addView(qtyField, lp(-1, -2, 0, 0, 0, 0));
        rangeText = CardUi.label(host, "", 12.0f, R.color.muted, false);
        apiBox.addView(rangeText, lp(-1, -2, 0, 6, 0, 0));

        apiBox.addView(fieldLabel(s(R.string.smm_field_phone)), lp(-1, -2, 0, 10, 0, 6));
        phoneField = field(s(R.string.smm_phone_optional));
        phoneField.setInputType(InputType.TYPE_CLASS_PHONE);
        apiBox.addView(phoneField, lp(-1, -2, 0, 0, 0, 0));
        formRest.addView(apiBox);

        placeBtn = Ui.primaryButton(host, s(R.string.smm_submit), R.color.primary);
        placeBtn.setTextColor(Color.WHITE);
        placeBtn.setBackground(Ui.ripple(host,
                gradient(Ui.color(host, R.color.primary), blend(VIOLET, Ui.color(host, R.color.primary), 0.6f), 16.0f), 16.0f));
        placeBtn.setOnClickListener(v -> placeOrder());
        formRest.addView(placeBtn, lp(-1, -2, 0, 18, 0, 0));
        formBody.addView(formRest);
        card.addView(formBody);
        pane.addView(card);

        resultCard = new LinearLayout(host);
        resultCard.setOrientation(LinearLayout.VERTICAL);
        resultCard.setVisibility(GONE);
        pane.addView(resultCard, lp(-1, -2, 0, 12, 0, 0));
        return pane;
    }

    private TextView fieldLabel(String text) {
        return Ui.text(host, text, 14.0f, R.color.text, true);
    }

    private LinearLayout buildHistoryPane() {
        LinearLayout pane = new LinearLayout(host);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setVisibility(GONE);

        historyRefreshBtn = Ui.tonalButton(host, s(R.string.smm_refresh));
        historyRefreshBtn.setOnClickListener(v -> refreshStatuses(false));
        pane.addView(historyRefreshBtn, lp(-1, -2, 0, 0, 0, 12));

        historyList = new LinearLayout(host);
        historyList.setOrientation(LinearLayout.VERTICAL);
        pane.addView(historyList, lp(-1, -2, 0, 0, 0, 0));
        historyEmpty = CardUi.label(host, s(R.string.smm_no_orders), 14.0f, R.color.muted, false);
        pane.addView(historyEmpty, lp(-1, -2, 0, 12, 0, 0));
        return pane;
    }

    // ---------- platform grid and category ----------

    private static String platformOf(String name) {
        String n = " " + name.toLowerCase(Locale.US) + " ";
        for (Plat p : PLATFORMS) {
            for (String w : p.words) {
                if (n.contains(w)) {
                    return p.key;
                }
            }
        }
        return "other";
    }

    private static Plat plat(String key) {
        for (Plat p : PLATFORMS) {
            if (p.key.equals(key)) {
                return p;
            }
        }
        return PLATFORMS[PLATFORMS.length - 1];
    }

    private List<SmmStore.Service> filtered() {
        List<SmmStore.Service> out = new ArrayList<>();
        String q = "";
        for (SmmStore.Service x : services) {
            if (!platformKey.isEmpty() && !platformOf(x.name).equals(platformKey)) {
                continue;
            }
            if (!q.isEmpty() && !x.name.toLowerCase(Locale.US).contains(q) && !x.serviceId.contains(q)) {
                continue;
            }
            out.add(x);
        }
        return out;
    }

    /** Platforms that at least one added service belongs to, in grid order. */
    private List<String> presentPlatforms() {
        List<String> present = new ArrayList<>();
        for (Plat p : PLATFORMS) {
            for (SmmStore.Service x : services) {
                if (platformOf(x.name).equals(p.key)) {
                    present.add(p.key);
                    break;
                }
            }
        }
        return present;
    }

    /** Builds the grid from the platforms your services belong to; hidden when there is nothing to choose between. */
    private void renderPlatforms() {
        platformBox.removeAllViews();
        List<String> present = presentPlatforms();
        if (!platformKey.isEmpty() && !present.contains(platformKey)) {
            platformKey = "";
        }
        categoryLabel.setVisibility(present.isEmpty() ? GONE : VISIBLE);
        categoryDd.root.setVisibility(present.isEmpty() ? GONE : VISIBLE);
        if (present.size() < 2) {
            platformCard.setVisibility(GONE);
            return;
        }
        platformCard.setVisibility(VISIBLE);
        List<String> keys = new ArrayList<>();
        keys.add("");
        keys.addAll(present);
        LinearLayout row = null;
        for (int i = 0; i < keys.size(); i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(host);
                row.setOrientation(LinearLayout.HORIZONTAL);
                platformBox.addView(row, lp(-1, -2, 0, i == 0 ? 0 : 6, 0, 0));
            }
            row.addView(platformCell(keys.get(i)), weight(i % 4 == 0 ? 0 : 4, 0));
        }
        int rest = (4 - keys.size() % 4) % 4;
        for (int i = 0; i < rest && row != null; i++) {
            row.addView(new View(host), weight(4, 0));
        }
    }

    private View platformCell(final String key) {
        boolean all = key.isEmpty();
        Plat p = all ? null : plat(key);
        boolean on = platformKey.equals(key);
        LinearLayout cell = new LinearLayout(host);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setClickable(true);
        int pad = Ui.dp(host, 6.0f);
        cell.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = Ui.shape(on ? Ui.color(host, R.color.primary_soft) : 0, Ui.dp(host, 14.0f));
        if (on) {
            bg.setStroke(Ui.dp(host, 2.0f), Ui.color(host, R.color.primary));
        }
        cell.setBackground(Ui.ripple(host, bg, 14.0f));

        View tile = all
                ? glyphTile(R.drawable.ic_s_apps, Ui.color(host, R.color.primary), VIOLET, 48, 14.0f, 26, Color.WHITE)
                : platTile(p, 48, 14.0f, 26);
        cell.addView(tile);
        TextView name = Ui.text(host, all ? s(R.string.smm_all) : p.name, 11.0f, on ? R.color.primary_text : R.color.muted, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = Ui.dp(host, 4.0f);
        cell.addView(name, np);
        cell.setOnClickListener(v -> chooseCategory(platformKey.equals(key) ? "" : key));
        return cell;
    }

    private void chooseCategory(String key) {
        platformKey = key;
        if (service != null && !platformKey.isEmpty() && !platformOf(service.name).equals(platformKey)) {
            service = null;
        }
        clearResult();
        renderPlatforms();
        categoryDd.setOpen(false);
        serviceDd.setOpen(false);
        bindHeaders();
        refresh();
    }

    private void buildCategoryList() {
        categoryDd.list.removeAllViews();
        List<String> keys = new ArrayList<>();
        keys.add("");
        keys.addAll(presentPlatforms());
        for (final String key : keys) {
            boolean on = platformKey.equals(key);
            LinearLayout row = new LinearLayout(host);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClickable(true);
            int pad = Ui.dp(host, 10.0f);
            row.setPadding(pad, pad, pad, pad);
            if (on) {
                row.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 10.0f)));
            }
            row.addView(categoryLine(key));
            row.setOnClickListener(v -> chooseCategory(key));
            categoryDd.list.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    /** Logo and name for one category, used in the field and in its list. */
    private View categoryLine(String key) {
        LinearLayout line = new LinearLayout(host);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        boolean all = key.isEmpty();
        View tile = all
                ? glyphTile(R.drawable.ic_s_apps, Ui.color(host, R.color.primary), VIOLET, 30, 9.0f, 18, Color.WHITE)
                : platTile(plat(key), 30, 9.0f, 18);
        line.addView(tile);
        TextView name = Ui.text(host, all ? s(R.string.smm_all_categories) : plat(key).name, 15.0f, R.color.text, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1.0f);
        np.leftMargin = Ui.dp(host, 10.0f);
        line.addView(name, np);
        return line;
    }

    // ---------- service dropdown ----------

    private void bindHeaders() {
        if (categoryDd == null) {
            return;
        }
        categoryDd.content(categoryLine(platformKey));
        if (ownMode) {
            serviceDd.content(Ui.text(host, "\uD83C\uDDE7\uD83C\uDDE9  Bangladeshi own service (non-drop)", 15.0f, R.color.text, true));
        } else if (service == null) {
            TextView hint = Ui.text(host, s(R.string.smm_pick_service), 15.0f, R.color.muted, false);
            serviceDd.content(hint);
        } else {
            serviceDd.content(serviceLine(service));
        }
    }

    /** The purple ID badge followed by the service name. */
    private View serviceLine(SmmStore.Service x) {
        LinearLayout line = new LinearLayout(host);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(Ui.pill(host, x.serviceId, R.color.primary, R.color.on_primary));
        TextView name = Ui.text(host, x.name, 15.0f, R.color.text, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1.0f);
        np.leftMargin = Ui.dp(host, 10.0f);
        line.addView(name, np);
        return line;
    }

    /** First entry in the service list: the Bangladeshi own service, which takes a link and starts it. */
    private View ownServiceRow() {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setClickable(true);
        int pad = Ui.dp(host, 12.0f);
        row.setPadding(pad, pad, pad, pad);
        if (ownMode) {
            row.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 10.0f)));
        }
        row.addView(Ui.text(host, "\uD83C\uDDE7\uD83C\uDDE9  Bangladeshi own service (non-drop)", 14.0f, R.color.text, true));
        row.addView(CardUi.label(host, "Paste a link and start", 12.0f, R.color.muted, false),
                lp(-1, -2, 0, 4, 0, 0));
        row.setOnClickListener(v -> {
            ownMode = true;
            service = null;
            clearResult();
            serviceDd.setOpen(false);
            bindHeaders();
            refresh();
        });
        return row;
    }

    private void buildServiceList() {
        categoryDd.setOpen(false);
        serviceDd.list.removeAllViews();
        serviceDd.list.addView(ownServiceRow());
        serviceDd.list.addView(Ui.divider(host));
        List<SmmStore.Service> shown = filtered();
        if (shown.isEmpty()) {
            serviceDd.list.addView(CardUi.label(host, s(R.string.smm_no_match), 14.0f, R.color.muted, false), lp(-1, -2, 12, 14, 12, 14));
            return;
        }
        for (int i = 0; i < shown.size(); i++) {
            final SmmStore.Service x = shown.get(i);
            boolean on = service != null && service.id.equals(x.id);
            LinearLayout row = new LinearLayout(host);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setClickable(true);
            int pad = Ui.dp(host, 12.0f);
            row.setPadding(pad, pad, pad, pad);
            if (on) {
                row.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 10.0f)));
            }
            LinearLayout top = new LinearLayout(host);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.addView(Ui.pill(host, x.serviceId, R.color.primary, R.color.on_primary));
            TextView name = Ui.text(host, x.name, 14.0f, R.color.text, true);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1.0f);
            np.leftMargin = Ui.dp(host, 8.0f);
            top.addView(name, np);
            row.addView(top);
            String info = s(R.string.smm_per_1000, x.price);
            if (x.min > 0 || x.max > 0) {
                info += "  ·  " + s(R.string.smm_min_max, String.valueOf(x.min > 0 ? x.min : 1), x.max > 0 ? String.valueOf(x.max) : "-");
            }
            row.addView(CardUi.label(host, info, 12.0f, R.color.muted, false), lp(-1, -2, 0, 6, 0, 0));
            row.setOnClickListener(v -> {
                service = x;
                ownMode = false;
                clearResult();
                serviceDd.setOpen(false);
                bindHeaders();
                refresh();
            });
            serviceDd.list.addView(row, new LinearLayout.LayoutParams(-1, -2));
            if (i < shown.size() - 1) {
                serviceDd.list.addView(Ui.divider(host));
            }
        }
    }

    private void openPanelPicker() {
        List<String> labels = new ArrayList<>();
        int selected = 0;
        for (int i = 0; i < panels.size(); i++) {
            labels.add(panels.get(i).name);
            if (panel != null && panels.get(i).id.equals(panel.id)) {
                selected = i;
            }
        }
        openPicker(s(R.string.smm_pick_panel), labels, selected, idx -> {
            if (idx < 0 || idx >= panels.size()) {
                return;
            }
            SmmStore.Panel chosen = panels.get(idx);
            if (panel != null && chosen.id.equals(panel.id)) {
                return;
            }
            panel = chosen;
            service = null;
            platformKey = "";
            balanceRaw = null;
            balanceError = null;
            balanceValue = Double.NaN;
            loadServices();
            clearResult();
            renderPlatforms();
            bindHeaders();
            refresh();
            refreshStats();
            fetchBalance();
                renderHistory();
        });
    }

    private void openPicker(String title, List<String> labels, int selected, final Pick pick) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 20.0f);
        box.setPadding(pad, pad, pad, Ui.dp(host, 28.0f));
        box.addView(Ui.text(host, title, 18.0f, R.color.text, true), lp(-1, -2, 0, 0, 0, 10));

        LinearLayout list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < labels.size(); i++) {
            final int idx = i;
            boolean on = i == selected;
            TextView row = Ui.text(host, labels.get(i), 16.0f, on ? R.color.primary_text : R.color.text, on);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(Ui.dp(host, 52.0f));
            row.setPadding(Ui.dp(host, 4.0f), 0, Ui.dp(host, 4.0f), 0);
            row.setClickable(true);
            if (on) {
                row.setCompoundDrawablesWithIntrinsicBounds(0, 0, android.R.drawable.checkbox_on_background, 0);
            }
            row.setOnClickListener(v -> {
                if (holder[0] != null) {
                    holder[0].dismiss();
                }
                pick.on(idx);
            });
            list.addView(row);
            list.addView(Ui.divider(host));
        }
        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list);
        int maxH = (int) (host.getResources().getDisplayMetrics().heightPixels * 0.55f);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, Math.min(maxH, Ui.dp(host, 56.0f) * Math.max(1, labels.size()))));
        holder[0] = Ui.sheet(host, box);
        holder[0].show();
    }

    // ---------- state ----------

    private void loadServices() {
        services = panel == null ? new ArrayList<>() : SmmStore.services(host, panel.id);
        if (service != null) {
            boolean found = false;
            for (SmmStore.Service x : services) {
                if (x.id.equals(service.id)) {
                    found = true;
                }
            }
            if (!found) {
                service = null;
            }
        }
    }

    /** Orders placed and what the panel charged for them. */
    private void refreshStats() {
        int count = 0;
        double spent = 0;
        for (SmmStore.Order o : SmmStore.orders(host)) {
            if (panel != null && !panel.id.equals(o.panelId)) {
                continue;
            }
            if (SmmStore.ORDERED.equals(o.status)) {
                count++;
                spent += parseDouble(o.charge, 0);
            }
        }
        ordersCount = count;
        spentSum = spent;
        ordersText.setText(String.format(Locale.US, "%,d", count));
        showSpent();
    }

    private void showSpent() {
        spentText.setText(money(spentSum));
    }

    /** Formats an amount in the panel's currency as USD or BDT, whichever is switched on. No taka sign is used. */
    private String money(double v) {
        double rate = SmmStore.usdRate(host);
        if (rate <= 0) {
            rate = 122.0;
        }
        boolean panelBdt = "BDT".equals(balanceCur);
        double usd = panelBdt ? v / rate : v;
        double bdt = panelBdt ? v : v * rate;
        if (showBdt) {
            return String.format(Locale.US, "%,.2f", bdt) + " BDT";
        }
        return "$ " + String.format(Locale.US, usd < 100 ? "%,.4f" : "%,.2f", usd);
    }

    private void refresh() {
        boolean has = !panels.isEmpty();
        noPanelText.setVisibility(has ? GONE : VISIBLE);
        panelPick.setVisibility(panels.size() > 1 ? VISIBLE : GONE);
        panelNameText.setText(panel == null ? "—" : panel.name);
        if (panel != null) {
            panelPick.setText(panel.name);
        }

        boolean hasSvc = !services.isEmpty();
        noServiceText.setVisibility(has && !hasSvc ? VISIBLE : GONE);
        formBody.setVisibility(has ? VISIBLE : GONE);
        ((View) noServiceText.getParent()).setVisibility(has ? VISIBLE : GONE);

        boolean picked = service != null || ownMode;
        formRest.setVisibility(picked ? VISIBLE : GONE);
        apiBox.setVisibility(service != null ? VISIBLE : GONE);
        serverLine.setVisibility(ownMode ? VISIBLE : GONE);
        List<Account> ownPages = ownAccounts();
        int pages = ownPages.size();
        int maxAt = Math.min(pages, 16);
        if (ownAtOnce < 1 || ownAtOnce > maxAt) {
            ownAtOnce = Math.max(1, Math.min(maxAt, Prefs.floatMax(host)));
        }
        // The Work Place and pages boxes are removed from the own-service section; the run dialog asks for pages and speed.
        placeRow.setVisibility(GONE);
        pagesRow.setVisibility(GONE);
        pagesRow.setText(pages == 0 ? "No pages found. Add a Facebook profile or page first."
                : "Pages: " + pages + "  (" + signedInCount(ownPages) + " signed in)\nOpen at once: " + ownAtOnce
                + "  \u00B7  tap to change");

        List<String> links = parseLinks(linksField.getText().toString());
        int count = links.size();
        if (!ownMode && mass() && count > 0) {
            linkCount.setText(s(R.string.smm_links_detected, count));
        } else if (!ownMode && !mass() && count > 1) {
            linkCount.setText(s(R.string.smm_use_mass));
        } else if (ownMode && count > 1) {
            linkCount.setText(count + " links will open together, side by side");
        } else {
            linkCount.setText("");
        }

        long q = parseLong(qtyField.getText().toString().trim(), -1);
        boolean qtyOk = service != null && qtyValid(service, q);
        boolean linksOk = ownMode ? count >= 1 : (mass() ? count > 0 : count == 1);
        if (service != null) {
            rangeText.setText(s(R.string.smm_min_max, String.valueOf(minOf(service)), service.max > 0 ? String.valueOf(service.max) : "-"));
        }
        boolean valid = picked && linksOk && !placing && (ownMode || qtyOk);
        placeBtn.setEnabled(valid);
        placeBtn.setAlpha(valid || placing ? 1.0f : 0.5f);
        if (ownMode) {
            placeBtn.setText(placing ? s(R.string.smm_placing) : (count > 1 ? "Start (" + count + " links)" : "Start"));
        } else {
            placeBtn.setText(placing ? s(R.string.smm_placing)
                    : (mass() && count > 1 ? s(R.string.smm_place_order_n, count) : s(R.string.smm_submit)));
        }
        showBalance();
    }

    /** The Work Place that own-service links are saved to: the chosen one, or the first place. */
    private WorkPlaceStore.WorkPlace currentPlace() {
        WorkPlaceStore.WorkPlace p = WorkPlaceStore.find(host, WorkPlaceStore.currentId(host));
        if (p == null) {
            p = WorkPlaceStore.all(host).get(0);
        }
        return p;
    }

    /**
     * Facebook pages the own-service run can open, counted as the Work Place always did: the pages of
     * each personal profile, plus pages that have no profile. Personal profiles themselves are not pages.
     */
    private List<Account> ownAccounts() {
        return OwnPages.list(host);
    }

    private static int signedInCount(List<Account> pages) {
        return OwnPages.signedInCount(pages);
    }

    /** Lets the user choose which Work Place own-service links go to. */
    private void pickWorkPlace() {
        final List<WorkPlaceStore.WorkPlace> places = WorkPlaceStore.all(host);
        List<String> labels = new ArrayList<>();
        int selected = 0;
        String currentId = currentPlace().id;
        for (int i = 0; i < places.size(); i++) {
            labels.add(places.get(i).name);
            if (places.get(i).id.equals(currentId)) {
                selected = i;
            }
        }
        openPicker("Work Place", labels, selected, index -> {
            WorkPlaceStore.setCurrent(host, places.get(index).id);
            refresh();
        });
    }

    /** Lets the user choose 1 to N: how many pages open at the same time. */
    private void pickAtOnce() {
        int max = Math.min(ownAccounts().size(), 16);
        if (max < 1) {
            return;
        }
        List<String> labels = new ArrayList<>();
        for (int i = 1; i <= max; i++) {
            labels.add(String.valueOf(i));
        }
        openPicker("Open at once", labels, Math.max(0, ownAtOnce - 1), index -> {
            ownAtOnce = index + 1;
            refresh();
        });
    }

    /** The quantity typed beside one link: the first N pages of its pool. Never more than the pool holds. */
    private List<Account> capPool(List<Account> pool, String qtyText) {
        String typed = qtyText == null ? "" : qtyText.trim();
        if (typed.isEmpty()) {
            return pool;
        }
        try {
            int wanted = Integer.parseInt(typed);
            if (wanted >= 1 && wanted < pool.size()) {
                return new ArrayList<>(pool.subList(0, wanted));
            }
        } catch (NumberFormatException ignored) {
            // not a number: the whole pool is used
        }
        return pool;
    }

    /** Own service Start: checks the link, then asks how many pages to open and how many at once. */
    private void startOwnWork() {
        List<String> links = parseLinks(linksField.getText().toString());
        if (links.isEmpty()) {
            return;
        }
        if (!Popups.supported()) {
            Ui.toast(host, R.string.popup_old_android);
            return;
        }
        if (!Popups.canDraw(host)) {
            Ui.toast(host, R.string.popup_need_permission);
            Popups.askPermission(host);
            return;
        }
        if (ownAccounts().isEmpty()) {
            Ui.toast(host, R.string.popup_signin_first);
            return;
        }
        if (links.size() > 1) {
            startOwnMany(links);
            return;
        }
        final String url = links.get(0);
        final String safe = Links.safe(url);
        if (safe == null) {
            Ui.toast(host, R.string.link_unsafe);
            return;
        }
        // A link that already opened some pages never opens them again: only the rest are offered.
        String existing = existingLinkId(url);
        List<Account> pool = capPool(existing == null ? ownAccounts() : OpenedStore.pending(host, existing), qtyOf(url));
        if (pool.isEmpty()) {
            Toast.makeText(host, "Every page is already opened for this link.", Toast.LENGTH_SHORT).show();
            return;
        }
        showRunDialog("Start run", safe, pool, pageStats(existing), (chosen, atOnce) -> runOwn(url, safe, chosen, atOnce));
    }

    /** Several links at once: each link runs with its own unopened pages, all windows side by side. */
    private void startOwnMany(List<String> links) {
        int started = 0;
        for (String url : links) {
            String safe = Links.safe(url);
            if (safe == null) {
                continue;
            }
            String existing = existingLinkId(url);
            List<Account> pool = capPool(existing == null ? ownAccounts() : OpenedStore.pending(host, existing), qtyOf(url));
            if (pool.isEmpty()) {
                continue;
            }
            runOwn(url, safe, pool, ownAtOnce);
            started++;
        }
        if (started == 0) {
            Toast.makeText(host, "Every page is already opened for these links.", Toast.LENGTH_SHORT).show();
        }
    }

    /** The Qty typed on the box row that holds this link, or "" when none was typed. */
    private String qtyOf(String url) {
        if (linkBoxes == null) {
            return "";
        }
        for (int i = 0; i < linkBoxes.getChildCount(); i++) {
            View child = linkBoxes.getChildAt(i);
            if (!(child instanceof LinearLayout)) {
                continue;
            }
            LinearLayout row = (LinearLayout) child;
            if (row.getChildCount() < 2 || !(row.getChildAt(0) instanceof EditText)) {
                continue;
            }
            String text = ((EditText) row.getChildAt(0)).getText().toString().trim();
            if (url.equals(text) && row.getTag() instanceof EditText) {
                return ((EditText) row.getTag()).getText().toString();
            }
        }
        return "";
    }

    private String existingLinkId(String url) {
        WorkPlaceStore.WorkPlace place = currentPlace();
        for (SavedLink x : LinkStore.get(host).all()) {
            if (place.id.equals(x.workPlace) && url.equals(x.url)) {
                return x.id;
            }
        }
        return null;
    }

    /** Chooses a run: how many pages to open (1 to the pool size) and how many at the same time. */
    private interface RunAction {
        void run(List<Account> chosen, int atOnce);
    }

    private void showRunDialog(String heading, String linkLine, final List<Account> pool, String stats, final RunAction action) {
        final int total = pool.size();
        final int cap = Math.min(total, 16);
        final int startWith = wantedPages > 0 ? Math.min(wantedPages, total) : total;
        wantedPages = 0;

        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 22.0f);
        box.setPadding(pad, pad, pad, Ui.dp(host, 22.0f));
        box.setBackground(Ui.card(host, 22.0f));
        box.addView(CardUi.label(host, heading, 20.0f, R.color.text, true));
        TextView linkText = CardUi.label(host, linkLine == null ? "" : linkLine, 12.0f, R.color.muted, false);
        linkText.setSingleLine(true);
        linkText.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(linkText, lp(-1, -2, 0, 6, 0, 0));

        box.addView(CardUi.label(host, stats, 14.0f, R.color.text, true), lp(-1, -2, 0, 14, 0, 0));
        box.addView(CardUi.label(host, "Pages not signed in are skipped when the run opens them.", 12.0f, R.color.muted, false),
                lp(-1, -2, 0, 4, 0, 0));

        box.addView(CardUi.label(host, "Pages to open  (1 to " + total + ")", 13.0f, R.color.muted, true), lp(-1, -2, 0, 20, 0, 0));
        final EditText toOpen = numberField(String.valueOf(startWith));
        box.addView(toOpen, lp(-1, -2, 0, 6, 0, 0));

        box.addView(CardUi.label(host, "Open at once  (1 to " + cap + ")", 13.0f, R.color.muted, true), lp(-1, -2, 0, 14, 0, 0));
        final EditText atOnceField = numberField(String.valueOf(Math.max(1, Math.min(ownAtOnce, cap))));
        box.addView(atOnceField, lp(-1, -2, 0, 6, 0, 0));

        final TextView summary = CardUi.label(host, "", 13.0f, R.color.muted, false);
        box.addView(summary, lp(-1, -2, 0, 14, 0, 0));

        final Dialog modal = Ui.modal(host, box);
        final TextView cancel = Ui.tonalButton(host, "Cancel");
        final TextView go = Ui.primaryButton(host, "Start run", R.color.primary);
        cancel.setOnClickListener(v -> modal.dismiss());
        final Runnable check = () -> {
            int k = intOf(toOpen, -1);
            int a2 = intOf(atOnceField, -1);
            boolean ok = k >= 1 && k <= total && a2 >= 1 && a2 <= cap;
            summary.setText(ok ? "Will open " + k + " of " + total + " pages, " + a2 + " at a time."
                    : "Enter a number in the ranges above.");
            go.setEnabled(ok);
            go.setAlpha(ok ? 1.0f : 0.5f);
        };
        toOpen.addTextChangedListener(watcher(check));
        atOnceField.addTextChangedListener(watcher(check));
        check.run();
        go.setOnClickListener(v -> {
            int k = intOf(toOpen, -1);
            int a2 = intOf(atOnceField, -1);
            if (k < 1 || k > total || a2 < 1 || a2 > cap) {
                return;
            }
            ownAtOnce = a2;
            modal.dismiss();
            action.run(pool.subList(0, k), a2);
        });

        LinearLayout buttons = new LinearLayout(host);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        goLp.leftMargin = Ui.dp(host, 10.0f);
        buttons.addView(go, goLp);
        box.addView(buttons, lp(-1, -2, 0, 22, 0, 0));
        modal.show();
    }

    /** Saves the link to the first Work Place, then starts the chosen pages. */
    private void runOwn(String url, String safe, List<Account> chosen, int atOnce) {
        WorkPlaceStore.WorkPlace place = currentPlace();
        int saved = LinkStore.get(host).add(host, null, url, place.id, null);
        if (saved == LinkStore.FULL) {
            showText("This work place is full. Choose another one.");
            return;
        }
        if (saved == 0) {
            showText("Could not save the link. Try again.");
            return;
        }
        SavedLink link = null;
        for (SavedLink x : LinkStore.get(host).all()) {
            if (place.id.equals(x.workPlace) && url.equals(x.url)) {
                link = x;
                break;
            }
        }
        if (link == null) {
            showText("Could not save the link. Try again.");
            return;
        }
        linksField.setText("");
        startLinkRun(link.id, link.display(), safe, chosen, atOnce);
    }

    /** Starts a run of the chosen pages for a link. Used by Start and by Restart. */
    private void startLinkRun(String linkId, String title, String url, List<Account> chosen, int atOnce) {
        Prefs.setLinkHeld(host, linkId, false);
        Prefs.setStoppedIds(host, linkId, new java.util.HashSet<String>());
        Prefs.setFloatMax(host, atOnce);
        host.getSharedPreferences("target_run", 0).edit()
                .putInt("start_" + linkId, 1)
                .putInt("count_" + linkId, chosen.size())
                .putLong("last_" + linkId, System.currentTimeMillis())
                .commit();
        int[] run = Popups.startRun(host, linkId, title == null ? url : title, url, null, chosen);
        if (run[0] == 0) {
            Ui.toast(host, R.string.popup_signin_first);
            return;
        }
        Toast.makeText(host, host.getString(R.string.ui_run_started, run[0], Math.min(atOnce, run[0])), Toast.LENGTH_SHORT).show();
        refresh();
        ui.postDelayed(this::renderHistory, 800L);
    }

    /** One own-server order: what to work on, and the buttons to work on it or mark it done. */
    private void showOwnOrderDetails(final SmmStore.Order o) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 22.0f);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.card(host, 22.0f));
        box.addView(CardUi.label(host, o.serviceName == null ? "Own server order" : o.serviceName, 19.0f, R.color.text, true));
        TextView linkText = CardUi.label(host, o.link == null ? "" : o.link, 12.0f, R.color.muted, false);
        linkText.setSingleLine(true);
        linkText.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(linkText, lp(-1, -2, 0, 6, 0, 0));
        box.addView(summaryRow("Quantity", String.valueOf(o.qty)), lp(-1, -2, 0, 16, 0, 0));
        box.addView(summaryRow("Customer", o.phone == null ? "" : o.phone), lp(-1, -2, 0, 8, 0, 0));
        box.addView(summaryRow("Ordered", new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date(o.createdAt))),
                lp(-1, -2, 0, 8, 0, 0));
        box.addView(summaryRow("Status", SmmStore.isOwnDone(o) ? "Completed" : "Pending"), lp(-1, -2, 0, 8, 0, 0));

        final Dialog modal = Ui.modal(host, box);
        LinearLayout buttons = new LinearLayout(host);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        TextView close = Ui.tonalButton(host, "Close");
        close.setOnClickListener(v -> modal.dismiss());
        buttons.addView(close, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView work = Ui.primaryButton(host, "Work on this", R.color.primary);
        work.setOnClickListener(v -> {
            modal.dismiss();
            // Starts the same own-service run as New Order: the link, pages of the quantity, speed you choose.
            linksField.setText(o.link == null ? "" : o.link);
            wantedPages = o.qty;
            startOwnWork();
            wantedPages = 0;
        });
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        wLp.leftMargin = Ui.dp(host, 10.0f);
        buttons.addView(work, wLp);
        box.addView(buttons, lp(-1, -2, 0, 20, 0, 0));
        if (!SmmStore.isOwnDone(o)) {
            TextView done = Ui.tonalButton(host, "Mark completed");
            done.setOnClickListener(v -> {
                modal.dismiss();
                final android.content.Context app = host.getApplicationContext();
                BgWork.run(() -> SmmStore.setStatusInfo(app, o.id, SmmStore.OWN_DONE, ""));
                Toast.makeText(host, "Marked completed.", Toast.LENGTH_SHORT).show();
                ui.postDelayed(() -> {
                    refresh();
                    renderHistory();
                }, 400L);
            });
            box.addView(done, lp(-1, -2, 0, 10, 0, 0));
        }
        modal.show();
    }

    /** The page totals shown above the run inputs. linkId is null for a new link. */
    private String pageStats(String linkId) {
        List<Account> all = ownAccounts();
        String total = "Total pages: " + all.size();
        if (linkId == null) {
            return total + "   ·   signed in: " + signedInCount(all);
        }
        return total + "   ·   already opened: " + OpenedStore.opened(host, linkId).size()
                + "   ·   left: " + OpenedStore.pending(host, linkId).size();
    }

    /**
     * Reset: forgets which pages this link opened, so the next run opens every page from the beginning.
     * A run that still has windows open is stopped first, the same way Stop does it.
     */
    private void resetLink(final RunStore.Run r) {
        final android.content.Context app = host.getApplicationContext();
        final String linkId = r.linkId;
        final boolean mayHaveWindows = r.waiting() > 0 || !OpenedStore.opened(host, linkId).isEmpty();
        // File and window work runs off the UI thread; the screen refreshes once it is done.
        BgWork.run(() -> {
            if (mayHaveWindows) {
                Popups.stopLink(app, linkId);
            }
            OpenedStore.reset(app, linkId);
            RunStore.remove(app, linkId);
        });
        Toast.makeText(host, "Reset. Every page of this link can open again.", Toast.LENGTH_SHORT).show();
        ui.postDelayed(() -> {
            refresh();
            renderHistory();
        }, 600L);
    }

    /** Every page of this link with its status, and the link itself, which can be opened from here. */
    private void showRunPages(final RunStore.Run r, java.util.Set<String> openedIds) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 22.0f);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(Ui.card(host, 22.0f));
        box.addView(CardUi.label(host, "All pages", 19.0f, R.color.text, true));
        final String link = r.url == null ? "" : r.url;
        TextView open = Ui.textButton(host, link.isEmpty() ? "No link" : link + "  \u2197", R.color.primary_text);
        open.setSingleLine(true);
        open.setEllipsize(TextUtils.TruncateAt.END);
        open.setPadding(0, Ui.dp(host, 8.0f), 0, Ui.dp(host, 8.0f));
        open.setOnClickListener(v -> {
            if (!link.isEmpty()) {
                try {
                    host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
                } catch (Throwable t) {
                    Toast.makeText(host, "Could not open the link.", Toast.LENGTH_SHORT).show();
                }
            }
        });
        box.addView(open, lp(-1, -2, 0, 4, 0, 4));
        LinearLayout list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        List<Account> pages = OwnPages.list(host);
        if (pages.isEmpty()) {
            list.addView(CardUi.label(host, "No page.", 14.0f, R.color.muted, false));
        }
        for (Account a : pages) {
            boolean opened = openedIds.contains(a.id);
            LinearLayout row = new LinearLayout(host);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 10.0f)));
            int p = Ui.dp(host, 10.0f);
            row.setPadding(p, p, p, p);
            String name = a.name == null || a.name.isEmpty() ? a.id : a.name;
            row.addView(CardUi.label(host, name, 14.0f, R.color.text, false), new LinearLayout.LayoutParams(0, -2, 1.0f));
            row.addView(CardUi.label(host, opened ? "Opened" : "Not opened yet", 12.0f,
                    opened ? R.color.primary_text : R.color.muted, true), new LinearLayout.LayoutParams(-2, -2));
            list.addView(row, lp(-1, -2, 0, 0, 0, 8));
        }
        ScrollView scroll = new ScrollView(host);
        scroll.addView(list);
        box.addView(scroll, lp(-1, Ui.dp(host, 360.0f), 0, 6, 0, 0));
        final Dialog modal = Ui.modal(host, box);
        TextView close = Ui.tonalButton(host, "Close");
        close.setOnClickListener(v -> modal.dismiss());
        box.addView(close, lp(-1, -2, 0, 16, 0, 0));
        modal.show();
    }

    /** Remove all followers: every followed page opens in a floating window, presses Unfollow, then closes. */
    private void removeFollowers(final RunStore.Run r, final java.util.Set<String> openedIds) {
        List<Account> pages = new ArrayList<>();
        for (Account a : AccountStore.get(host).all()) {
            if (openedIds.contains(a.id) && a.signedIn()) {
                pages.add(a);
            }
        }
        String safe = Links.safe(r.url);
        if (pages.isEmpty() || safe == null) {
            Toast.makeText(host, "No signed-in page to unfollow.", Toast.LENGTH_SHORT).show();
            return;
        }
        String id = RunStore.UNFOLLOW_PREFIX + r.linkId;
        Prefs.setLinkHeld(host, id, false);
        Prefs.setStoppedIds(host, id, new java.util.HashSet<String>());
        Prefs.setFloatMax(host, ownAtOnce);
        int[] run = Popups.startRun(host, id, "Remove followers: " + (r.title == null ? safe : r.title), safe, null, pages);
        if (run[0] == 0) {
            Ui.toast(host, R.string.popup_signin_first);
        }
    }

    /** Restart: only the pages this link has not opened yet, chosen by count and speed. */
    private void showRestartDialog(final RunStore.Run r) {
        List<Account> pool = OpenedStore.pending(host, r.linkId);
        if (pool.isEmpty()) {
            Toast.makeText(host, "Every page is already opened for this link. Use Reset to open them again.", Toast.LENGTH_SHORT).show();
            return;
        }
        showRunDialog("Restart run", r.url, pool, pageStats(r.linkId), (chosen, atOnce) ->
                startLinkRun(r.linkId, r.title, r.url == null ? "" : r.url, chosen, atOnce));
    }

    /** Details of a run: which pages are already opened, how many are left, and a Restart. */
    private void showRunDetails(final RunStore.Run r) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 22.0f);
        box.setPadding(pad, pad, pad, Ui.dp(host, 22.0f));
        box.setBackground(Ui.card(host, 22.0f));
        box.addView(CardUi.label(host, r.title == null ? "Own service run" : r.title, 19.0f, R.color.text, true));
        TextView linkText = CardUi.label(host, r.url == null ? "" : r.url, 12.0f, R.color.muted, false);
        linkText.setSingleLine(true);
        linkText.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(linkText, lp(-1, -2, 0, 6, 0, 0));

        java.util.Set<String> openedIds = OpenedStore.opened(host, r.linkId);
        List<Account> left = OpenedStore.pending(host, r.linkId);
        box.addView(summaryRow("Opened", String.valueOf(openedIds.size())), lp(-1, -2, 0, 16, 0, 0));
        box.addView(summaryRow("Not opened yet", String.valueOf(left.size())), lp(-1, -2, 0, 8, 0, 0));
        // "List" opens every page of this link with its status, and the link can be opened from there.
        LinearLayout pagesHead = new LinearLayout(host);
        pagesHead.setOrientation(LinearLayout.HORIZONTAL);
        pagesHead.setGravity(Gravity.CENTER_VERTICAL);
        pagesHead.addView(CardUi.label(host, "Opened pages", 13.0f, R.color.muted, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView listBtn = Ui.textButton(host, "List", R.color.primary);
        listBtn.setOnClickListener(v -> showRunPages(r, openedIds));
        pagesHead.addView(listBtn, new LinearLayout.LayoutParams(-2, -2));
        box.addView(pagesHead, lp(-1, -2, 0, 18, 0, 0));

        java.util.Map<String, String> names = new java.util.HashMap<>();
        for (Account a : AccountStore.get(host).all()) {
            names.put(a.id, a.name == null || a.name.isEmpty() ? a.id : a.name);
        }
        LinearLayout list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        if (openedIds.isEmpty()) {
            list.addView(CardUi.label(host, "No page opened yet.", 14.0f, R.color.muted, false));
        }
        for (String id : openedIds) {
            list.addView(CardUi.label(host, names.containsKey(id) ? names.get(id) : id, 14.0f, R.color.text, false),
                    lp(-1, -2, 0, 6, 0, 0));
        }
        ScrollView scroll = new ScrollView(host);
        scroll.addView(list);
        box.addView(scroll, lp(-1, Ui.dp(host, 220.0f), 0, 6, 0, 0));

        final Dialog modal = Ui.modal(host, box);
        LinearLayout buttons = new LinearLayout(host);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        TextView close = Ui.tonalButton(host, "Close");
        close.setOnClickListener(v -> modal.dismiss());
        buttons.addView(close, new LinearLayout.LayoutParams(0, -2, 1.0f));
        box.addView(buttons, lp(-1, -2, 0, 20, 0, 0));
        if (!openedIds.isEmpty()) {
            TextView reset = Ui.tonalButton(host, "Reset link");
            reset.setOnClickListener(v -> {
                modal.dismiss();
                resetLink(r);
            });
            box.addView(reset, lp(-1, -2, 0, 10, 0, 0));
        }
        if (!openedIds.isEmpty()) {
            TextView unfollow = Ui.primaryButton(host, "Remove all followers", R.color.primary);
            unfollow.setOnClickListener(v -> {
                modal.dismiss();
                removeFollowers(r, openedIds);
            });
            box.addView(unfollow, lp(-1, -2, 0, 10, 0, 0));
        }
        if (!left.isEmpty()) {
            TextView restart = Ui.primaryButton(host, "Restart", R.color.primary);
            restart.setOnClickListener(v -> {
                modal.dismiss();
                showRestartDialog(r);
            });
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
            rLp.leftMargin = Ui.dp(host, 10.0f);
            buttons.addView(restart, rLp);
        }
        modal.show();
    }

    private LinearLayout summaryRow(String label, String value) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(CardUi.label(host, label, 14.0f, R.color.muted, false), new LinearLayout.LayoutParams(0, -2, 1.0f));
        row.addView(CardUi.label(host, value, 16.0f, R.color.text, true));
        return row;
    }

    private EditText numberField(String value) {
        EditText e = new EditText(host);
        e.setText(value);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setTextColor(Ui.color(host, R.color.text));
        e.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 12.0f)));
        int p = Ui.dp(host, 14.0f);
        e.setPadding(p, p, p, p);
        return e;
    }

    private static int intOf(EditText e, int fallback) {
        try {
            return Integer.parseInt(e.getText().toString().trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    /** One box per link: the boxes are what the user edits; linksField keeps their text, one link per line. */
    private LinearLayout linkBoxes;
    private boolean syncingBoxes;

    /** Rebuilds the boxes from the link text (after a paste, an order load or a clear). */
    private void rebuildLinkBoxes() {
        if (linkBoxes == null || linksField == null || syncingBoxes) {
            return;
        }
        syncingBoxes = true;
        try {
            linkBoxes.removeAllViews();
            for (String line : linksField.getText().toString().split("\n", -1)) {
                addLinkBoxView(line);
            }
        } finally {
            syncingBoxes = false;
        }
    }

    /** Adds an empty link box below the others and puts the cursor in it. */
    private void addLinkBox() {
        addLinkBoxView("");
        syncFromBoxes();
        View last = linkBoxes.getChildAt(linkBoxes.getChildCount() - 1);
        if (last instanceof LinearLayout) {
            ((LinearLayout) last).getChildAt(0).requestFocus();
        }
    }

    private void addLinkBoxView(String text) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final EditText box = field("https://");
        box.setSingleLine(true);
        box.setText(text);
        box.setTextSize(14.0f);
        box.setPadding(Ui.dp(host, 10.0f), Ui.dp(host, 6.0f), Ui.dp(host, 10.0f), Ui.dp(host, 6.0f));
        box.addTextChangedListener(watcher(this::syncFromBoxes));
        row.addView(box, new LinearLayout.LayoutParams(0, -2, 1.0f));
        // Quantity of this link only: its own pages, separate from every other link.
        final EditText qty = new EditText(host);
        qty.setHint("Qty");
        qty.setSingleLine(true);
        qty.setInputType(InputType.TYPE_CLASS_NUMBER);
        qty.setGravity(Gravity.CENTER);
        qty.setTextSize(14.0f);
        qty.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 8.0f)));
        qty.setPadding(Ui.dp(host, 4.0f), Ui.dp(host, 6.0f), Ui.dp(host, 4.0f), Ui.dp(host, 6.0f));
        LinearLayout.LayoutParams qtyLp = new LinearLayout.LayoutParams(Ui.dp(host, 64.0f), -2);
        qtyLp.leftMargin = Ui.dp(host, 6.0f);
        row.addView(qty, qtyLp);
        row.setTag(qty);
        // Paste the link from the clipboard straight into this box.
        TextView paste = Ui.tonalButton(host, "Paste");
        paste.setOnClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence clip = cm.getPrimaryClip().getItemAt(0).coerceToText(host);
                box.setText(clip == null ? "" : clip.toString().trim());
                box.setSelection(box.getText().length());
            }
        });
        LinearLayout.LayoutParams pasteLp = new LinearLayout.LayoutParams(-2, -2);
        pasteLp.leftMargin = Ui.dp(host, 6.0f);
        row.addView(paste, pasteLp);
        TextView remove = Ui.textButton(host, "\u00d7", R.color.muted);
        remove.setTextSize(20f);
        remove.setOnClickListener(v -> {
            linkBoxes.removeView(row);
            syncFromBoxes();
        });
        LinearLayout.LayoutParams removeLp = new LinearLayout.LayoutParams(-2, -2);
        removeLp.leftMargin = Ui.dp(host, 6.0f);
        row.addView(remove, removeLp);
        linkBoxes.addView(row, lp(-1, -2, 0, 0, 0, 6));
    }

    /** Copies the text of every box into linksField, so Start and the other readers see all links. */
    private void syncFromBoxes() {
        if (syncingBoxes || linkBoxes == null || linksField == null) {
            return;
        }
        syncingBoxes = true;
        try {
            if (linkBoxes.getChildCount() == 0) {
                addLinkBoxView("");
            }
            List<String> texts = new ArrayList<>();
            for (int i = 0; i < linkBoxes.getChildCount(); i++) {
                LinearLayout row = (LinearLayout) linkBoxes.getChildAt(i);
                texts.add(((EditText) row.getChildAt(0)).getText().toString());
            }
            linksField.setText(TextUtils.join("\n", texts));
        } finally {
            syncingBoxes = false;
        }
    }

    /** A separate box where links are pasted by hand; "Add" puts each of them into the link field. */
    private void showAddLinksBox() {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(host, 22.0f);
        box.setPadding(p, p, p, Ui.dp(host, 14.0f));
        box.addView(CardUi.label(host, "Add links", 18.0f, R.color.text, true));
        box.addView(CardUi.label(host, "Paste one link per line. Every link gets its own window.", 13.0f, R.color.muted, false),
                lp(-1, -2, 0, 6, 0, 0));
        final EditText input = new EditText(host);
        input.setHint("https://");
        input.setSingleLine(false);
        input.setMinLines(4);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setTextColor(Ui.color(host, R.color.text));
        input.setHintTextColor(Ui.color(host, R.color.muted));
        input.setPadding(p / 2, p / 2, p / 2, p / 2);
        input.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 12.0f)));
        box.addView(input, lp(-1, -2, 0, 14, 0, 0));
        final Dialog modal = Ui.modal(host, box);
        LinearLayout buttons = new LinearLayout(host);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = Ui.tonalButton(host, "Cancel");
        cancel.setOnClickListener(v -> modal.dismiss());
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView add = Ui.primaryButton(host, "Add", R.color.primary);
        add.setOnClickListener(v -> {
            List<String> found = parseLinks(input.getText().toString());
            if (found.isEmpty()) {
                Ui.toast(host, R.string.link_invalid);
                return;
            }
            List<String> all = new ArrayList<>(parseLinks(linksField.getText().toString()));
            for (String url : found) {
                if (!all.contains(url)) {
                    all.add(url);
                }
            }
            linksField.setText(TextUtils.join("\n", all));
            linksField.setSelection(linksField.getText().length());
            modal.dismiss();
        });
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        addLp.leftMargin = Ui.dp(host, 10.0f);
        buttons.addView(add, addLp);
        box.addView(buttons, lp(-1, -2, 0, 18, 0, 0));
        modal.show();
        input.requestFocus();
    }

    /** Pastes the copied link into the link field. In Mass Order it is added as a new line. */
    private void pasteLink(boolean newLine) {
        try {
            ClipboardManager cm = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip().getItemCount() == 0) {
                return;
            }
            CharSequence copied = cm.getPrimaryClip().getItemAt(0).coerceToText(host);
            String text = copied == null ? "" : copied.toString().trim();
            if (text.isEmpty()) {
                return;
            }
            String current = linksField.getText().toString().trim();
            if ((mass() || newLine) && !current.isEmpty()) {
                linksField.setText(current + "\n" + text);
            } else {
                linksField.setText(text);
            }
            linksField.setSelection(linksField.getText().length());
        } catch (Exception ignored) {
            // The clipboard can refuse access; the field simply stays as it was.
        }
    }

    private void showBalance() {
        eyeBtn.setImageResource(balanceHidden ? R.drawable.ic_s_eye_off : R.drawable.ic_s_eye);
        curToggle.setVisibility(GONE);
        heroRefresh.setVisibility(panel == null ? GONE : VISIBLE);
        showSpent();
        if (panel == null) {
            heroAmount.setText("—");
            heroHint.setText(s(R.string.smm_balance_label));
            return;
        }
        heroRefresh.setEnabled(!checkingBalance && panel.hasKey());
        if (!panel.hasKey()) {
            heroAmount.setText("—");
            heroHint.setText(s(R.string.smm_need_key));
        } else if (checkingBalance) {
            heroAmount.setText("…");
            heroHint.setText(s(R.string.smm_checking));
        } else if (balanceError != null) {
            heroAmount.setText("—");
            heroHint.setText(balanceError);
        } else if (balanceRaw == null) {
            heroAmount.setText("—");
            heroHint.setText(s(R.string.smm_balance_unknown));
        } else if (Double.isNaN(balanceValue)) {
            heroAmount.setText("—");
            heroHint.setText(s(R.string.smm_balance_unreadable));
        } else {
            heroAmount.setText(balanceHidden ? "••••••" : money(balanceValue));
            heroHint.setText(s(R.string.smm_balance_label));
            curToggle.setText(showBdt ? "BDT" : "USD");
            curToggle.setVisibility(VISIBLE);
        }
    }

    private void fetchBalance() {
        fetchBalance(false);
    }

    /** silent = background refresh: no "checking" flicker and a failed try keeps the last balance. */
    private void fetchBalance(final boolean silent) {
        final SmmStore.Panel p = panel;
        if (p == null || !p.hasKey() || checkingBalance) {
            if (!silent) {
                showBalance();
            }
            return;
        }
        checkingBalance = true;
        if (!silent) {
            showBalance();
        }
        final String key = SmmStore.key(p);
        BgWork.run(() -> {
            String raw = null;
            String err = null;
            try {
                raw = SmmApi.balance(p.url, key);
            } catch (SmmApi.ApiException e) {
                err = errorText(e);
            }
            final String r = raw;
            final String er = err;
            final double value = leadingNumber(r);
            final String cur = currencyOf(r);
            ui.post(() -> {
                checkingBalance = false;
                if (host.isFinishing()) {
                    return;
                }
                if (silent && er != null) {
                    return;
                }
                if (panel == p) {
                    balanceRaw = r;
                    balanceValue = value;
                    balanceError = er;
                    if (cur != null) {
                        balanceCur = cur;
                    }
                }
                showBalance();
            });
        });
    }

    // ---------- ordering ----------

    private void placeOrder() {
        if (ownMode) {
            startOwnWork();
            return;
        }
        final SmmStore.Panel p = panel;
        final SmmStore.Service s = service;
        if (placing || p == null || s == null) {
            return;
        }
        final List<String> links = parseLinks(linksField.getText().toString());
        final long q = parseLong(qtyField.getText().toString().trim(), -1);
        if (links.isEmpty() || !qtyValid(s, q) || (!mass() && links.size() != 1)) {
            return;
        }
        if (links.size() > MAX_BATCH) {
            showText(s(R.string.smm_too_many_links, MAX_BATCH));
            return;
        }
        String typedPhone = phoneField.getText().toString().trim();
        final String phone = typedPhone.isEmpty() ? "" : LinksActivity.fullNumber(typedPhone);
        if (!phone.isEmpty() && phone.length() < 11) {
            showText(s(R.string.smm_bad_phone));
            return;
        }
        if (!p.hasKey()) {
            showText(s(R.string.smm_need_key));
            return;
        }
        placing = true;
        refresh();
        final String key = SmmStore.key(p);
        final Context app = host.getApplicationContext();
        final int qty = (int) q;
        BgWork.run(() -> {
            int outcome;
            List<String> ids = new ArrayList<>();
            int failed = 0;
            int unsure = 0;
            String firstErr = null;
            String balNow = null;
            String errText = null;
            try {
                String bal = SmmApi.balance(p.url, key);
                balNow = bal;
                double amount = leadingNumber(bal);
                if (Double.isNaN(amount) || amount <= 0) {
                    outcome = OUT_NO_BALANCE;
                } else {
                    for (String link : links) {
                        SmmStore.Order order = SmmStore.addOrder(app, p, s, link, qty, phone);
                        try {
                            String pid = SmmApi.order(p.url, key, s.serviceId, link, qty);
                            SmmStore.setResult(app, order.id, SmmStore.ORDERED, pid);
                            ids.add(pid);
                        } catch (SmmApi.ApiException inner) {
                            SmmStore.setResult(app, order.id, inner.uncertain ? SmmStore.UNKNOWN : SmmStore.FAILED, null);
                            if (inner.uncertain) {
                                unsure++;
                            } else {
                                failed++;
                            }
                            if (firstErr == null) {
                                firstErr = errorText(inner);
                            }
                        }
                    }
                    outcome = OUT_DONE;
                }
            } catch (SmmApi.ApiException e) {
                errText = errorText(e);
                outcome = OUT_BALANCE_ERROR;
            }
            final int oc = outcome;
            final List<String> done = ids;
            final int fFailed = failed;
            final int fUnsure = unsure;
            final String fErr = firstErr;
            final String fBal = balNow;
            final String fText = errText;
            ui.post(() -> {
                placing = false;
                if (host.isFinishing()) {
                    return;
                }
                if (oc == OUT_DONE) {
                    showBulkResult(done, fFailed + fUnsure, fErr, phone);
                    if (!done.isEmpty()) {
                        linksField.setText("");
                        qtyField.setText("");
                    }
                    refreshStats();
                    fetchBalance();
                                renderHistory();
                } else if (oc == OUT_NO_BALANCE) {
                    balanceRaw = fBal;
                    balanceValue = leadingNumber(fBal);
                    balanceError = null;
                    showText(s(R.string.smm_load_balance));
                } else {
                    showText(fText);
                }
                refresh();
            });
        });
    }

    private void showBulkResult(List<String> ids, int notPlaced, String firstErr, String phone) {
        resultCard.removeAllViews();
        boolean allOk = notPlaced == 0 && !ids.isEmpty();
        resultCard.setBackground(Ui.shape(Ui.color(host, allOk ? R.color.success_soft : R.color.danger_soft), Ui.dp(host, 18.0f)));
        int pad = Ui.dp(host, 16.0f);
        resultCard.setPadding(pad, pad, pad, pad);

        if (ids.isEmpty()) {
            resultCard.addView(CardUi.label(host, s(R.string.smm_order_not_confirmed), 16.0f, R.color.danger, true));
        } else {
            resultCard.addView(CardUi.label(host, s(R.string.smm_bulk_done, ids.size()), 16.0f,
                    allOk ? R.color.success : R.color.text, true));
        }
        if (notPlaced > 0) {
            resultCard.addView(CardUi.label(host, s(R.string.smm_bulk_failed, notPlaced, firstErr == null ? "" : firstErr),
                    13.0f, R.color.danger, false), lp(-1, -2, 0, 6, 0, 0));
        }
        for (String id : ids) {
            LinearLayout row = new LinearLayout(host);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(CardUi.label(host, id, 16.0f, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
            row.addView(copyButton(id));
            resultCard.addView(row, lp(-1, -2, 0, 4, 0, 0));
        }
        if (!ids.isEmpty()) {
            LinearLayout actions = new LinearLayout(host);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            final String all = String.join("\n", ids);
            TextView copyAll = Ui.tonalButton(host, s(R.string.smm_copy_all));
            copyAll.setOnClickListener(v -> copyText(all));
            actions.addView(copyAll, weight(0, 8));
            if (!phone.isEmpty()) {
                TextView wa = Ui.tonalButton(host, s(R.string.smm_wa_submitted));
                final String joined = String.join(", ", ids);
                wa.setOnClickListener(v -> openWhatsApp(phone, s(R.string.order_submitted_msg, joined)));
                actions.addView(wa, weight(0, 0));
            }
            resultCard.addView(actions, lp(-1, -2, 0, 12, 0, 0));
        }
        resultCard.setVisibility(VISIBLE);
    }

    private void clearResult() {
        resultCard.removeAllViews();
        resultCard.setVisibility(GONE);
    }

    // ---------- history ----------

    private void renderHistory() {
        if (historyList == null) {
            return;
        }
        historyList.removeAllViews();
        SmmWatch.schedule(host);
        // Each entry is {time, view}: API orders and own-service runs, newest first.
        List<Object[]> items = new ArrayList<>();
        for (SmmStore.Order o : SmmStore.orders(host)) {
            if (panel != null && !panel.id.equals(o.panelId)) {
                continue;
            }
            items.add(new Object[]{o.createdAt, orderCard(o)});
        }
        // Read the run list and the page list once for the whole draw: each read is a file or account read.
        List<RunStore.Run> runs = RunStore.all(host);
        List<Account> pages = OwnPages.list(host);
        for (RunStore.Run r : runs) {
            if (RunStore.isUnfollow(r)) {
                continue; // Remove followers runs run in the floating windows, not as history cards
            }
            items.add(new Object[]{r.started, runCard(r, runs, pages)});
        }
        java.util.Collections.sort(items, (x, y) -> Long.compare((Long) y[0], (Long) x[0]));
        int shown = 0;
        for (Object[] item : items) {
            if (shown++ >= MAX_HISTORY) {
                break;
            }
            historyList.addView((View) item[1], lp(-1, -2, 0, 0, 0, 10));
        }
        historyEmpty.setVisibility(shown == 0 ? VISIBLE : GONE);
        historyRefreshBtn.setEnabled(!refreshing);
    }

    /** An own-service run in history: link, progress and state. Tap for details; Restart when pages are left. */
    private View runCard(final RunStore.Run r, List<RunStore.Run> runs, List<Account> pages) {
        boolean done = r.waiting() == 0;
        java.util.Set<String> openedIds = OpenedStore.opened(host, r.linkId, runs);
        int opened = openedIds.size();
        int left = OpenedStore.pending(r.linkId, openedIds, pages).size();
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(host, 14.0f));
        int padX = Ui.dp(host, 14.0f);
        int padY = Ui.dp(host, 12.0f);
        card.setPadding(padX, padY, padX, padY);
        card.setOnClickListener(v -> showRunDetails(r));

        LinearLayout top = new LinearLayout(host);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(CardUi.label(host, r.title == null ? "Own service" : r.title, 14.0f, R.color.text, true),
                new LinearLayout.LayoutParams(0, -2, 1.0f));
        top.addView(CardUi.label(host, done ? "Completed" : "Running", 12.0f,
                done ? R.color.muted : R.color.primary_text, true));
        card.addView(top);

        String when = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date(r.started));
        card.addView(CardUi.label(host, "Bangladeshi own service  \u00B7  " + opened + " opened  \u00B7  "
                + left + " left  \u00B7  " + when, 12.0f, R.color.muted, false), lp(-1, -2, 0, 4, 0, 0));

        LinearLayout actions = new LinearLayout(host);
        actions.setGravity(Gravity.END);
        TextView details = Ui.textButton(host, "Details", R.color.primary);
        details.setOnClickListener(v -> showRunDetails(r));
        actions.addView(details);
        card.addView(actions, lp(-1, -2, 0, 4, 0, 0));
        return card;
    }

    private View orderCard(final SmmStore.Order o) {
        boolean done = isCompleted(o);
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(host, 14.0f));
        int padX = Ui.dp(host, 12.0f);
        int padY = Ui.dp(host, 10.0f);
        card.setPadding(padX, padY, padX, padY);

        LinearLayout top = new LinearLayout(host);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(CardUi.label(host, o.serviceName, 14.0f, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        top.addView(statusPill(o));
        card.addView(top);

        String when = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date(o.createdAt));
        LinearLayout meta = new LinearLayout(host);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.addView(CardUi.label(host, s(R.string.smm_summary_qty, String.valueOf(o.qty)) + "  ·  " + when,
                12.0f, R.color.muted, false), new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (o.panelOrderId != null) {
            meta.addView(CardUi.label(host, "#" + o.panelOrderId, 12.0f, R.color.text, true));
            meta.addView(copyButton(o.panelOrderId));
        } else {
            meta.addView(CardUi.label(host, s(R.string.smm_no_order_id), 12.0f, R.color.muted, false));
        }
        card.addView(meta, lp(-1, -2, 0, 4, 0, 0));

        if (o.phone != null && !o.phone.isEmpty() && o.panelOrderId != null) {
            TextView btn;
            if (done) {
                btn = Ui.textButton(host, s(R.string.smm_wa_completed), R.color.primary);
                btn.setOnClickListener(v -> openWhatsApp(o.phone, s(R.string.order_completed_msg, o.panelOrderId)));
            } else {
                btn = Ui.textButton(host, s(R.string.smm_wa_submitted), R.color.primary);
                btn.setOnClickListener(v -> openWhatsApp(o.phone, s(R.string.order_submitted_msg, o.panelOrderId)));
            }
            card.addView(btn, lp(-1, -2, 0, 8, 0, 0));
        }
        return card;
    }

    private boolean isCompleted(SmmStore.Order o) {
        return o.lastStatus != null && o.lastStatus.toLowerCase(Locale.US).contains("complet");
    }

    /** Shows the panel's progress as plain words; the raw panel text is never shown. */
    private TextView statusPill(SmmStore.Order o) {
        String text;
        int bg;
        int fg;
        if (SmmStore.FAILED.equals(o.status)) {
            text = s(R.string.smm_status_failed);
            bg = R.color.danger_soft;
            fg = R.color.danger;
        } else if (SmmStore.PENDING.equals(o.status) || SmmStore.UNKNOWN.equals(o.status)) {
            text = s(R.string.smm_status_unknown);
            bg = R.color.warn_soft;
            fg = R.color.warn;
        } else {
            String ls = o.lastStatus == null ? "" : o.lastStatus.toLowerCase(Locale.US);
            if (ls.contains("complet")) {
                text = s(R.string.smm_done);
                bg = R.color.success_soft;
                fg = R.color.success;
            } else if (ls.contains("cancel") || ls.contains("refund") || ls.contains("fail")) {
                text = s(R.string.smm_canceled);
                bg = R.color.danger_soft;
                fg = R.color.danger;
            } else if (ls.contains("partial")) {
                text = s(R.string.smm_partial);
                bg = R.color.warn_soft;
                fg = R.color.warn;
            } else if (ls.isEmpty()) {
                text = s(R.string.smm_status_ordered);
                bg = R.color.success_soft;
                fg = R.color.success;
            } else {
                text = s(R.string.smm_in_progress);
                bg = R.color.primary_soft;
                fg = R.color.primary_text;
            }
        }
        return Ui.pill(host, text, bg, fg);
    }

    private TextView copyButton(final String value) {
        TextView copy = Ui.textButton(host, s(R.string.smm_copy), R.color.primary);
        copy.setOnClickListener(v -> copyText(value));
        return copy;
    }

    private void copyText(String value) {
        ClipboardManager cm = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("order id", value));
            showText(s(R.string.smm_copied));
        }
    }

    private void openWhatsApp(String phone, String message) {
        try {
            String url = "https://wa.me/" + phone + "?text=" + URLEncoder.encode(message, "UTF-8");
            host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            showText(s(R.string.no_browser));
        }
    }

    void refreshStatuses(final boolean silent) {
        if (refreshing) {
            return;
        }
        final List<SmmStore.Order> targets = new ArrayList<>();
        for (SmmStore.Order o : SmmStore.orders(host)) {
            if (o.panelOrderId != null && o.panelId != null && !(silent && SmmWatch.finished(o))) {
                targets.add(o);
            }
        }
        if (targets.isEmpty()) {
            if (!silent) {
                showText(s(R.string.smm_no_order_id));
            }
            return;
        }
        refreshing = true;
        if (!silent) {
            renderHistory();
        }
        final List<SmmStore.Panel> all = SmmStore.panels(host);
        final Context app = host.getApplicationContext();
        BgWork.run(() -> {
            int updated = 0;
            for (SmmStore.Order o : targets) {
                SmmStore.Panel p = SmmStore.findPanel(all, o.panelId);
                if (p == null || !p.hasKey()) {
                    continue;
                }
                try {
                    JSONObject st = SmmApi.status(p.url, SmmStore.key(p), o.panelOrderId);
                    String raw = st.optString("status");
                    if (!raw.isEmpty()) {
                        SmmStore.setStatusInfo(app, o.id, raw, st.optString("charge"));
                        updated++;
                    }
                } catch (SmmApi.ApiException e) {
                    // keep the last known status
                }
            }
            SmmStore.markChecked(app);
            final int done = updated;
            ui.post(() -> {
                refreshing = false;
                if (host.isFinishing()) {
                    return;
                }
                if (!silent) {
                    showText(s(R.string.smm_refreshed, done));
                }
                if (!silent || done > 0) {
                    refreshStats();
                    renderHistory();
                }
            });
        });
    }

    // ---------- helpers ----------

    /** Finds every http(s) link in the pasted text, one per line or separated by spaces or commas. */
    static List<String> parseLinks(String text) {
        Set<String> seen = new LinkedHashSet<>();
        for (String tok : text.split("[\\s,]+")) {
            String t = tok.trim();
            if (linkValid(t)) {
                seen.add(t);
            }
        }
        return new ArrayList<>(seen);
    }

    private TextWatcher watcher(final Runnable after) {
        return new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence cs, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                after.run();
            }
        };
    }

    private EditText field(String hint) {
        EditText e = new EditText(host);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextColor(Ui.color(host, R.color.text));
        e.setHintTextColor(Ui.color(host, R.color.muted));
        int p = Ui.dp(host, 12.0f);
        e.setPadding(p, p, p, p);
        e.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 12.0f)));
        return e;
    }

    private void showText(String text) {
        Toast.makeText(host, text, Toast.LENGTH_LONG).show();
    }

    private String errorText(SmmApi.ApiException e) {
        if (e.kind == SmmApi.NETWORK) {
            return s(R.string.smm_error_network);
        }
        return s(R.string.smm_panel_said, e.getMessage());
    }

    private String s(int id) {
        return host.getString(id);
    }

    private String s(int id, Object... args) {
        return host.getString(id, args);
    }

    private static boolean linkValid(String link) {
        return link.startsWith("http://") || link.startsWith("https://");
    }

    private static long minOf(SmmStore.Service s) {
        return s.min > 0 ? s.min : 1;
    }

    private static boolean qtyValid(SmmStore.Service s, long q) {
        if (s == null) {
            return false;
        }
        return q >= minOf(s) && (s.max <= 0 || q <= s.max);
    }

    private static double leadingNumber(String raw) {
        if (raw == null) {
            return Double.NaN;
        }
        String[] parts = raw.trim().split("\\s+");
        if (parts.length == 0) {
            return Double.NaN;
        }
        return parseDouble(parts[0], Double.NaN);
    }

    /** The currency code the panel reports after the amount, e.g. "USD"; null when it gives none. */
    private static String currencyOf(String raw) {
        if (raw == null) {
            return null;
        }
        String[] parts = raw.trim().split("\\s+");
        return parts.length >= 2 ? parts[1].toUpperCase(Locale.US) : null;
    }

    private static long parseLong(String s, long fallback) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static double parseDouble(String s, double fallback) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(Ui.dp(host, l), Ui.dp(host, t), Ui.dp(host, r), Ui.dp(host, b));
        return p;
    }

    private LinearLayout.LayoutParams weight(int l, int r) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1.0f);
        p.setMargins(Ui.dp(host, l), 0, Ui.dp(host, r), 0);
        return p;
    }
}
