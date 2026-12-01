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
import android.view.ViewGroup;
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
    private static final String FILTER_ALL = "all";
    private static final String FILTER_OK = "ordered";
    private static final String FILTER_FAILED = "failed";
    private static final String FILTER_CHECK = "check";
    private static final int MAX_HISTORY = 100;
    private static final int MAX_SYNC = 40;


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
    private Dialog submitDialog;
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
    private String filter = FILTER_ALL;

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
    private Dropdown categoryDd;
    private Dropdown serviceDd;
    private LinearLayout formRest;
    private TextView linksLabel;
    private EditText linksField;
    private TextView linkCount;
    private EditText qtyField;
    private TextView rangeText;
    private EditText phoneField;
    private TextView placeBtn;
    private LinearLayout resultCard;
    private final TextView[] filterViews = new TextView[3];
    private final String[] filterKeys = {FILTER_ALL, FILTER_OK, FILTER_FAILED};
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

        content.addView(buildStats(), lp(-1, -2, 0, 0, 0, 12));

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
        setFilter(FILTER_ALL);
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
            }
            ui.postDelayed(this, 5000L);
        }
    };

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ui.removeCallbacks(ticker);
        ui.postDelayed(ticker, 5000L);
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

    private GradientDrawable gradient(int from, int to, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{from, to});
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
        LinearLayout panelCard = statCard(R.drawable.ic_s_user, "#000000", "#3A3A3A", panelNameText,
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
        LinearLayout balanceCard = statCard(R.drawable.ic_s_wallet, "#000000", "#3A3A3A", heroAmount, heroHint, actions);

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
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{blend(a, surface, 0.16f), surface});
        bg.setCornerRadius(Ui.dp(host, 18.0f));
        bg.setStroke(Math.max(1, Ui.dp(host, 1.0f)), blend(a, Ui.color(host, R.color.outline), 0.28f));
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
                ? gradient(Ui.color(host, R.color.primary), Ui.color(host, R.color.primary), 12.0f)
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
        serviceDd = new Dropdown(null);
        serviceDd.header.setOnClickListener(v -> openServicePicker());
        formBody.addView(serviceDd.root, lp(-1, -2, 0, 0, 0, 0));

        formRest = new LinearLayout(host);
        formRest.setOrientation(LinearLayout.VERTICAL);

        linksLabel = fieldLabel(s(R.string.smm_field_link));
        formRest.addView(linksLabel, lp(-1, -2, 0, 14, 0, 6));
        linksField = field("https://");
        linksField.addTextChangedListener(watcher(this::refresh));
        formRest.addView(linksField, lp(-1, -2, 0, 0, 0, 0));
        linkCount = CardUi.label(host, "", 12.0f, R.color.muted, false);
        formRest.addView(linkCount, lp(-1, -2, 0, 6, 0, 0));

        formRest.addView(fieldLabel(s(R.string.smm_field_qty)), lp(-1, -2, 0, 10, 0, 6));
        qtyField = field("");
        qtyField.setInputType(InputType.TYPE_CLASS_NUMBER);
        qtyField.addTextChangedListener(watcher(this::refresh));
        formRest.addView(qtyField, lp(-1, -2, 0, 0, 0, 0));
        rangeText = CardUi.label(host, "", 12.0f, R.color.muted, false);
        formRest.addView(rangeText, lp(-1, -2, 0, 6, 0, 0));

        formRest.addView(fieldLabel(s(R.string.smm_field_phone)), lp(-1, -2, 0, 10, 0, 6));
        phoneField = field(s(R.string.smm_phone_optional));
        phoneField.setInputType(InputType.TYPE_CLASS_PHONE);
        formRest.addView(phoneField, lp(-1, -2, 0, 0, 0, 0));

        placeBtn = Ui.primaryButton(host, s(R.string.smm_submit), R.color.primary);
        placeBtn.setTextColor(Color.WHITE);
        placeBtn.setBackground(Ui.ripple(host,
                gradient(Ui.color(host, R.color.primary), Ui.color(host, R.color.primary), 16.0f), 16.0f));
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

        LinearLayout filters = new LinearLayout(host);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = {s(R.string.smm_filter_all), s(R.string.smm_filter_ordered), s(R.string.smm_filter_failed)};
        for (int i = 0; i < filterViews.length; i++) {
            final String key = filterKeys[i];
            TextView t = Ui.text(host, labels[i], 12.0f, R.color.muted, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(host, 8.0f), 0, Ui.dp(host, 8.0f));
            t.setClickable(true);
            t.setOnClickListener(v -> setFilter(key));
            filterViews[i] = t;
            filters.addView(t, weight(i == 0 ? 0 : 6, 0));
        }
        pane.addView(filters, lp(-1, -2, 0, 0, 0, 12));

        historyRefreshBtn = Ui.tonalButton(host, s(R.string.smm_refresh));
        historyRefreshBtn.setOnClickListener(v -> refreshStatuses());
        pane.addView(historyRefreshBtn, lp(-1, -2, 0, 0, 0, 12));


        historyList = new LinearLayout(host);
        historyList.setOrientation(LinearLayout.VERTICAL);
        pane.addView(historyList, lp(-1, -2, 0, 0, 0, 0));
        historyEmpty = CardUi.label(host, s(R.string.smm_no_orders), 14.0f, R.color.muted, false);
        pane.addView(historyEmpty, lp(-1, -2, 0, 12, 0, 0));
        return pane;
    }

    private void setFilter(String key) {
        filter = key;
        for (int i = 0; i < filterViews.length; i++) {
            boolean on = filterKeys[i].equals(key);
            filterViews[i].setTextColor(Ui.color(host, on ? R.color.primary_text : R.color.muted));
            filterViews[i].setBackground(Ui.shape(Ui.color(host, on ? R.color.primary_light : R.color.chip), Ui.dp(host, 12.0f)));
        }
        renderHistory();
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
                ? glyphTile(R.drawable.ic_s_apps, Ui.color(host, R.color.primary), Ui.color(host, R.color.primary), 48, 14.0f, 26, Color.WHITE)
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
                ? glyphTile(R.drawable.ic_s_apps, Ui.color(host, R.color.primary), Ui.color(host, R.color.primary), 30, 9.0f, 18, Color.WHITE)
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
        if (service == null) {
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

    private Dialog servicePicker;

    /** Full-height list of services for the selected category. Tapping one picks it and closes the list. */
    private void openServicePicker() {
        categoryDd.setOpen(false);
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(host, 18.0f), Ui.dp(host, 16.0f), Ui.dp(host, 18.0f), Ui.dp(host, 12.0f));

        LinearLayout head = new LinearLayout(host);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(host, s(R.string.smm_pick_service), Ui.TEXT_TITLE, R.color.text, true);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView close = miniButton(s(R.string.ui_cancel), R.color.muted);
        head.addView(close);
        box.addView(head, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout rows = new LinearLayout(host);
        rows.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(rows);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        fillServiceRows(rows);

        servicePicker = Ui.modal(host, box);
        close.setOnClickListener(v -> servicePicker.dismiss());
        servicePicker.show();
        if (servicePicker.getWindow() != null) {
            int h = (int) (host.getResources().getDisplayMetrics().heightPixels * 0.88f);
            servicePicker.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, h);
            servicePicker.getWindow().setGravity(Gravity.BOTTOM);
        }
    }

    private void fillServiceRows(LinearLayout target) {
        List<SmmStore.Service> shown = filtered();
        if (shown.isEmpty()) {
            target.addView(CardUi.label(host, s(R.string.smm_no_match), 14.0f, R.color.muted, false), lp(-1, -2, 12, 14, 12, 14));
            return;
        }
        for (int i = 0; i < shown.size(); i++) {
            final SmmStore.Service x = shown.get(i);
            boolean on = service != null && service.id.equals(x.id);
            LinearLayout row = new LinearLayout(host);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setClickable(true);
            int padH = Ui.dp(host, 10.0f);
            row.setPadding(padH, Ui.dp(host, 12.0f), padH, Ui.dp(host, 12.0f));
            if (on) {
                row.setBackground(Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 10.0f)));
            }
            LinearLayout top = new LinearLayout(host);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(Ui.pill(host, x.serviceId, R.color.primary, R.color.on_primary));
            TextView name = Ui.text(host, x.name, 14.0f, R.color.text, on);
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
                clearResult();
                if (servicePicker != null) {
                    servicePicker.dismiss();
                }
                bindHeaders();
                refresh();
            });
            target.addView(row, new LinearLayout.LayoutParams(-1, -2));
            if (i < shown.size() - 1) {
                target.addView(Ui.divider(host));
            }
        }
    }

    /** Small, flat text button for lists and cards. */
    private TextView miniButton(String text, int textColor) {
        TextView t = Ui.text(host, text, 12.5f, textColor, true);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        t.setMinHeight(Ui.dp(host, 34.0f));
        t.setPadding(Ui.dp(host, 12.0f), Ui.dp(host, 6.0f), Ui.dp(host, 12.0f), Ui.dp(host, 6.0f));
        t.setBackground(Ui.ripple(host, Ui.shape(Ui.color(host, R.color.chip), Ui.dp(host, 10.0f)), 10.0f));
        return t;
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

    /** Formats an amount that is in the panel's currency as USD or BDT, whichever is switched on. No ৳ sign is used. */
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
        formBody.setVisibility(hasSvc ? VISIBLE : GONE);
        ((View) noServiceText.getParent()).setVisibility(has ? VISIBLE : GONE);

        boolean picked = service != null;
        formRest.setVisibility(picked ? VISIBLE : GONE);

        List<String> links = parseLinks(linksField.getText().toString());
        int count = links.size();
        if (mass() && count > 0) {
            linkCount.setText(s(R.string.smm_links_detected, count));
        } else if (!mass() && count > 1) {
            linkCount.setText(s(R.string.smm_use_mass));
        } else {
            linkCount.setText("");
        }

        long q = parseLong(qtyField.getText().toString().trim(), -1);
        boolean qtyOk = picked && qtyValid(service, q);
        boolean linksOk = mass() ? count > 0 : count == 1;
        if (picked) {
            rangeText.setText(s(R.string.smm_min_max, String.valueOf(minOf(service)), service.max > 0 ? String.valueOf(service.max) : "-"));
        }
        boolean valid = picked && qtyOk && linksOk && !placing;
        placeBtn.setEnabled(valid);
        placeBtn.setAlpha(valid || placing ? 1.0f : 0.5f);
        placeBtn.setText(placing ? s(R.string.smm_placing)
                : (mass() && count > 1 ? s(R.string.smm_place_order_n, count) : s(R.string.smm_submit)));
        showBalance();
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

    /** Reads what the panel charged for orders that do not have it stored yet (all=true re-reads every order). */
    private void syncCharges(final boolean all) {
        final SmmStore.Panel p = panel;
        if (syncing || p == null || !p.hasKey()) {
            return;
        }
        final List<SmmStore.Order> targets = new ArrayList<>();
        for (SmmStore.Order o : SmmStore.orders(host)) {
            if (p.id.equals(o.panelId) && o.panelOrderId != null && (all || o.charge == null) && targets.size() < MAX_SYNC) {
                targets.add(o);
            }
        }
        if (targets.isEmpty()) {
            return;
        }
        syncing = true;
        final String key = SmmStore.key(p);
        final Context app = host.getApplicationContext();
        BgWork.run(() -> {
            for (SmmStore.Order o : targets) {
                try {
                    JSONObject st = SmmApi.status(p.url, key, o.panelOrderId);
                    SmmStore.setStatusInfo(app, o.id, st.optString("status"), st.optString("charge"));
                } catch (SmmApi.ApiException e) {
                    // try again next time
                }
            }
            ui.post(() -> {
                syncing = false;
                if (host.isFinishing()) {
                    return;
                }
                refreshStats();
                renderHistory();
            });
        });
    }

    // ---------- ordering ----------

    private void placeOrder() {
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
        showSubmitting(links.size());
        final String key = SmmStore.key(p);
        final Context app = host.getApplicationContext();
        final int qty = (int) q;
        BgWork.runLong(() -> {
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
                dismissSubmitting();
                if (host.isFinishing() || host.isDestroyed()) {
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
        showResultDialog();
    }

    /** Centred, professional result of a submission. The card is moved into a dialog. */
    private void showResultDialog() {
        if (resultCard.getParent() instanceof ViewGroup) {
            ((ViewGroup) resultCard.getParent()).removeView(resultCard);
        }
        resultCard.setVisibility(VISIBLE);
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(host, 16.0f), Ui.dp(host, 16.0f), Ui.dp(host, 16.0f), Ui.dp(host, 16.0f));
        if (resultCard.getParent() == null) {
            box.addView(resultCard, new LinearLayout.LayoutParams(-1, -2));
        }
        final Dialog dialog = Ui.modal(host, box);
        TextView close = Ui.primaryButton(host, s(R.string.close), R.color.primary);
        close.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.topMargin = Ui.dp(host, 12.0f);
        box.addView(close, cp);
        dialog.show();
    }

    /** Centred spinner shown while orders are being sent. */
    private void showSubmitting(int count) {
        dismissSubmitting();
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.dp(host, 24.0f), Ui.dp(host, 24.0f), Ui.dp(host, 24.0f), Ui.dp(host, 20.0f));
        box.addView(Ui.loading(host, s(R.string.smm_submitting, count)), new LinearLayout.LayoutParams(-2, -2));
        box.addView(CardUi.label(host, s(R.string.smm_keep_open), Ui.TEXT_SMALL, R.color.muted, false), lp(-1, -2, 0, 12, 0, 0));
        submitDialog = Ui.modal(host, box);
        submitDialog.setCancelable(false);
        submitDialog.setCanceledOnTouchOutside(false);
        submitDialog.show();
    }

    private void dismissSubmitting() {
        if (submitDialog != null && submitDialog.isShowing()) {
            submitDialog.dismiss();
        }
        submitDialog = null;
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
        List<SmmStore.Order> all = SmmStore.orders(host);
        int shown = 0;
        for (SmmStore.Order o : all) {
            if (panel != null && !panel.id.equals(o.panelId)) {
                continue;
            }
            if (!matches(o)) {
                continue;
            }
            if (shown++ >= MAX_HISTORY) {
                break;
            }
            historyList.addView(orderCard(o), lp(-1, -2, 0, 0, 0, 10));
        }
        historyEmpty.setVisibility(shown == 0 ? VISIBLE : GONE);
        historyRefreshBtn.setEnabled(!refreshing);
    }

    private boolean matches(SmmStore.Order o) {
        if (FILTER_ALL.equals(filter)) {
            return true;
        }
        if (FILTER_OK.equals(filter)) {
            return SmmStore.ORDERED.equals(o.status);
        }
        if (FILTER_FAILED.equals(filter)) {
            return SmmStore.FAILED.equals(o.status);
        }
        return false;
    }

    private View orderCard(final SmmStore.Order o) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(host, 16.0f));
        int pad = Ui.dp(host, 12.0f);
        card.setPadding(pad, pad, pad, pad);

        LinearLayout top = new LinearLayout(host);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(CardUi.label(host, o.serviceName, 15.0f, R.color.text, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        top.addView(statusPill(o));
        card.addView(top);

        String when = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date(o.createdAt));
        card.addView(CardUi.label(host, s(R.string.smm_summary_qty, String.valueOf(o.qty)) + "  ·  " + when,
                12.0f, R.color.muted, false), lp(-1, -2, 0, 6, 0, 0));

        LinearLayout idRow = new LinearLayout(host);
        idRow.setOrientation(LinearLayout.HORIZONTAL);
        idRow.setGravity(Gravity.CENTER_VERTICAL);
        String idText = o.panelOrderId != null ? s(R.string.smm_order_id) + ": " + o.panelOrderId : s(R.string.smm_no_order_id);
        idRow.addView(CardUi.label(host, idText, 13.0f, R.color.text, false), new LinearLayout.LayoutParams(0, -2, 1.0f));
        if (o.panelOrderId != null) {
            idRow.addView(copyButton(o.panelOrderId));
        }
        if (o.link != null && (o.link.startsWith("https://") || o.link.startsWith("http://"))) {
            TextView open = miniButton(s(R.string.smm_open_link), R.color.primary_text);
            open.setOnClickListener(v -> {
                try {
                    host.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(o.link)));
                } catch (Exception e) {
                    showText(s(R.string.smm_open_link_fail));
                }
            });
            LinearLayout.LayoutParams lpOpen = new LinearLayout.LayoutParams(-2, -2);
            lpOpen.leftMargin = Ui.dp(host, 6.0f);
            idRow.addView(open, lpOpen);
        }
        card.addView(idRow, lp(-1, -2, 0, 8, 0, 0));

        if (o.phone != null && !o.phone.isEmpty() && o.panelOrderId != null) {
            LinearLayout wa = new LinearLayout(host);
            wa.setOrientation(LinearLayout.HORIZONTAL);
            if (isCompleted(o)) {
                TextView done = miniButton(s(R.string.smm_wa_completed), R.color.primary_text);
                done.setOnClickListener(v -> openWhatsApp(o.phone, s(R.string.order_completed_msg, o.panelOrderId)));
                wa.addView(done, weight(0, 0));
            } else {
                TextView sent = miniButton(s(R.string.smm_wa_submitted), R.color.primary_text);
                sent.setOnClickListener(v -> openWhatsApp(o.phone, s(R.string.order_submitted_msg, o.panelOrderId)));
                wa.addView(sent, weight(0, 0));
            }
            card.addView(wa, lp(-1, -2, 0, 8, 0, 0));
        }

        LinearLayout actions = new LinearLayout(host);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        if (o.panelOrderId != null && isCompleted(o)) {
            TextView refill = miniButton(s(R.string.smm_refill), R.color.primary_text);
            refill.setOnClickListener(v -> confirm(s(R.string.smm_refill_title), s(R.string.smm_refill_msg), s(R.string.smm_refill), () -> panelAction(o, true)));
            actions.addView(refill, weight(0, 6));
            if (o.refillId != null && !o.refillId.isEmpty()) {
                final TextView check = miniButton(s(R.string.smm_refill_check), R.color.primary_text);
                check.setOnClickListener(v -> checkRefill(o, check));
                actions.addView(check, weight(0, 6));
            }
        } else if (o.panelOrderId != null) {
            TextView cancel = miniButton(s(R.string.smm_cancel_order), R.color.primary_text);
            cancel.setOnClickListener(v -> confirm(s(R.string.smm_cancel_title), s(R.string.smm_cancel_msg), s(R.string.smm_cancel_order), () -> panelAction(o, false)));
            actions.addView(cancel, weight(0, 6));
        }
        TextView remove = miniButton(s(R.string.smm_delete_order), R.color.danger);
        remove.setOnClickListener(v -> confirm(s(R.string.smm_delete_order_title), s(R.string.smm_delete_order_msg), s(R.string.smm_delete_order), () -> {
            SmmStore.deleteOrder(host, o.id);
            renderHistory();
        }));
        actions.addView(remove, weight(0, 0));
        card.addView(actions, lp(-1, -2, 0, 8, 0, 0));
        return card;
    }

    /** Puts an earlier order back into the New Order form so its link can be changed and sent again. */
    private void resendOrder(SmmStore.Order o) {
        SmmStore.Panel found = SmmStore.findPanel(SmmStore.panels(host), o.panelId);
        if (found == null) {
            showText(s(R.string.smm_resend_gone));
            return;
        }
        panel = found;
        loadServices();
        service = null;
        for (SmmStore.Service x : services) {
            if (x.serviceId.equals(o.serviceId)) {
                service = x;
                break;
            }
        }
        linksField.setText(o.link);
        qtyField.setText(String.valueOf(o.qty));
        select(SEC_NEW);
        showText(service == null ? s(R.string.smm_resend_pick) : s(R.string.smm_resend_ready));
    }

    /** Asks the panel for the state of a refill and stores it on the order. */
    private void checkRefill(final SmmStore.Order o, final TextView button) {
        final SmmStore.Panel p = SmmStore.findPanel(SmmStore.panels(host), o.panelId);
        if (p == null || !p.hasKey() || o.refillId == null) {
            showText(s(R.string.smm_need_key));
            return;
        }
        final String idle = button.getText().toString();
        button.setText(s(R.string.smm_refill_checking));
        button.setEnabled(false);
        button.setAlpha(0.6f);
        final Context app = host.getApplicationContext();
        BgWork.runLong(() -> {
            String text;
            try {
                String state = SmmApi.refillStatus(p.url, SmmStore.key(p), o.refillId);
                SmmStore.setRefillStatus(app, o.id, state);
                text = s(R.string.smm_refill_state, state);
            } catch (SmmApi.ApiException e) {
                text = errorText(e);
            }
            final String result = text;
            ui.post(() -> {
                button.setText(idle);
                button.setEnabled(true);
                button.setAlpha(1.0f);
                if (!host.isFinishing()) {
                    showText(result);
                    renderHistory();
                }
            });
        });
    }

    /** Refill or cancel on the panel, run off the UI thread. The local order is updated by the next status check. */
    private void panelAction(final SmmStore.Order o, final boolean refill) {
        final SmmStore.Panel p = SmmStore.findPanel(SmmStore.panels(host), o.panelId);
        final Context app = host.getApplicationContext();
        if (p == null || !p.hasKey() || o.panelOrderId == null) {
            showText(s(R.string.smm_need_key));
            return;
        }
        BgWork.run(() -> {
            String text;
            try {
                if (refill) {
                    String rid = SmmApi.refill(p.url, SmmStore.key(p), o.panelOrderId);
                    SmmStore.setRefill(app, o.id, rid);
                    text = s(R.string.smm_refill_ok, rid);
                } else {
                    boolean accepted = SmmApi.cancel(p.url, SmmStore.key(p), o.panelOrderId);
                    text = accepted ? s(R.string.smm_cancel_ok) : s(R.string.smm_cancel_failed);
                }
            } catch (SmmApi.ApiException e) {
                text = errorText(e);
            }
            final String result = text;
            ui.post(() -> {
                if (!host.isFinishing()) {
                    showText(result);
                }
            });
        });
    }

    /** Standard confirm dialog for destructive or money-related actions. */
    private void confirm(String title, String message, String okText, final Runnable onOk) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(host, 20.0f), Ui.dp(host, 20.0f), Ui.dp(host, 20.0f), Ui.dp(host, 16.0f));
        box.addView(CardUi.label(host, title, Ui.TEXT_TITLE, R.color.text, true));
        box.addView(CardUi.label(host, message, 14.0f, R.color.muted, false), lp(-1, -2, 0, 8, 0, 0));
        LinearLayout buttons = new LinearLayout(host);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END);
        final TextView cancel = Ui.textButton(host, s(R.string.ui_cancel), R.color.muted);
        final TextView ok = Ui.primaryButton(host, okText, R.color.primary);
        buttons.addView(cancel);
        buttons.addView(ok);
        box.addView(buttons, lp(-1, -2, 0, 14, 0, 0));
        final Dialog modal = Ui.modal(host, box);
        cancel.setOnClickListener(v -> modal.dismiss());
        ok.setOnClickListener(v -> {
            modal.dismiss();
            onOk.run();
        });
        modal.show();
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
        TextView copy = miniButton(s(R.string.smm_copy), R.color.primary_text);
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

    private void refreshStatuses() {
        if (refreshing) {
            return;
        }
        final List<SmmStore.Order> targets = new ArrayList<>();
        for (SmmStore.Order o : SmmStore.orders(host)) {
            if (o.panelOrderId != null && o.panelId != null) {
                targets.add(o);
            }
        }
        if (targets.isEmpty()) {
            showText(s(R.string.smm_no_order_id));
            return;
        }
        refreshing = true;
        renderHistory();
        final List<SmmStore.Panel> all = SmmStore.panels(host);
        final Context app = host.getApplicationContext();
        BgWork.runLong(() -> {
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
                        boolean wasDone = o.lastStatus != null && o.lastStatus.toLowerCase(Locale.US).contains("complet");
                        SmmStore.setStatusInfo(app, o.id, raw, st.optString("charge"));
                        boolean nowDone = raw.toLowerCase(Locale.US).contains("complet");
                        if (nowDone && !wasDone) {
                            Notifier.orderCompleted(app, o.serviceName, o.panelOrderId);
                        }
                        updated++;
                    }
                } catch (SmmApi.ApiException e) {
                    // keep the last known status
                }
            }
            final int done = updated;
            ui.post(() -> {
                refreshing = false;
                if (host.isFinishing()) {
                    return;
                }
                showText(s(R.string.smm_refreshed, done));
                refreshStats();
                renderHistory();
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
