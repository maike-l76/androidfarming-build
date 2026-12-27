package app.androidfarming;

import app.androidfarming.backup.Backup;
import app.androidfarming.authenticator.AuthenticatorActivity;
import app.androidfarming.update.AppUpdate;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import app.androidfarming.Dialogs;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;

/* loaded from: classes.dex */
public class MainActivity extends BaseActivity {
    static final int REQ_CREDENTIALS = 92;
    private static final String STATE_PENDING_CREDENTIALS = "pending_credentials";
    private Account pendingCredentials;
    private TextView addButton;
    private ImageButton backButton;
    private View bottomBar;
    private TextView emptyBody;
    private TextView emptyTitle;
    private View emptyView;
    private ImageButton linkIcon;
    private LinearLayout list;
    private OrderPanelView orderView;
    private View listScroll;
    private boolean orderActive;
    private int markedCount;
    private EditText searchBox;
    private String pageQuery = "";
    private boolean opening;
    private String parentId;
    private LinearLayout selectBar;
    private TextView selectCount;
    private boolean selecting;
    /** The group chosen on the Accounts list (GroupUi.ALL shows every account). */
    private String groupFilter = GroupUi.ALL;
    private TextView selectGroup;
    private TextView selectExport;
    /** Whether the "Limited accounts" group at the end of the Accounts list is open. */
    private boolean limitedOpen;
    /** Items that span the full width of the list (not placed in a grid cell). Rebuilt on every refresh. */
    private final java.util.Set<View> wideViews = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<View, Boolean>());
    private AccountStore store;
    private TextView subtitleView;
    private LinearLayout tabBar;
    private FrameLayout drawerOverlay;
    private LinearLayout drawerPanel;
    private View drawerScrim;
    private int drawerWidth;
    private TextView titleView;
    private ImageButton usersIcon;
    private List<Account> headerAll = new ArrayList();
    private final HashMap<String, Integer> counts = new HashMap<>();
    private boolean animateTiles = true;
    /** Which account section is shown: accounts, safe, disabled, servers or repair. */

    private String activeSection = "accounts";
    private boolean repairMode;
    private String tab = "accounts";
    private final TextView[] tabViews = new TextView[3];
    private boolean addVisible = true;
    private final LinkedHashSet<String> selected = new LinkedHashSet<>();

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public /* bridge */ /* synthetic */ void onPause() {
        super.onPause();
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public /* bridge */ /* synthetic */ void setContentView(View view) {
        super.setContentView(view);
    }


    private void newPage() {
        final Account find = this.store.find(this.parentId);
        if (find == null || find.userId == null) {
            return;
        }
        // Ask for a name first, so every page is easy to tell apart in the list.
        Dialogs.pageName(this, getString(R.string.main_new_page), new Dialogs.PageNameCallback() {
            @Override
            public void onName(String name) {
                Account createPage = MainActivity.this.store.createPage(find, find.userId, name);
                if (createPage == null) {
                    Ui.toast(MainActivity.this, MainActivity.this.store.pagesBlocked(find) ? R.string.emergency_no_pages : R.string.account_limit);
                } else {
                    MainActivity.this.open(createPage);
                }
            }
        });
    }

    @Override // app.androidfarming.BaseActivity
    public void styleSystemBars() {
        super.styleSystemBars();
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onCreate(Bundle bundle) {
        followPhoneRotation(this);
        super.onCreate(bundle);
        AuthenticatorActivity.migrateAccountKeys(this);
        this.store = AccountStore.get(this);
        // Asked on every launch (one request), so the offer shows as soon as the app opens.
        AppUpdate.check(this, true, new AppUpdate.Callback() {
            @Override
            public void done(AppUpdate.Found found) {
                AppUpdate.offerOnce(MainActivity.this, found);
            }
        });
        // Unsaved new pages from an earlier run are dropped: only a saved page is kept.
        this.store.discardDrafts();
        // Sessions lost since the last run come back from their last working login, automatically.
        this.store.recoverAll();
        // Keeps the automatic session monitor armed (on by default, every 6 hours).
        AccountCheck.schedule(this);
        // Ask for notification permission once, on the first start (Android 13+).
        Perms.autoAskNotifications(this);
        if (bundle != null) {
            // The process was killed while a credentials screen was open: find the account it was acting on again
            this.pendingCredentials = findSaved(bundle.getString(STATE_PENDING_CREDENTIALS));
        }
        DriveSync.startPeriodic(this);
        this.tab = DesktopActivity.isOpen() ? "order" : "accounts";
        String startTab = getIntent() == null ? null : getIntent().getStringExtra("tab");
        if ("accounts".equals(startTab) || "pages".equals(startTab) || ("order".equals(startTab) && DesktopActivity.isOpen())) {
            this.tab = startTab;
        }
        setContentView(buildUi());
        if (bundle == null) {
            getWindow().getDecorView().postDelayed(new Runnable() { // from class: app.androidfarming.MainActivity.1
                @Override // java.lang.Runnable
                public void run() {
                    if (!MainActivity.this.isFinishing()) {
                        Perms.promptIfNeeded(MainActivity.this);
                    }
                }
            }, 600L);
        }
    }

    @Override // app.androidfarming.BaseActivity, android.app.Activity
    public void onResume() {
        super.onResume();
        this.opening = false;
        this.tabBar.setVisibility(View.GONE);
        this.orderActive = false;
        try {
            refresh();
        } catch (RuntimeException e) {
            // A screen error must not close the whole app; it is recorded for Settings > About > Last error.
            CrashLog.record("resume", e);
        }
    }

    @Override // android.app.Activity
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (this.pendingCredentials != null) {
            outState.putString(STATE_PENDING_CREDENTIALS, this.pendingCredentials.id);
        }
    }

    /** The saved account with this id, or null when there is no id or the account was removed. */
    private Account findSaved(String id) {
        return id == null ? null : this.store.find(id);
    }

    private ImageButton plainIcon(int i, int i2, View.OnClickListener onClickListener) {
        ImageButton iconButton = Ui.iconButton(this, i, i2, R.color.text);
        iconButton.setOnClickListener(onClickListener);
        return iconButton;
    }

    private View buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(Ui.color(this, R.color.bg));

        // A compact, consistent header shared by the Accounts and Pages screens.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(Ui.color(this, R.color.surface));
        header.setPadding(Ui.contentInset(this), Ui.dp(this, 6), Ui.contentInset(this), Ui.dp(this, 6));

        this.backButton = plainIcon(R.drawable.ic_back, R.string.back, v -> exitAccount());
        this.backButton.setVisibility(View.GONE);
        header.addView(this.backButton, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));

        // A visible menu affordance sits over the brand mark; the entire logo tile opens the drawer.
        FrameLayout menuButton = new FrameLayout(this);
        menuButton.setBackground(Ui.ripple(this,
                Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 14)), 14));
        menuButton.setClickable(true);
        menuButton.setFocusable(true);
        menuButton.setContentDescription("Open navigation menu");
        menuButton.setVisibility(DesktopActivity.isOpen() ? View.GONE : View.VISIBLE);
        ImageView logo = new ImageView(this);
        Ui.setPrimaryLogo(logo, this);
        FrameLayout.LayoutParams logoInside = new FrameLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34), Gravity.CENTER);
        menuButton.addView(logo, logoInside);

        // Keep the brand mark clean: the logo itself opens the navigation drawer.
        menuButton.setOnClickListener(v -> toggleDrawer());
        Ui.pressFeedback(menuButton);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(Ui.dp(this, 50), Ui.dp(this, 50));
        logoLp.rightMargin = Ui.dp(this, 6);
        header.addView(menuButton, logoLp);

        LinearLayout heading = new LinearLayout(this);
        heading.setOrientation(LinearLayout.VERTICAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        this.titleView = Ui.text(this, getString(DesktopActivity.isOpen() ? R.string.desk_new_order : R.string.app_name),
                Ui.TEXT_HEADLINE, R.color.text, true);
        this.titleView.setSingleLine(true);
        this.titleView.setEllipsize(TextUtils.TruncateAt.END);
        heading.addView(this.titleView);
        this.subtitleView = Ui.text(this, "", Ui.TEXT_SMALL, R.color.muted, false);
        this.subtitleView.setSingleLine(true);
        heading.addView(this.subtitleView);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));

        // The Computer workspace is intentionally chrome-free: use every vertical pixel for the order workspace.
        boolean computerMode = DesktopActivity.isOpen();
        header.setVisibility(computerMode ? View.GONE : View.VISIBLE);
        screen.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, 68)));
        View headerDivider = Ui.divider(this);
        headerDivider.setVisibility(computerMode ? View.GONE : View.VISIBLE);
        screen.addView(headerDivider);

        // Keep the existing tab state logic, but remove the visible tab strip.
        buildTabs();
        this.tabBar.setVisibility(View.GONE);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.contentInset(this), Ui.dp(this, 12), Ui.contentInset(this), Ui.dp(this, 120));
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));

        this.searchBox = new EditText(this);
        this.searchBox.setSingleLine(true);
        this.searchBox.setHint(R.string.search_pages_hint);
        this.searchBox.setTextSize(2, Ui.TEXT_BODY);
        this.searchBox.setTextColor(Ui.color(this, R.color.text));
        this.searchBox.setHintTextColor(Ui.color(this, R.color.muted));
        this.searchBox.setBackground(Ui.ripple(this, Ui.card(this, Ui.RADIUS_M), Ui.RADIUS_M));
        this.searchBox.setPadding(Ui.dp(this, 16.0f), 0, Ui.dp(this, 16.0f), 0);
        this.searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int st, int before, int count) {}
            @Override public void afterTextChanged(Editable value) {
                MainActivity.this.pageQuery = value.toString().trim();
                MainActivity.this.refresh();
            }
        });
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
        searchLp.bottomMargin = Ui.dp(this, 12);
        content.addView(this.searchBox, searchLp);

        this.list = new LinearLayout(this);
        this.list.setOrientation(LinearLayout.VERTICAL);
        content.addView(this.list, new LinearLayout.LayoutParams(-1, -2));
        this.emptyView = buildEmpty();
        LinearLayout.LayoutParams emptyLp = new LinearLayout.LayoutParams(-1, -2);
        emptyLp.topMargin = Ui.dp(this, 44);
        content.addView(this.emptyView, emptyLp);
        this.listScroll = scroll;

        this.orderView = new OrderPanelView(this);
        this.orderView.setVisibility(View.GONE);
        screen.addView(this.orderView, new LinearLayout.LayoutParams(-1, 0, 1));

        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(screen, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setGravity(Gravity.CENTER_HORIZONTAL);
        bottom.setBackgroundColor(Ui.color(this, R.color.surface));
        bottom.setPadding(Ui.contentInset(this), Ui.dp(this, 8), Ui.contentInset(this), Ui.dp(this, 8));
        View topDivider = Ui.divider(this);
        bottom.addView(topDivider, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1.0f))));
        this.addButton = Ui.primaryButton(this, "", R.color.primary);
        this.addButton.setTextSize(Ui.TEXT_BODY);
        this.addButton.setMinHeight(Ui.dp(this, 52.0f));
        this.addButton.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        this.addButton.setElevation(Ui.dp(this, 2.0f));
        this.addButton.setClipToOutline(true);
        Ui.roundOutline(this, 16.0f);
        this.addButton.setOnClickListener(v -> onAdd());
        bottom.addView(this.addButton, new LinearLayout.LayoutParams(-1, Ui.dp(this, 52)));
        TextView copyright = Ui.text(this, "© Android Farming", Ui.TEXT_CAPTION, R.color.muted, false);
        copyright.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams copyrightLp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 22));
        copyrightLp.topMargin = Ui.dp(this, 4);
        bottom.addView(copyright, copyrightLp);
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        this.bottomBar = bottom;

        this.selectBar = new LinearLayout(this);
        this.selectBar.setOrientation(LinearLayout.HORIZONTAL);
        this.selectBar.setGravity(Gravity.CENTER_VERTICAL);
        this.selectBar.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        this.selectBar.setBackground(Ui.ripple(this, Ui.card(this, Ui.RADIUS_L), Ui.RADIUS_L));
        this.selectBar.setElevation(Ui.dp(this, 4));
        Ui.roundOutline(this, 16.0f);
        this.selectBar.setVisibility(View.GONE);

        TextView cancel = Ui.textButton(this, getString(R.string.cancel), R.color.muted);
        cancel.setOnClickListener(v -> exitSelection());
        this.selectBar.addView(cancel);
        this.selectGroup = Ui.textButton(this, "Group", R.color.primary_text);
        this.selectGroup.setOnClickListener(v -> groupSelected());
        this.selectBar.addView(this.selectGroup);
        this.selectExport = Ui.textButton(this, "Export", R.color.primary_text);
        this.selectExport.setOnClickListener(v -> exportSelected());
        this.selectBar.addView(this.selectExport);
        this.selectCount = Ui.primaryButton(this, "", R.color.primary);
        this.selectCount.setOnClickListener(v -> openSelected());
        LinearLayout.LayoutParams countLp = new LinearLayout.LayoutParams(-2, -2);
        countLp.leftMargin = Ui.dp(this, 4);
        this.selectBar.addView(this.selectCount, countLp);
        FrameLayout.LayoutParams selectLp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        selectLp.bottomMargin = Ui.dp(this, 18);
        root.addView(this.selectBar, selectLp);
        buildNavigationDrawer(root);
        return root;
    }

    @Override // android.app.Activity
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String requested = intent == null ? null : intent.getStringExtra("tab");
        if ("accounts".equals(requested) || "pages".equals(requested)) {
            this.tab = requested;
            this.parentId = null;
            this.animateTiles = true;
            Prefs.setTab(this, requested);
            refresh();
        }
    }


    /** Opens the app navigation from the logo, using a lightweight Facebook-style side drawer. */
    private void buildNavigationDrawer(FrameLayout root) {
        this.drawerWidth = Math.min(Ui.dp(this, 340),
                Math.max(Ui.dp(this, 280), getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 48)));
        this.drawerOverlay = new FrameLayout(this);
        this.drawerOverlay.setVisibility(View.GONE);
        this.drawerScrim = new View(this);
        this.drawerScrim.setBackgroundColor(0x66000000);
        this.drawerScrim.setOnClickListener(v -> closeDrawer());
        this.drawerOverlay.addView(this.drawerScrim, new FrameLayout.LayoutParams(-1, -1));

        this.drawerPanel = new LinearLayout(this);
        this.drawerPanel.setOrientation(LinearLayout.VERTICAL);
        this.drawerPanel.setBackgroundColor(Ui.color(this, R.color.surface));
        this.drawerPanel.setElevation(Ui.dp(this, 6));
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(this.drawerWidth, -1, Gravity.LEFT);
        this.drawerOverlay.addView(this.drawerPanel, panelParams);

        LinearLayout drawerHeader = new LinearLayout(this);
        drawerHeader.setOrientation(LinearLayout.HORIZONTAL);
        drawerHeader.setGravity(Gravity.CENTER_VERTICAL);
        drawerHeader.setPadding(Ui.dp(this, 20), Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 16));
        ImageView mark = new ImageView(this);
        Ui.setPrimaryLogo(mark, this);
        drawerHeader.addView(mark, new LinearLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setPadding(Ui.dp(this, 14), 0, 0, 0);
        brand.addView(Ui.text(this, getString(R.string.app_name), Ui.TEXT_HEADLINE, R.color.text, true));
        brand.addView(Ui.text(this, "All tools in one place", Ui.TEXT_SMALL, R.color.muted, false));
        drawerHeader.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        this.drawerPanel.addView(drawerHeader);
        this.drawerPanel.addView(Ui.divider(this));

        ScrollView menuScroll = new ScrollView(this);
        menuScroll.setFillViewport(true);
        menuScroll.setVerticalScrollBarEnabled(false);
        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 18));
        menuScroll.addView(menu, new ScrollView.LayoutParams(-1, -2));

        addDrawerSection(menu, "MAIN");
        addDrawerItem(menu, R.drawable.ic_accounts, getString(R.string.main_accounts), () -> switchMainTab("accounts"));
        addDrawerItem(menu, R.drawable.ic_pages, getString(R.string.main_pages), () -> switchMainTab("pages"));

        addDrawerSection(menu, "TOOLS");
        addDrawerItem(menu, R.drawable.ic_desktop, getString(R.string.desktop_mode_title), () -> {
            closeDrawer();
            ModeSwitch.to(MainActivity.this, true);
        });
        addDrawerItem(menu, R.drawable.ic_link, getString(R.string.menu_saved_links), () ->
                openDrawerActivity(new Intent(this, LinksActivity.class)));
        addDrawerItem(menu, R.drawable.ic_account_check, getString(R.string.account_check), () ->
                openDrawerActivity(new Intent(this, AccountCheckActivity.class)));
        addDrawerItem(menu, R.drawable.ic_settings, getString(R.string.own_services_title), () ->
                openDrawerActivity(new Intent(this, OwnServicesActivity.class)));
        addDrawerItem(menu, R.drawable.ic_account_check, "Local Text Scan Lab", () ->
                openDrawerActivity(new Intent(this, TextScanLabActivity.class)));

        addDrawerSection(menu, "APP");
        addDrawerItem(menu, R.drawable.ic_settings, getString(R.string.desk_settings), () ->
                openDrawerActivity(new Intent(this, SettingsActivity.class)));

        this.drawerPanel.addView(menuScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView footer = Ui.text(this, "© Android Farming", Ui.TEXT_CAPTION, R.color.muted, false);
        footer.setPadding(Ui.dp(this, 20), Ui.dp(this, 14), Ui.dp(this, 20), Ui.dp(this, 18));
        this.drawerPanel.addView(Ui.divider(this));
        this.drawerPanel.addView(footer);
        root.addView(this.drawerOverlay, new FrameLayout.LayoutParams(-1, -1));
    }

    private void addDrawerSection(LinearLayout parent, String label) {
        TextView heading = Ui.text(this, label, Ui.TEXT_CAPTION, R.color.muted, true);
        heading.setLetterSpacing(0.08f);
        heading.setPadding(Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 8));
        parent.addView(heading);
    }

    private void addDrawerItem(LinearLayout parent, int iconResource, String label, Runnable action) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setMinimumHeight(Ui.dp(this, 56));
        item.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        item.setBackground(Ui.ripple(this, Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 12)), 12));

        FrameLayout iconTile = new FrameLayout(this);
        iconTile.setBackground(Ui.shape(Ui.color(this, R.color.primary_light), Ui.dp(this, 12)));
        ImageView glyph = new ImageView(this);
        glyph.setImageResource(iconResource);
        glyph.setColorFilter(Ui.color(this, R.color.primary_text));
        glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconTile.addView(glyph, new FrameLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22), Gravity.CENTER));
        item.addView(iconTile, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));

        TextView title = Ui.text(this, label, Ui.TEXT_BODY, R.color.text, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        titleLp.leftMargin = Ui.dp(this, 14);
        item.addView(title, titleLp);

        ImageView chevron = new ImageView(this);
        chevron.setImageResource(R.drawable.ic_chevron_right);
        chevron.setColorFilter(Ui.color(this, R.color.muted));
        chevron.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        item.addView(chevron, new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)));
        item.setOnClickListener(v -> action.run());
        parent.addView(item, new LinearLayout.LayoutParams(-1, -2));
    }

    private void toggleDrawer() {
        if (this.drawerOverlay == null) return;
        if (this.drawerOverlay.getVisibility() == View.VISIBLE) closeDrawer();
        else {
            this.drawerOverlay.setVisibility(View.VISIBLE);
            this.drawerPanel.setTranslationX(-this.drawerWidth);
            this.drawerPanel.animate().cancel();
            this.drawerPanel.animate().translationX(0).setDuration(190).start();
            this.drawerScrim.setAlpha(0f);
            this.drawerScrim.animate().alpha(1f).setDuration(190).start();
        }
    }

    private void closeDrawer() {
        if (this.drawerOverlay == null || this.drawerOverlay.getVisibility() != View.VISIBLE) return;
        this.drawerPanel.animate().cancel();
        this.drawerScrim.animate().cancel();
        this.drawerPanel.animate().translationX(-this.drawerWidth).setDuration(160).withEndAction(() -> {
            if (this.drawerOverlay != null) this.drawerOverlay.setVisibility(View.GONE);
        }).start();
        this.drawerScrim.animate().alpha(0f).setDuration(160).start();
    }

    private void openDrawerActivity(Intent intent) {
        closeDrawer();
        startActivity(intent);
    }

    private void switchMainTab(String key) {
        closeDrawer();
        if (!this.tab.equals(key) || this.parentId != null) {
            this.tab = key;
            this.parentId = null;
            Prefs.setTab(this, key);
            this.animateTiles = false;
            exitSelectionQuiet();
            refresh();
        }
    }

    private View buildTabs() {
        this.tabBar = new LinearLayout(this);
        this.tabBar.setOrientation(LinearLayout.HORIZONTAL);
        this.tabBar.setGravity(Gravity.CENTER_VERTICAL);
        this.tabBar.setBackgroundColor(Ui.color(this, R.color.bg));
        String[] keys = {"accounts", "pages", "settings"};
        String[] labels = {getString(R.string.main_accounts), getString(R.string.main_pages), getString(R.string.desk_settings)};
        for (int i = 0; i < keys.length; i++) {
            final String key = keys[i];
            TextView item = Ui.text(this, labels[i], Ui.TEXT_BODY, R.color.muted, true);
            item.setGravity(Gravity.CENTER);
            item.setSingleLine(true);
            item.setClickable(true);
            item.setOnClickListener(v -> {
                if ("settings".equals(key)) {
                    startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                } else if (!MainActivity.this.tab.equals(key)) {
                    MainActivity.this.tab = key;
                    Prefs.setTab(MainActivity.this, key);
                    MainActivity.this.animateTiles = false;
                    MainActivity.this.exitSelectionQuiet();
                    MainActivity.this.refresh();
                    MainActivity.this.styleTabs();
                }
            });
            this.tabViews[i] = item;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            this.tabBar.addView(item, lp);
        }
        return this.tabBar;
    }

    private void styleTabs() {
        String[] keys = {"accounts", "pages", "settings"};
        for (int i = 0; i < this.tabViews.length && i < keys.length; i++) {
            TextView item = this.tabViews[i];
            if (item == null) continue;
            boolean active = keys[i].equals(this.tab);
            item.setTextColor(Ui.color(this, active ? R.color.primary_text : R.color.muted));
            item.setTextSize(2, active ? Ui.TEXT_BODY : Ui.TEXT_SMALL);
            item.setBackground(active
                    ? Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, 6))
                    : Ui.shape(Ui.color(this, R.color.bg), Ui.dp(this, 6)));
            item.setElevation(0);
        }
    }

    /** The one small row that holds every limited account: closed by default, count on the right. */
    /** True when the last account check found this account suspended, disabled or waiting for verification. */
    private boolean isSuspended(Account account) {
        if (account.isPage()) {
            return false;
        }
        String status = AccountCheck.status(this, account.id);
        return AccountCheck.SUSPENDED.equals(status) || AccountCheck.CHECKPOINT.equals(status);
    }

    /** The box inside the Emergency safe group that holds the suspended and disabled accounts, marked as such. */
    private View buildSuspendedBox(List<Account> suspended, List<Account> ordered) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 16.0f);
        box.setPadding(pad, pad, pad, pad);
        GradientDrawable background = Ui.shape(Ui.color(this, R.color.danger_soft), Ui.dp(this, Ui.RADIUS_CARD));
        background.setStroke(Ui.dp(this, 1.0f), Ui.color(this, R.color.danger));
        box.setBackground(background);
        LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(-1, -2);
        boxParams.bottomMargin = Ui.dp(this, 12.0f);
        box.setLayoutParams(boxParams);
        box.addView(CardUi.label(this, getString(R.string.suspended_section, suspended.size()), 16.0f, R.color.danger, true));
        box.addView(CardUi.label(this, getString(R.string.suspended_hint), 13.0f, R.color.muted, false));
        for (Account account : suspended) {
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
            cardParams.topMargin = Ui.dp(this, 10.0f);
            box.addView(buildCard(account, ordered), cardParams);
        }
        this.wideViews.add(box);
        return box;
    }

    /** A small Open button: enters the main ID of the account in its browser. */
    private View openRow(final Account account) {
        TextView chip = CardUi.label(this, getString(R.string.open_account), 14.0f, R.color.primary, true);
        chip.setMinHeight(Ui.dp(this, 48.0f));
        chip.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 10.0f), Ui.dp(this, 16.0f), Ui.dp(this, 10.0f));
        chip.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 10.0f)));
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                open(account);
            }
        });
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.END);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.topMargin = Ui.dp(this, 8.0f);
        row.addView(chip, params);
        return row;
    }

    private View buildLimitedGroup(int count) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setMinimumHeight(Ui.dp(this, 68.0f));
        row.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 12.0f), Ui.dp(this, 12.0f), Ui.dp(this, 12.0f));
        row.setBackground(Ui.ripple(this, Ui.card(this, Ui.RADIUS_CARD), Ui.RADIUS_CARD));
        row.setElevation(Ui.dp(this, 2.0f));
        Ui.roundOutline(this, 16.0f);
        ImageView icon = Ui.icon(this, R.drawable.ic_alert, 22, R.color.danger);
        FrameLayout iconTile = new FrameLayout(this);
        iconTile.setBackground(Ui.shape(Ui.color(this, R.color.danger_soft), Ui.dp(this, 12.0f)));
        iconTile.addView(icon, new FrameLayout.LayoutParams(Ui.dp(this, 22.0f), Ui.dp(this, 22.0f), Gravity.CENTER));
        row.addView(iconTile, new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(Ui.dp(this, 12.0f), 0, 0, 0);
        text.addView(CardUi.label(this, getString(R.string.limited_section), 15.0f, R.color.text, true));
        text.addView(CardUi.label(this, getString(R.string.limited_hint), 12.0f, R.color.muted, false));
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView pill = CardUi.label(this, String.valueOf(count), 12.0f, R.color.danger, true);
        pill.setBackground(Ui.shape(Ui.color(this, R.color.danger_soft), Ui.dp(this, Ui.RADIUS_PILL)));
        pill.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 4.0f), Ui.dp(this, 10.0f), Ui.dp(this, 4.0f));
        row.addView(pill, new LinearLayout.LayoutParams(-2, -2));
        TextView chevron = CardUi.label(this, this.limitedOpen ? "\u25B4" : "\u25BE", 16.0f, R.color.muted, true);
        chevron.setPadding(Ui.dp(this, 10.0f), 0, Ui.dp(this, 6.0f), 0);
        row.addView(chevron, new LinearLayout.LayoutParams(-2, -2));
        row.setOnClickListener(v -> {
            this.limitedOpen = !this.limitedOpen;
            this.animateTiles = false;
            refresh();
        });
        this.wideViews.add(row);
        return row;
    }

    /** Facebook pages are named "Page 1, 2, 3" and profiles "Facebook 1, 2, 3", in the order of the list. */
    private String displayName(Account account, List<Account> list) {
        if (account.plat() != Platform.FACEBOOK) {
            return account.name;
        }
        int n = 0;
        for (Account other : list) {
            if (other.plat() == Platform.FACEBOOK && other.isPage() == account.isPage()) {
                n++;
                if (other.id.equals(account.id)) {
                    return (account.isPage() ? "Page " : "Facebook ") + n;
                }
            }
        }
        return account.name;
    }

    private View buildSection(final Account account, int i, List<Account> list) {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(0);
        linearLayout.setGravity(16);
        linearLayout.setClickable(true);
        linearLayout.setPadding(Ui.dp(this, 4.0f), Ui.dp(this, 8.0f), Ui.dp(this, 4.0f), Ui.dp(this, 2.0f));
        linearLayout.addView(CardUi.label(this, displayName(account, list), 14.0f, R.color.muted, true), new LinearLayout.LayoutParams(0, -2, 1.0f));
        linearLayout.addView(CardUi.label(this, i + (i == 1 ? " page" : " pages"), 13.0f, R.color.muted, false), new LinearLayout.LayoutParams(-2, -2));
        linearLayout.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.MainActivity.10
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (!MainActivity.this.selecting) {
                    MainActivity.this.enterAccount(account);
                }
            }
        });
        return linearLayout;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private List<View> buildGrouped(List<Account> list, List<Account> list2) {
        ArrayList arrayList = new ArrayList();
        int i = 0;
        // Profiles in name order; inside each profile the pages the user used most recently come first.
        List<Account> parents = new ArrayList<>();
        for (Account candidate : list) {
            if (!candidate.isPage()) {
                parents.add(candidate);
            }
        }
        Collections.sort(parents, new Comparator<Account>() {
            @Override
            public int compare(Account a, Account b) {
                return text(displayName(a, list)).compareToIgnoreCase(text(displayName(b, list)));
            }
        });
        for (Account account : parents) {
            if (!account.isPage()) {
                ArrayList arrayList2 = new ArrayList();
                for (Account account2 : list) {
                    if (account2.isPage() && !account2.flagged && account.id.equals(account2.parentId)) {
                        arrayList2.add(account2);
                    }
                }
                Collections.sort((List<Account>) arrayList2, new Comparator<Account>() {
                    @Override
                    public int compare(Account a, Account b) {
                        int byTime = Long.compare(b.lastUsed, a.lastUsed);
                        return byTime != 0 ? byTime : text(a.name).compareToIgnoreCase(text(b.name));
                    }
                });
                if (!arrayList2.isEmpty()) {
                    arrayList.add(buildSection(account, arrayList2.size(), list2));
                    Iterator it = arrayList2.iterator();
                    int i2 = i;
                    while (it.hasNext()) {
                        arrayList.add(buildCard((Account) it.next(), list2));
                        i2++;
                    }
                    i = i2;
                }
            }
        }
        // Saved pages whose login was removed stay visible as an Unassigned group until they
        // reconnect to the same Facebook user id on the next sign-in.
        List<Account> unassigned = new ArrayList<>();
        for (Account page : list) {
            if (page.isPage() && !page.flagged && AccountStore.byId(list, page.parentId) == null) {
                unassigned.add(page);
            }
        }
        if (!unassigned.isEmpty()) {
            arrayList.add(Ui.sectionTitle(this, "Unassigned pages  ·  " + unassigned.size()));
            for (Account page : unassigned) {
                arrayList.add(buildCard(page, list2));
                i++;
            }
        }
        this.markedCount = i;
        return arrayList;
    }

    private View buildEmpty() {
        this.emptyTitle = Ui.text(this, "", Ui.TEXT_HEADLINE, R.color.text, true);
        this.emptyBody = Ui.text(this, "", Ui.TEXT_BODY + 1f, R.color.muted, false);
        return Ui.emptyState(this, R.drawable.ic_users, this.emptyTitle, this.emptyBody);
    }

    public void refresh() {
        // Desktop: the text is made larger once the new views are built (posted, so they exist by then).
        this.listScroll.post(new Runnable() {
            @Override
            public void run() {
                enlargeForDesktop(getWindow().getDecorView());
            }
        });
        this.wideViews.clear();
        boolean smm = "order".equals(this.tab);
        this.listScroll.setVisibility(smm ? 8 : 0);
        this.orderView.setVisibility(smm ? 0 : 8);
        this.bottomBar.setVisibility(smm ? 8 : 0);
        if (smm) {
            if (!this.orderActive) {
                this.orderActive = true;
                this.orderView.activate();
            }
            this.tabBar.setVisibility(View.GONE);
            styleTabs();
            return;
        }
        this.orderActive = false;
        // The numbering check reads the account file, so it runs in the background; the list refreshes only if it changed.
        final AccountStore store = this.store;
        BgWork.run(new Runnable() {
            @Override
            public void run() {
                if (store.renumberIfNeeded()) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            MainActivity.this.refresh();
                        }
                    });
                }
            }
        });
        final List<String> emptyIds = new ArrayList<>();
        List<Account> beforeRepair = this.store.all();
        java.util.Set<String> repairOwners = new java.util.HashSet<>();
        for (Account account : beforeRepair) {
            if (account.isPage() && !account.signedIn()) {
                String ownerId = account.parentId == null ? account.id : account.parentId;
                if (repairOwners.add(ownerId)) {
                    this.store.markLoginRequired(account.id);
                }
            } else if (!account.isPage() && !account.signedIn()
                    && repairOwners.add(account.id)) {
                this.store.markLoginRequired(account.id);
            }
        }
        final List<Account> all = this.store.all();
        for (Account account : all) {
            if (account.isEmpty() && System.currentTimeMillis() - account.created > 60000
                    && (account.isPage() || pageCountIn(all, account.id) == 0)) {
                emptyIds.add(account.id);
            }
        }
        if (!emptyIds.isEmpty()) {
            // Removing writes the account file, so it happens in the background; the list is shown again after.
            BgWork.run(() -> {
                for (String id : emptyIds) {
                    MainActivity.this.store.remove(id);
                }
                runOnUiThread(() -> MainActivity.this.refresh());
            });
        }
        this.counts.clear();
        for (Account account2 : all) {
            if (account2.isPage() && account2.parentId != null) {
                Integer num = this.counts.get(account2.parentId);
                this.counts.put(account2.parentId, Integer.valueOf(num == null ? 1 : num.intValue() + 1));
            }
        }
        List<Account> ordered = ordered(all);
        this.list.removeAllViews();
        this.selected.retainAll(idsOf(ordered));
        ArrayList arrayList = new ArrayList();
        Account byId = this.parentId == null ? null : AccountStore.byId(all, this.parentId);
        if (this.parentId != null && byId == null) {
            this.parentId = null;
        }
        if (byId == null) {
            // Accounts tab: only real accounts (pages are never counted here, and empty placeholders still signing in are hidden)
            for (Account account3 : ordered) {
                if (AccountStore.isCountedAccount(account3)) {
                    arrayList.add(account3);
                }
            }
            // Oldest "last page added" at the top, newest at the bottom (display only, stored data unchanged)
            java.util.Collections.sort(arrayList, new java.util.Comparator<Account>() {
                @Override
                public int compare(Account a, Account b) {
                    // Serial order (Facebook 1, 2, 3...); custom names go last, in the old activity order
                    int sa = AccountStore.serialOf(a);
                    int sb = AccountStore.serialOf(b);
                    if (sa != sb) {
                        return Integer.compare(sa, sb);
                    }
                    return Long.compare(activityKey(a, all), activityKey(b, all));
                }
            });
        } else {
            arrayList.add(byId);
            for (Account account4 : ordered) {
                if (account4.isPage() && byId.id.equals(account4.parentId)) {
                    arrayList.add(account4);
                }
            }
        }
        if (byId == null && !"pages".equals(this.tab) && Servers.isSection(this.groupFilter)) {
            // Servers and Safe area show the accounts that belong to them, worked out from every account.
            List<Account> sectionMembers = Servers.members(all, this.groupFilter);
            if (Servers.FILTER_SAFE.equals(this.groupFilter)) {
                // A checkpointed/suspended 15-page account is protected in Safe area even though
                // its page count also meets the automatic server threshold.
                for (Account candidate : all) {
                    if (!candidate.isPage() && !Servers.isDisabled(candidate)
                            && isSuspended(candidate) && !sectionMembers.contains(candidate)) {
                        sectionMembers.add(candidate);
                    }
                }
            }
            arrayList.retainAll(sectionMembers);
        } else if (byId == null && !"pages".equals(this.tab) && this.groupFilter != GroupUi.ALL) {
            // A user group that no longer has any account goes back to showing everything.
            // The Servers and Safe area sections stay selected and simply show an empty list.
            if (GroupUi.apply(arrayList, this.groupFilter).isEmpty()) {
                this.groupFilter = GroupUi.ALL;
            } else {
                arrayList.retainAll(GroupUi.apply(arrayList, this.groupFilter));
            }
        }
        this.headerAll = all;
        updateHeader(byId, arrayList.size());
        // The summary card below already shows the account and page totals, so the header line is only for an open account.
        this.subtitleView.setVisibility(byId == null ? 8 : 0);
        if (byId != null) {
            arrayList.remove(0);
        }
        if (!Perms.allGranted(this)) {
            this.list.addView(buildPermBanner());
        }
        if (byId == null && backupFailing()) {
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
            bp.bottomMargin = Ui.dp(this, 12.0f);
            this.list.addView(buildBackupBanner(), bp);
        }
        if (byId == null && searchHits(ordered) == null) {
            LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(-1, -2);
            summaryParams.bottomMargin = Ui.dp(this, 12.0f);
            View summary = buildSummary(all);
            this.wideViews.add(summary);
            this.list.addView(summary, summaryParams);
        }
        if (byId == null && !this.tab.equals("pages") && !this.selecting && searchHits(ordered) == null) {
            this.list.addView(buildTools(all));
        }
        ArrayList arrayList2 = new ArrayList();
        boolean z = byId == null && this.tab.equals("pages");
        // On the desktop each tab is its own window, so the tab bar is not needed.
        this.tabBar.setVisibility(byId == null && !DesktopActivity.isOpen() ? 0 : 8);
        this.searchBox.setVisibility(byId == null && this.tab.equals("pages") ? 0 : 8);
        styleTabs();
        List<Account> hits = searchHits(ordered);
        if (hits != null) {
            for (Account hit : hits) {
                arrayList2.add(buildCard(hit, ordered));
            }
        } else if (z) {
            // Pages of a disabled account leave this list and come back when the account is enabled.
            List<Account> visible = new ArrayList<>();
            for (Account a : ordered) {
                if (!pageUnderDisabled(all, a)) {
                    visible.add(a);
                }
            }
            List<Account> healthy = new ArrayList<>();
            List<Account> broken = new ArrayList<>();
            for (Account a : visible) {
                boolean bad = a.isPage() && (a.flagged || AccountStore.lockedOut(all, a));
                (bad ? broken : healthy).add(a);
            }
            int lockedCount = 0;
            for (Account a : all) {
                if (!a.isPage() && a.locked) {
                    lockedCount++;
                }
            }
            arrayList2.add(repairBar(broken.size(), lockedCount));
            if (this.repairMode) {
                arrayList2.addAll(buildRepair(all, broken));
                this.subtitleView.setText(broken.size() + " to repair");
            } else {
                // Locked profiles and their pages live under Repair only.
                List<Account> normalPages = new ArrayList<>();
                for (Account a : healthy) {
                    if (!AccountStore.lockedOut(all, a)) {
                        normalPages.add(a);
                    }
                }
                arrayList2.addAll(buildGrouped(normalPages, visible));
                this.subtitleView.setText(this.markedCount + (this.markedCount == 1 ? " page" : " pages"));
            }
        } else if (byId == null) {
            // Sections, in order: Safe area, Servers, then Accounts.
            List<Account> normal = new ArrayList<>();
            List<Account> safe = new ArrayList<>();
            List<Account> servers = new ArrayList<>();
            List<Account> disabled = new ArrayList<>();
            List<Account> repairPages = new ArrayList<>();
            for (Account candidate : all) {
                if (candidate.isPage()
                        && (candidate.flagged || AccountStore.lockedOut(all, candidate))) {
                    repairPages.add(candidate);
                }
            }
            int repairProfiles = 0;
            for (Account candidate : all) {
                if (!candidate.isPage() && candidate.locked) {
                    repairProfiles++;
                }
            }
            for (Object item : arrayList) {
                Account a = (Account) item;
                if (Servers.isDisabled(a)) {
                    disabled.add(a);
                    continue;
                }
                boolean problem = isSuspended(a);
                // Checkpoint/suspended accounts remain protected in Safe area; once resolved,
                // the automatic 15-page server rule applies on the next refresh.
                if (!problem && Servers.isServer(all, a)) {
                    servers.add(a);
                } else if (problem || Servers.isSafe(all, a)) {
                    safe.add(a);
                } else {
                    normal.add(a);
                }
            }
            // Back on the top-level list, no server session is open any more.
            Servers.serverSession = null;
            // One section at a time, chosen with the three-part bar at the top of the list.
            arrayList2.add(segmentBar(normal.size(), safe.size(), disabled.size(), servers.size(),
                    repairProfiles + repairPages.size()));
            if ("repair".equals(this.activeSection)) {
                arrayList2.addAll(buildRepair(all, repairPages));
                if (repairPages.isEmpty() && repairProfiles == 0) {
                    arrayList2.add(emptyNote("Nothing to repair."));
                }
            } else if ("disabled".equals(this.activeSection)) {
                // Only disabled accounts. Tapping one enters the account; its pages stay closed until it is enabled.
                for (final Account a : disabled) {
                    LinearLayout row = (LinearLayout) sectionRow(a, "Disabled", a.name, "Pages closed", R.color.warn, R.color.warn_soft, null);
                    row.setOnLongClickListener(new View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(View view) {
                            MainActivity.this.showMenu(view, a);
                            return true;
                        }
                    });
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            MainActivity.this.open(a);
                        }
                    });
                    // The three-dot menu holds "Move to Accounts" and "Enable account".
                    final android.widget.ImageButton more = Ui.iconButton(this, R.drawable.ic_more, R.string.more, R.color.muted);
                    more.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            MainActivity.this.showMenu(more, a);
                        }
                    });
                    TextView openDisabled = Ui.textButton(this, "Open", R.color.primary);
                    openDisabled.setSingleLine(true);
                    openDisabled.setMinWidth(Ui.dp(this, 72.0f));
                    openDisabled.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            MainActivity.this.open(a);
                        }
                    });
                    row.addView(openDisabled, new LinearLayout.LayoutParams(-2, -2));
                    row.addView(more, new LinearLayout.LayoutParams(Ui.dp(this, 48.0f), Ui.dp(this, 48.0f)));
                    arrayList2.add(row);
                }
                if (disabled.isEmpty()) {
                    arrayList2.add(emptyNote("No disabled accounts."));
                }
            } else if ("safe".equals(this.activeSection)) {
                // The limit area keeps every account feature: each card is the same as in Accounts.
                for (Account a : safe) {
                    arrayList2.add(this.selecting ? buildCard(a, ordered) : accountRow(a, all));
                }
                if (safe.isEmpty()) {
                    arrayList2.add(emptyNote("No accounts in the safe area."));
                }
            } else if ("servers".equals(this.activeSection)) {
                for (int i = 0; i < servers.size(); i++) {
                    final Account a = servers.get(i);
                    int pages = Servers.pagesIn(all, a.id);
                    View row = sectionRow(a, Servers.serverName(i), a.name, pages + (pages == 1 ? " page" : " pages"), R.color.primary_text, R.color.primary_soft, null);
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            // Opened from the Servers area: this account's pages may open windows.
                            Servers.serverSession = a.id;
                            MainActivity.this.open(a);
                        }
                    });
                    row.setOnLongClickListener(new View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(View view) {
                            MainActivity.this.showServerMenu(a, view);
                            return true;
                        }
                    });
                    arrayList2.add(row);
                }
                if (servers.isEmpty()) {
                    arrayList2.add(emptyNote("No servers yet. An account becomes a server at 15 pages."));
                }
            } else {
                for (Account a : normal) {
                    arrayList2.add(this.selecting ? buildCard(a, ordered) : accountRow(a, all));
                }
                if (normal.isEmpty()) {
                    arrayList2.add(emptyNote("No active accounts."));
                }
            }
        } else {
            // Accounts Facebook limited are kept, but tucked into one group at the end: they open no pages.
            // Suspended or disabled accounts (from the last check) are kept in the same group, in their own box.
            List<Account> limitedAccounts = new ArrayList<>();
            List<Account> suspendedAccounts = new ArrayList<>();
            Iterator it = arrayList.iterator();
            while (it.hasNext()) {
                Account next = (Account) it.next();
                if (byId == null && isSuspended(next)) {
                    suspendedAccounts.add(next);
                } else if (byId == null && next.limitedSince > 0) {
                    limitedAccounts.add(next);
                } else {
                    arrayList2.add(buildCard(next, ordered));
                }
            }
            if (!limitedAccounts.isEmpty() || !suspendedAccounts.isEmpty()) {
                arrayList2.add(buildLimitedGroup(limitedAccounts.size() + suspendedAccounts.size()));
                if (this.limitedOpen) {
                    if (!suspendedAccounts.isEmpty()) {
                        arrayList2.add(buildSuspendedBox(suspendedAccounts, ordered));
                    }
                    for (Account limited : limitedAccounts) {
                        arrayList2.add(buildCard(limited, ordered));
                    }
                }
            }
        }
        if (arrayList2.isEmpty()) {
            this.selecting = false;
        }
        if (z) {
            this.emptyTitle.setText(getString(R.string.main_no_pages));
            this.emptyBody.setText(getString(R.string.main_pages_hint));
        } else {
            this.emptyTitle.setText(R.string.empty_title);
            this.emptyBody.setText(R.string.empty_body);
        }
        this.emptyView.setVisibility(arrayList2.isEmpty() ? 0 : 8);
        placeTiles(arrayList2);
        TextView textView = this.addButton;
        this.addVisible = true;
        if (this.parentId != null) {
            textView.setText(getString(R.string.main_new_page));
        } else if (this.tab.equals("pages")) {
            this.addVisible = false;
        } else {
            textView.setText(R.string.add_account);
        }
        updateSelectUi();
    }

    /** Top summary of the main screen: accounts, pages and how many accounts need attention. */
    private View buildSummary(List<Account> all) {
        int accounts = 0;
        int pages = 0;
        int limitedPages = 0;
        int attention = 0;
        for (Account a : all) {
            if (a.isPage()) {
                if (OwnPages.ownerLimited(all, a)) {
                    limitedPages++; // pages of a limited profile are not opened by runs
                } else {
                    pages++;
                }
                continue;
            }
            if (!AccountStore.isCountedAccount(a)) {
                continue;
            }
            accounts++;
            String st = AccountCheck.status(this, a.id);
            if (a.flagged || AccountCheck.CHECKPOINT.equals(st) || AccountCheck.SUSPENDED.equals(st)
                    || AccountCheck.LOGGED_OUT.equals(st)) {
                attention++;
            }
        }
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setBackground(Ui.ripple(this, Ui.card(this, Ui.RADIUS_CARD), Ui.RADIUS_CARD));
        card.setElevation(Ui.dp(this, 2.0f));
        Ui.roundOutline(this, 16.0f);
        int pad = Ui.dp(this, 18.0f);
        card.setPadding(pad, Ui.dp(this, 16.0f), pad, Ui.dp(this, 16.0f));
        card.addView(statCell(String.valueOf(accounts), getString(R.string.main_stat_accounts), R.color.text),
                new LinearLayout.LayoutParams(0, -2, 1.0f));
        card.addView(divider(this, true), new LinearLayout.LayoutParams(Math.max(1, Ui.dp(this, 1.0f)), -1));
        card.addView(statCell(String.valueOf(pages), getString(R.string.main_stat_pages)
                        + (limitedPages > 0 ? " (+" + limitedPages + " limited)" : ""), R.color.text),
                new LinearLayout.LayoutParams(0, -2, 1.0f));
        card.addView(divider(this, true), new LinearLayout.LayoutParams(Math.max(1, Ui.dp(this, 1.0f)), -1));
        card.addView(statCell(String.valueOf(attention), getString(R.string.main_stat_attention),
                attention > 0 ? R.color.danger : R.color.success), new LinearLayout.LayoutParams(0, -2, 1.0f));
        return card;
    }

    /** A vertical hairline used inside the summary card. */
    private View divider(Context context, boolean vertical) {
        View view = new View(context);
        view.setBackgroundColor(Ui.color(context, R.color.outline));
        view.setLayoutParams(vertical
                ? new LinearLayout.LayoutParams(Math.max(1, Ui.dp(context, 1.0f)), -1)
                : new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(context, 1.0f))));
        return view;
    }

    private View statCell(String value, String label, int valueColor) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(17);
        TextView valueView = Ui.text(this, value, Ui.TEXT_HEADLINE, valueColor, true);
        valueView.setGravity(17);
        cell.addView(valueView);
        TextView labelView = Ui.text(this, label, Ui.TEXT_CAPTION, R.color.muted, false);
        labelView.setGravity(17);
        labelView.setLineSpacing(0.0f, 1.2f);
        labelView.setMaxLines(2);
        labelView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        cell.addView(labelView);
        return cell;
    }

    private List<Account> ordered(List<Account> list) {
        ArrayList arrayList = new ArrayList();
        for (Account account : list) {
            if (!account.isPage()) {
                arrayList.add(account);
                for (Account account2 : list) {
                    if (account2.isPage() && account.id.equals(account2.parentId)) {
                        arrayList.add(account2);
                    }
                }
            }
        }
        for (Account account3 : list) {
            if (!arrayList.contains(account3)) {
                arrayList.add(account3);
            }
        }
        return arrayList;
    }

    /**
     * Sort key for the Accounts tab: the same time the card shows (getString(R.string.main_last_added)).
     * Accounts without pages use their creation time, so they stay at the top.
     */
    private long activityKey(Account account, List<Account> all) {
        long added = newestPageAdded(account, all);
        return added > 0 ? added : account.created;
    }

    /** When a page was last added inside this account (0 if it has none). Opening a page does not count. */
    private long newestPageAdded(Account account, List<Account> list) {
        long latest = 0L;
        for (Account other : list) {
            if (other.isPage() && account.id.equals(other.parentId) && other.created > latest) {
                latest = other.created;
            }
        }
        return latest;
    }

    /** Under 12 hours: normal. 12 to 24 hours: yellow. Over 24 hours: red. */
    private static int pageAgeColor(long added) {
        long age = System.currentTimeMillis() - added;
        if (age < 12L * 3600000L) {
            return R.color.muted;
        }
        if (age < 24L * 3600000L) {
            return R.color.login_hint;
        }
        return R.color.danger;
    }

    /** "2 days 3 hr", "5 hr" or "40 min" for a length of time. */
    private static String limitedFor(long ms) {
        long mins = Math.max(0L, ms / 60000L);
        long days = mins / 1440L;
        long hours = (mins % 1440L) / 60L;
        if (days > 0) {
            return days + (days == 1 ? " day " : " days ") + hours + " hr";
        }
        if (hours > 0) {
            return hours + " hr";
        }
        return mins + " min";
    }

    /** Pages whose id or name matches the search box, or null when no search is running. */
    private List<Account> searchHits(List<Account> ordered) {
        if (this.parentId != null || !this.tab.equals("pages") || this.pageQuery.length() == 0) {
            return null;
        }
        String q = this.pageQuery.toLowerCase();
        List<Account> out = new ArrayList<>();
        for (Account a : ordered) {
            if (a.isPage() && ((a.pageId != null && a.pageId.contains(q)) || (a.name != null && a.name.toLowerCase().contains(q)))) {
                out.add(a);
            }
        }
        return out;
    }

    /**
     * Account cards: one column on a phone held upright, two on a landscape phone or a small tablet,
     * three on a large screen (DeX, tablets). Wide items (the Emergency safe group and its box) always span the width.
     */
    private int gridColumns() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int widthPx = getWindow().getDecorView().getWidth();
        if (widthPx <= 0) {
            widthPx = Math.round(dm.widthPixels * 0.78f);
        }
        if (DesktopActivity.isOpen()) {
            // Desktop window: the cards use the whole window, more columns as it gets wider.
            float wide = widthPx / dm.density;
            if (wide >= 980.0f) {
                return 4;
            }
            if (wide >= 720.0f) {
                return 3;
            }
            return wide >= 460.0f ? 2 : 1;
        }
        // Phone: one column. Landscape phone / small tablet: two. Large screens: three.
        return Math.min(Ui.columnsFor(this, 300), 3);
    }

    private void placeTiles(List<View> list) {
        int columns = gridColumns();
        int gap = Ui.dp(this, 10.0f);
        LinearLayout row = null;
        int i = 0;
        for (View view : list) {
            float floatValue = view.getTag() instanceof Float ? ((Float) view.getTag()).floatValue() : 1.0f;
            if (columns == 1 || this.wideViews.contains(view)) {
                padRow(row, columns);
                row = null;
                LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
                layoutParams.bottomMargin = Ui.dp(this, 14.0f);
                this.list.addView(view, layoutParams);
            } else {
                if (row == null || row.getChildCount() >= columns) {
                    row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
                    rowParams.bottomMargin = Ui.dp(this, 14.0f);
                    this.list.addView(row, rowParams);
                }
                LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
                cellParams.leftMargin = gap;
                cellParams.rightMargin = gap;
                row.addView(view, cellParams);
                if (row.getChildCount() == columns) {
                    padRow(row, columns);
                }
            }
            Ui.pressFeedback(view);
            if (this.animateTiles) {
                Ui.enterTo(view, i, floatValue);
            } else {
                view.setAlpha(floatValue);
            }
            i++;
        }
        padRow(row, columns);
        this.animateTiles = false;
    }

    private static int pageCountIn(List<Account> list, String accountId) {
        int n = 0;
        for (Account a : list) {
            if (a.isPage() && accountId.equals(a.parentId)) {
                n++;
            }
        }
        return n;
    }

    /** Keeps every card the same width when a row is not full: empty weighted cells fill the rest. */
    private void padRow(LinearLayout row, int columns) {
        if (row == null) {
            return;
        }
        for (int spacer = row.getChildCount(); spacer < columns; spacer++) {
            row.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1.0f));
        }
    }

    public int pageCount(Account account) {
        Integer num = this.counts.get(account.id);
        if (num == null) {
            return 0;
        }
        return num.intValue();
    }

    public void enterAccount(Account account) {
        this.parentId = account.id;
        this.animateTiles = true;
        refresh();
    }

    public void exitAccount() {
        this.parentId = null;
        this.animateTiles = true;
        exitSelectionQuiet();
        refresh();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void exitSelectionQuiet() {
        this.selecting = false;
        this.selected.clear();
    }

    private void updateHeader(Account account, int i) {
        int i2;
        String str;
        int i3 = 0;
        if (account == null) {
            this.titleView.setText(R.string.app_name);
            this.backButton.setVisibility(8);
            // Navigation actions now live in the logo drawer.
            Iterator<Account> it = this.headerAll.iterator();
            while (true) {
                i2 = i3;
                if (!it.hasNext()) {
                    break;
                } else {
                    i3 = AccountStore.isCountedAccount(it.next()) ? i2 + 1 : i2;
                }
            }
            TextView textView = this.subtitleView;
            if (i2 == 0) {
                str = getString(R.string.main_no_accounts);
            } else {
                str = i2 + (i2 == 1 ? " account" : " accounts");
            }
            textView.setText(str);
            return;
        }
        this.titleView.setText(account.name);
        this.backButton.setVisibility(0);
        // Keep the header minimal while viewing an account.
        int max = Math.max(0, i - 1);
        this.subtitleView.setText(max + (max == 1 ? " page" : " pages"));
    }

    /** True when the last Google Drive backup failed and no later one succeeded. */
    private boolean backupFailing() {
        return DriveSync.signedIn(this) != null && DriveSync.lastFail(this) > 0 && DriveSync.lastFail(this) >= DriveSync.lastOk(this);
    }

    private View buildBackupBanner() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setClickable(true);
        box.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 14.0f), Ui.dp(this, 12.0f), Ui.dp(this, 14.0f));
        box.setBackground(Ui.ripple(this, Ui.shape(Ui.color(this, R.color.danger_soft), Ui.dp(this, Ui.RADIUS_CARD)), Ui.RADIUS_CARD));
        box.setElevation(Ui.dp(this, 2.0f));
        Ui.roundOutline(this, 16.0f);
        FrameLayout iconTile = new FrameLayout(this);
        iconTile.setBackground(Ui.shape(Ui.color(this, R.color.danger), Ui.dp(this, 12.0f)));
        iconTile.addView(Ui.icon(this, R.drawable.ic_alert, 22, R.color.on_primary),
                new FrameLayout.LayoutParams(Ui.dp(this, 22.0f), Ui.dp(this, 22.0f), Gravity.CENTER));
        box.addView(iconTile, new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(Ui.dp(this, 12.0f), 0, 0, 0);
        text.addView(CardUi.label(this, getString(R.string.backup_failed_banner), 15.0f, R.color.danger, true));
        TextView hint = Ui.text(this, "Open Settings to repair the backup.", Ui.TEXT_SMALL, R.color.muted, false);
        hint.setLineSpacing(0.0f, 1.2f);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.topMargin = Ui.dp(this, 2.0f);
        text.addView(hint, hintParams);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        textParams.leftMargin = Ui.dp(this, 12.0f);
        box.addView(text, textParams);
        box.addView(Ui.icon(this, R.drawable.ic_forward, 20, R.color.danger), new LinearLayout.LayoutParams(Ui.dp(this, 24.0f), Ui.dp(this, 24.0f)));
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        return box;
    }

    private View buildPermBanner() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(LinearLayout.HORIZONTAL);
        linearLayout.setGravity(Gravity.CENTER_VERTICAL);
        linearLayout.setClickable(true);
        linearLayout.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 14.0f), Ui.dp(this, 12.0f), Ui.dp(this, 14.0f));
        linearLayout.setBackground(Ui.ripple(this, Ui.shape(Ui.color(this, R.color.primary_soft), Ui.dp(this, Ui.RADIUS_CARD)), Ui.RADIUS_CARD));
        linearLayout.setElevation(Ui.dp(this, 2.0f));
        Ui.roundOutline(this, 16.0f);
        FrameLayout iconTile = new FrameLayout(this);
        iconTile.setBackground(Ui.shape(Ui.color(this, R.color.primary_light), Ui.dp(this, 12.0f)));
        iconTile.addView(Ui.icon(this, R.drawable.ic_float, 22, R.color.primary_text),
                new FrameLayout.LayoutParams(Ui.dp(this, 22.0f), Ui.dp(this, 22.0f), Gravity.CENTER));
        linearLayout.addView(iconTile, new LinearLayout.LayoutParams(Ui.dp(this, 40.0f), Ui.dp(this, 40.0f)));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(LinearLayout.VERTICAL);
        linearLayout2.setPadding(Ui.dp(this, 12.0f), 0, 0, 0);
        linearLayout2.addView(CardUi.label(this, getString(R.string.main_setup_float), 15.0f, R.color.text, true));
        TextView desc = Ui.text(this, getString(R.string.main_setup_float_desc), Ui.TEXT_SMALL, R.color.muted, false);
        desc.setLineSpacing(0.0f, 1.2f);
        desc.setMaxLines(3);
        desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(-1, -2);
        descParams.topMargin = Ui.dp(this, 2.0f);
        linearLayout2.addView(desc, descParams);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.leftMargin = Ui.dp(this, 12.0f);
        linearLayout.addView(linearLayout2, layoutParams);
        linearLayout.addView(Ui.icon(this, R.drawable.ic_forward, 20, R.color.primary_text), new LinearLayout.LayoutParams(Ui.dp(this, 24.0f), Ui.dp(this, 24.0f)));
        linearLayout.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.MainActivity.11
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Perms.promptIfNeeded(MainActivity.this);
            }
        });
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams2.bottomMargin = Ui.dp(this, 14.0f);
        linearLayout.setLayoutParams(layoutParams2);
        return linearLayout;
    }

    private List<String> idsOf(List<Account> list) {
        ArrayList arrayList = new ArrayList();
        Iterator<Account> it = list.iterator();
        while (it.hasNext()) {
            arrayList.add(it.next().id);
        }
        return arrayList;
    }

    private void updateSelectUi() {
        this.bottomBar.setVisibility((this.selecting || !this.addVisible) ? 8 : 0);
        this.selectBar.setVisibility(this.selecting ? 0 : 8);
        this.selectCount.setText(getString(R.string.popup_open_n, new Object[]{Integer.valueOf(this.selected.size())}));
        this.selectCount.setEnabled(this.selected.isEmpty() ? false : true);
        this.selectCount.setAlpha(this.selected.isEmpty() ? 0.5f : 1.0f);
        this.selectGroup.setEnabled(!this.selected.isEmpty());
        this.selectGroup.setAlpha(this.selected.isEmpty() ? 0.4f : 1.0f);
        this.selectExport.setEnabled(!this.selected.isEmpty());
        this.selectExport.setAlpha(this.selected.isEmpty() ? 0.4f : 1.0f);
    }



    private LinearLayout box() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setClickable(true);
        linearLayout.setPadding(Ui.dp(this, 16.0f), Ui.dp(this, 14.0f), Ui.dp(this, 16.0f), Ui.dp(this, 14.0f));
        linearLayout.setBackground(Ui.ripple(this, Ui.card(this, 20.0f), 20.0f));
        linearLayout.setElevation(0f);
        return linearLayout;
    }



    private View buildCard(final Account account, List<Account> list) {
        View check;
        boolean z;
        Account byId;
        final boolean z2 = account.plat() == Platform.FACEBOOK;
        boolean z3 = this.selecting && this.selected.contains(account.id);
        if (!this.selecting) {
            final ImageButton iconButton = Ui.iconButton(this, R.drawable.ic_more, R.string.more, R.color.muted);
            iconButton.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.MainActivity.12
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    MainActivity.this.showMenu(iconButton, account);
                }
            });
            // "Open" sits beside the menu on every account, whatever its state (signed in, disabled, safe area...).
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView openButton = Ui.textButton(this, "Open", R.color.primary_text);
            openButton.setSingleLine(true);
            openButton.setMinWidth(Ui.dp(this, 84.0f));
            openButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    MainActivity.this.open(account);
                }
            });
            actions.addView(openButton, new LinearLayout.LayoutParams(-2, -2));
            actions.addView(iconButton, new LinearLayout.LayoutParams(Ui.dp(this, 48.0f), Ui.dp(this, 48.0f)));
            check = actions;
        } else {
            check = z2 ? CardUi.check(this, z3) : new View(this);
        }
        boolean signedIn = account.signedIn();
        String string = getString(signedIn ? R.string.status_signed_in : R.string.sign_in_needed);
        String str = null;
        if (!account.isPage()) {
            int pageCount = pageCount(account);
            str = pageCount + (pageCount == 1 ? " page" : " pages");
        }
        String str2 = account.isPage() ? getString(R.string.main_page_id) : getString(R.string.main_id);
        String str3 = account.isPage() ? account.pageId : account.userId;
        if (str3 == null || str3.length() == 0) {
            str3 = "—";
        }
        String str4 = displayName(account, list);
        if (!account.isPage()) {
            z = false;
        } else if (this.parentId != null || (byId = AccountStore.byId(list, account.parentId)) == null) {
            z = true;
        } else {
            z = true;
        }
        LinearLayout build = CardUi.build(this, account, str4, str2, str3, signedIn, string, str, check, z3, z, false);
        // Last login gets its own line so a long pages/ID line can never cut it off
        if (!account.isPage()) {
            long added = newestPageAdded(account, list);
            if (added > 0) {
                CardUi.addFooter(this, build, getString(R.string.card_page_added, Dialogs.lastLoginAgo(this, added)), pageAgeColor(added));
            }
        } else {
            CardUi.addFooter(this, build, getString(R.string.card_page_last_used, Dialogs.lastLoginAgo(this, account.lastUsed)), R.color.muted);
            if (!account.flagged && AccountStore.byId(list, account.parentId) == null) {
                CardUi.addFooter(this, build, "Unassigned · reconnects when the same Facebook ID signs in", R.color.muted);
            }
        }
        if (!account.isPage() && account.group != null) {
            CardUi.addFooter(this, build, "Group: " + account.group, R.color.primary_text);
        }
        if (!account.isPage() && account.limitedSince > 0) {
            CardUi.addFooter(this, build, getString(R.string.card_limited, limitedFor(System.currentTimeMillis() - account.limitedSince)), R.color.danger);
        }
        if (account.isPage() && account.flagged) {
            CardUi.addFooter(this, build, getString(R.string.card_flagged), R.color.danger);
            // Show which account (profile ID) this flagged page belongs to, so the user can find it.
            Account owner = AccountStore.byId(list, account.parentId);
            if (owner == null) {
                CardUi.addFooter(this, build, getString(R.string.card_under_removed), R.color.primary_text);
            } else {
                String ownerId = (owner.userId == null || owner.userId.length() == 0) ? "—" : owner.userId;
                String ownerName = (owner.name == null || owner.name.length() == 0) ? "Facebook account" : owner.name;
                CardUi.addFooter(this, build, getString(R.string.card_under_owner, ownerName, ownerId), R.color.primary_text);
            }
        }
        if (!account.isPage() && isSuspended(account)) {
            CardUi.addFooter(this, build, AccountCheck.label(this, AccountCheck.status(this, account.id)), R.color.danger);
            if (!this.selecting) {
                build.addView(openRow(account));
            }
        }
        if (!account.isPage()) {
            long checked = AccountCheck.time(this, account.id);
            if (checked > 0) {
                CardUi.addFooter(this, build, getString(R.string.card_checked_ago, Dialogs.lastLoginAgo(this, checked)), R.color.muted);
            }
        }
        if (this.selecting && !z2) {
            build.setTag(Float.valueOf(0.4f));
        }
        build.setOnClickListener(new View.OnClickListener() { // from class: app.androidfarming.MainActivity.13
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                if (!MainActivity.this.selecting) {
                    if (MainActivity.this.parentId == null && !account.isPage() && MainActivity.this.pageCount(account) > 0) {
                        MainActivity.this.enterAccount(account);
                        return;
                    } else {
                        MainActivity.this.open(account);
                        return;
                    }
                }
                if (z2) {
                    MainActivity.this.toggleSelected(account);
                }
            }
        });
        return build;
    }

    public void showMenu(View view, final Account account) {
        PopupMenu popupMenu = new PopupMenu(this, view);
        Menu menu = popupMenu.getMenu();
        if (account.isPage()) {
            menu.add(0, 6, 5, account.flagged ? R.string.menu_unflag_page : R.string.menu_flag_page);
        } else {
            menu.add(0, 9, 6, account.limitedSince > 0 ? R.string.menu_clear_limit : R.string.menu_mark_limited);
        }
        if (!account.isPage() && account.goodCookies != null && !account.signedIn()) {
            menu.add(0, 11, 0, R.string.menu_restore_session);
        }
        if (!account.isPage()) {
            menu.add(0, 12, 2, R.string.menu_group);
            menu.add(0, 13, 2, "Send to safe area");
            menu.add(0, 14, 2, "Send to a server");
        }
        menu.add(0, 10, 2, R.string.menu_authenticator);
        menu.add(0, 5, 2, R.string.menu_credentials);
        menu.add(0, 1, 3, R.string.menu_rename);
        menu.add(0, 16, 3, account.disabled ? "Enable account" : "Disable account");
        if (account.limitedSince > 0 || account.disabled) {
            menu.add(0, 17, 3, "Move to Accounts");
        }
        menu.add(0, 2, 4, R.string.menu_remove);
        if (!account.isPage() && !isSuspended(account) && Servers.isServer(this.store.all(), account)) {
            // A server account only works as a server: no limit, flag, select, group or send actions.
            menu.removeItem(4);
            menu.removeItem(6);
            menu.removeItem(9);
            menu.removeItem(12);
            menu.removeItem(13);
            menu.removeItem(14);
        }
        popupMenu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() { // from class: app.androidfarming.MainActivity.14
            @Override // android.widget.PopupMenu.OnMenuItemClickListener
            public boolean onMenuItemClick(MenuItem menuItem) {
                if (menuItem.getItemId() == 3) {
                    MainActivity.this.togglePopup(account);
                } else if (menuItem.getItemId() == 4) {
                    MainActivity.this.selecting = true;
                    MainActivity.this.selected.clear();
                    MainActivity.this.selected.add(account.id);
                    MainActivity.this.refresh();
                } else if (menuItem.getItemId() == 12) {
                    GroupUi.choose(MainActivity.this, MainActivity.this.store, java.util.Collections.singletonList(account.id), new Runnable() {
                        @Override
                        public void run() {
                            MainActivity.this.refresh();
                        }
                    });
                } else if (menuItem.getItemId() == 13 || menuItem.getItemId() == 14) {
                    String target = menuItem.getItemId() == 13 ? Servers.SAFE_AREA : Servers.nextName(MainActivity.this.store.all());
                    MainActivity.this.store.setGroup(java.util.Collections.singletonList(account.id), target);
                    Toast.makeText(MainActivity.this, target, Toast.LENGTH_SHORT).show();
                    MainActivity.this.refresh();
                } else if (menuItem.getItemId() == 17) {
                    if (MainActivity.this.isSuspended(account)) {
                        Toast.makeText(MainActivity.this, "A suspended account cannot be moved. Fix it first.", Toast.LENGTH_LONG).show();
                    } else {
                        MainActivity.this.store.setLimited(account.id, 0L);
                        MainActivity.this.store.setDisabled(account.id, false);
                        MainActivity.this.activeSection = "accounts";
                    }
                    MainActivity.this.refresh();
                } else if (menuItem.getItemId() == 16) {
                    MainActivity.this.store.setDisabled(account.id, !account.disabled);
                    MainActivity.this.refresh();
                } else if (menuItem.getItemId() == 11) {
                    boolean ok = MainActivity.this.store.restoreGoodSession(account.id);
                    Ui.toast(MainActivity.this, ok ? R.string.session_restored : R.string.session_no_good);
                    MainActivity.this.refresh();
                } else if (menuItem.getItemId() == 10) {
                    MainActivity.this.openAuthenticator(account);
                } else if (menuItem.getItemId() == 5) {
                    MainActivity.this.askToUnlockCredentials(account);
                } else if (menuItem.getItemId() == 1) {
                    Dialogs.rename(MainActivity.this, account, false, new Runnable() { // from class: app.androidfarming.MainActivity.14.1
                        @Override // java.lang.Runnable
                        public void run() {
                            MainActivity.this.refresh();
                        }
                    });
                } else if (menuItem.getItemId() == 9) {
                    boolean wasLimited = account.limitedSince > 0;
                    MainActivity.this.store.setLimited(account.id, wasLimited ? 0L : System.currentTimeMillis());
                    Ui.toast(MainActivity.this, wasLimited ? R.string.limited_restored : R.string.limited_moved);
                    MainActivity.this.refresh();
                } else if (menuItem.getItemId() == 6) {
                    MainActivity.this.store.setFlagged(account.id, !account.flagged);
                    MainActivity.this.refresh();
                } else {
                    Dialogs.confirmRemove(MainActivity.this, account, new Runnable() { // from class: app.androidfarming.MainActivity.14.2
                        @Override // java.lang.Runnable
                        public void run() {
                            MainActivity.this.store.remove(account.id);
                            MainActivity.this.refresh();
                        }
                    });
                }
                return true;
            }
        });
        popupMenu.show();
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        AccountTransfer.onResult(this, i, i2, intent, new Runnable() {
            @Override
            public void run() {
                refresh();
            }
        });
        if (i == REQ_CREDENTIALS) {
            Account account = this.pendingCredentials;
            this.pendingCredentials = null;
            // Only the phone's own unlock (fingerprint, face, PIN or pattern) gets the details screen
            if (i2 == -1 && account != null) {
                Dialogs.credentials(this, account, new Runnable() {
                    @Override
                    public void run() {
                        refresh();
                    }
                });
            }
        }
    }

    /**
     * ID, phone, email and password are sensitive, so the details screen opens only after the
     * phone itself confirms it is the owner (fingerprint, face, PIN or pattern). Refuses to open
     * the screen at all when the phone has no lock set, because then anyone could read it.
     */
    /** Opens the login codes; the app PIN is asked first when one is set. */
    public void openAuthenticator(Account account) {
        AuthenticatorActivity.open(this, account.id);
    }

    public void askToUnlockCredentials(Account account) {
        KeyguardManager keyguard = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (keyguard == null || !keyguard.isDeviceSecure()) {
            Ui.toast(this, R.string.credentials_need_lock);
            return;
        }
        Intent intent = keyguard.createConfirmDeviceCredentialIntent(
                getString(R.string.credentials_auth_title), getString(R.string.credentials_auth_desc));
        if (intent == null) {
            Ui.toast(this, R.string.credentials_need_lock);
            return;
        }
        this.pendingCredentials = account;
        try {
            startActivityForResult(intent, REQ_CREDENTIALS);
        } catch (Exception e) {
            this.pendingCredentials = null;
            Ui.toast(this, R.string.credentials_need_lock);
        }
    }

    public void togglePopup(Account account) {
        final Context app = getApplicationContext();
        final String accountId = account.id;
        BgWork.run(() -> {
            if (Popups.slotOf(app, accountId) != 0) {
                Popups.close(app, accountId);
            }
        });
        if (true) {
            return;
        }
        ArrayList arrayList = new ArrayList();
        arrayList.add(account);
        openPopups(arrayList);
    }

    public void toggleSelected(Account account) {
        if (!this.selected.remove(account.id)) {
            this.selected.add(account.id);
        }
        refresh();
    }

    /** Account ids of the selection: a selected page counts as its account. */
    private List<String> selectedRoots() {
        List<Account> all = this.store.all();
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        for (String id : this.selected) {
            Account a = AccountStore.byId(all, id);
            if (a == null) {
                continue;
            }
            ids.add(a.isPage() && a.parentId != null ? a.parentId : a.id);
        }
        return new ArrayList<>(ids);
    }

    /** Puts the selected accounts in a group. */
    private void groupSelected() {
        List<String> ids = selectedRoots();
        if (ids.isEmpty()) {
            return;
        }
        GroupUi.choose(this, this.store, ids, new Runnable() {
            @Override
            public void run() {
                exitSelection();
            }
        });
    }

    /** Exports the selected accounts (with their pages) to an encrypted file. */
    private void exportSelected() {
        if (this.selected.isEmpty()) {
            return;
        }
        AccountTransfer.export(this, new ArrayList<>(this.selected));
        exitSelection();
    }

    /** Group filter chips above the Accounts list. */
    private View buildTools(List<Account> all) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(1);
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(-1, -2);
        space.bottomMargin = Ui.dp(this, 10.0f);
        return box;
    }

        /**
     * A compact card for the Safe area and Servers sections: avatar, name with a quiet subtitle,
     * and one pill on the right (page count, or the status). The whole row opens the account.
     */
    private View sectionRow(final Account account, String title, String subtitle, String pill, int pillText, int pillBg, View.OnClickListener onPill) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(this, 16.0f);
        row.setMinimumHeight(Ui.dp(this, 64.0f));
        row.setPadding(pad, Ui.dp(this, 12.0f), pad, Ui.dp(this, 12.0f));
        row.setBackground(Ui.ripple(this, Ui.card(this, Ui.RADIUS_CARD), Ui.RADIUS_CARD));
        row.setElevation(Ui.dp(this, 2.0f));
        Ui.roundOutline(this, 16.0f);
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                MainActivity.this.open(account);
            }
        });
        AvatarView avatar = new AvatarView(this);
        avatar.bind(account.id, account.name, null);
        row.addView(avatar, new LinearLayout.LayoutParams(Ui.dp(this, 44.0f), Ui.dp(this, 44.0f)));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = CardUi.label(this, title, 15.0f, R.color.text, true);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(titleView);
        TextView subtitleView = CardUi.label(this, subtitle, 12.0f, R.color.muted, false);
        subtitleView.setSingleLine(true);
        subtitleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(subtitleView);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        textParams.leftMargin = Ui.dp(this, 14.0f);
        row.addView(text, textParams);
        TextView pillView = CardUi.label(this, pill, Ui.TEXT_CAPTION, pillText, true);
        pillView.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 5.0f), Ui.dp(this, 10.0f), Ui.dp(this, 5.0f));
        pillView.setBackground(Ui.shape(Ui.color(this, pillBg), Ui.dp(this, Ui.RADIUS_PILL)));
        if (onPill != null) {
            pillView.setOnClickListener(onPill);
        }
        row.addView(pillView, new LinearLayout.LayoutParams(-2, -2));
        return row;
    }

    /**
     * An account card for the Accounts and Safe area sections, in the same compact shape as Servers and Disabled:
     * avatar, name, a status pill (Active or Sign in needed), the ID and page count, Open and Details.
     * Tap enters the account (or opens it when it has no pages). Details expands every detail and the actions.
     */
    private View accountRow(final Account account, List<Account> all) {
        final boolean narrow = Ui.widthDp(this) < 420f;
        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 16.0f);
        card.setPadding(pad, Ui.dp(this, 14.0f), pad, Ui.dp(this, 14.0f));
        card.setBackground(Ui.ripple(this, Ui.card(this, Ui.RADIUS_CARD), Ui.RADIUS_CARD));
        card.setElevation(Ui.dp(this, 2.0f));
        Ui.roundOutline(this, 16.0f);
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (MainActivity.this.pageCount(account) > 0) {
                    MainActivity.this.enterAccount(account);
                } else {
                    MainActivity.this.open(account);
                }
            }
        });

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        AvatarView avatar = new AvatarView(this);
        avatar.bind(account.id, account.name, null);
        top.addView(avatar, new LinearLayout.LayoutParams(Ui.dp(this, 48.0f), Ui.dp(this, 48.0f)));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView name = CardUi.label(this, account.name, 16.0f, R.color.text, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(name);
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        boolean signed = account.signedIn();
        boolean good = signed && !account.disabled;
        String status = account.disabled ? "Disabled" : signed ? "Active" : getString(R.string.sign_in_needed);
        TextView pill = CardUi.label(this, status, Ui.TEXT_CAPTION, good ? R.color.primary_text : R.color.warn, true);
        pill.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 5.0f), Ui.dp(this, 10.0f), Ui.dp(this, 5.0f));
        pill.setBackground(Ui.shape(Ui.color(this, good ? R.color.primary_soft : R.color.warn_soft), Ui.dp(this, Ui.RADIUS_PILL)));
        line.addView(pill, new LinearLayout.LayoutParams(-2, -2));
        int pages = pageCount(account);
        TextView sub = CardUi.label(this, pages + (pages == 1 ? " page" : " pages"), 13.0f, R.color.text, true);
        sub.setSingleLine(true);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        subParams.leftMargin = Ui.dp(this, 8.0f);
        line.addView(sub, subParams);
        text.addView(line);
        // Last page added: also on the front, in small text under the status line.
        long added = account.isPage() ? 0L : newestPageAdded(account, all);
        TextView lastAdded = CardUi.label(this,
                added > 0 ? getString(R.string.card_page_added, Dialogs.lastLoginAgo(this, added)) : "No pages added yet",
                Ui.TEXT_SMALL, added > 0 ? pageAgeColor(added) : R.color.muted, true);
        lastAdded.setSingleLine(true);
        lastAdded.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lastParams = new LinearLayout.LayoutParams(-1, -2);
        lastParams.topMargin = Ui.dp(this, 4.0f);
        text.addView(lastAdded, lastParams);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        textParams.leftMargin = Ui.dp(this, 14.0f);
        top.addView(text, textParams);

        TextView openButton = Ui.textButton(this, "Open", R.color.primary_text);
        openButton.setSingleLine(true);
        openButton.setMinWidth(Ui.dp(this, 76.0f));
        openButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                MainActivity.this.open(account);
            }
        });
        final TextView detailsButton = Ui.textButton(this, "Details", R.color.muted);
        detailsButton.setSingleLine(true);
        detailsButton.setMinWidth(Ui.dp(this, 84.0f));

        // Details: every detail of the account, plus its actions. Hidden until Details is tapped.
        final LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        details.setVisibility(View.GONE);
        long checked = AccountCheck.time(this, account.id);
        details.addView(detailRow("Main ID", account.userId == null || account.userId.length() == 0 ? "—" : account.userId));
        details.addView(detailRow("Pages", String.valueOf(pages)));
        details.addView(detailRow("Last checked", checked > 0 ? Dialogs.lastLoginAgo(this, checked) : "—"));
        details.addView(detailRow("Group", account.group == null ? "—" : account.group));
        details.addView(detailRow("Safe area", (isSuspended(account) || Servers.isSafe(all, account)) ? "Yes" : "No"));
        details.addView(detailRow("Saved login", account.password != null && account.password.length() > 0 ? "Number and password saved" : "Not saved"));
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        TextView addPage = Ui.primaryButton(this, getString(R.string.main_new_page), R.color.primary);
        addPage.setSingleLine(true);
        addPage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                MainActivity.this.parentId = account.id;
                MainActivity.this.newPage();
            }
        });
        TextView allActions = Ui.tonalButton(this, "All actions");
        allActions.setSingleLine(true);
        allActions.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                MainActivity.this.showMenu(view, account);
            }
        });
        actions.addView(addPage, new LinearLayout.LayoutParams(0, -2, 1.0f));
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        actionParams.leftMargin = Ui.dp(this, 8.0f);
        actions.addView(allActions, actionParams);
        LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(-1, -2);
        detailsParams.topMargin = Ui.dp(this, 12.0f);
        details.addView(actions, detailsParams);

        detailsButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                boolean show = details.getVisibility() != View.VISIBLE;
                details.setVisibility(show ? View.VISIBLE : View.GONE);
                detailsButton.setText(show ? "Hide" : "Details");
            }
        });

        if (narrow) {
            LinearLayout actionsRow = new LinearLayout(this);
            actionsRow.setOrientation(LinearLayout.HORIZONTAL);
            actionsRow.setGravity(Gravity.CENTER_VERTICAL);
            actionsRow.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
            actionsRow.addView(openButton, new LinearLayout.LayoutParams(0, -2, 1.0f));
            LinearLayout.LayoutParams detailsLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
            detailsLp.leftMargin = Ui.dp(this, 8.0f);
            actionsRow.addView(detailsButton, detailsLp);
            card.addView(top, new LinearLayout.LayoutParams(-1, -2));
            card.addView(actionsRow, new LinearLayout.LayoutParams(-1, -2));
        } else {
            top.addView(openButton, new LinearLayout.LayoutParams(-2, -2));
            top.addView(detailsButton, new LinearLayout.LayoutParams(-2, -2));
            card.addView(top, new LinearLayout.LayoutParams(-1, -2));
        }
        card.addView(details, new LinearLayout.LayoutParams(-1, -2));

        // Small lines at the bottom: last page added, group, limit and suspension.
        if (!account.isPage()) {
            if (account.group != null) {
                cardFooter(card, "Group: " + account.group, R.color.primary_text);
            }
            if (account.limitedSince > 0) {
                cardFooter(card, getString(R.string.card_limited, limitedFor(System.currentTimeMillis() - account.limitedSince)), R.color.danger);
            }
            if (isSuspended(account)) {
                cardFooter(card, AccountCheck.label(this, AccountCheck.status(this, account.id)), R.color.danger);
            }
        }

        return card;
    }

    /** A hairline + caption line at the bottom of a card, used by the compact account rows. */
    private void cardFooter(LinearLayout card, String text, int color) {
        View divider = new View(this);
        divider.setBackgroundColor(Ui.color(this, R.color.outline));
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1.0f)));
        dividerParams.topMargin = Ui.dp(this, 10.0f);
        card.addView(divider, dividerParams);
        TextView footer = Ui.text(this, text, Ui.TEXT_CAPTION, color, false);
        footer.setLineSpacing(0.0f, 1.25f);
        footer.setMaxLines(2);
        footer.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(-1, -2);
        footerParams.topMargin = Ui.dp(this, 6.0f);
        card.addView(footer, footerParams);
    }

    /** One label and value line inside the Details panel. */
    private View detailRow(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, Ui.dp(this, 3.0f), 0, Ui.dp(this, 3.0f));
        TextView labelView = CardUi.label(this, label, 12.0f, R.color.muted, false);
        row.addView(labelView, new LinearLayout.LayoutParams(Ui.dp(this, Ui.widthDp(this) < 420f ? 96.0f : 120.0f), -2));
        TextView valueView = CardUi.label(this, value, 13.0f, R.color.text, false);
        row.addView(valueView, new LinearLayout.LayoutParams(0, -2, 1.0f));
        return row;
    }

    /** A page whose account is disabled: it stays closed and out of the Pages list. */
    static boolean pageUnderDisabled(List<Account> all, Account a) {
        if (!a.isPage() || a.parentId == null) {
            return false;
        }
        Account parent = AccountStore.byId(all, a.parentId);
        return parent != null && parent.disabled;
    }

    /** The three-part bar: Accounts, Safe area and Servers, each with its count, and the ⋮ controls. */
    /** The two modes of the Pages section: the working pages, and the ones that need the admin. */
    private View repairBar(int brokenPages, int lockedAccounts) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        String repair = "Repair  " + (brokenPages + lockedAccounts);
        for (final boolean mode : new boolean[]{false, true}) {
            TextView tab = Ui.textButton(this, mode ? repair : "Pages",
                    this.repairMode == mode ? R.color.on_primary : R.color.text);
            tab.setGravity(Gravity.CENTER);
            tab.setBackground(Ui.shape(Ui.color(this, this.repairMode == mode ? R.color.primary : R.color.chip),
                    Ui.dp(this, 12.0f)));
            tab.setOnClickListener(view -> {
                MainActivity.this.repairMode = mode;
                MainActivity.this.refresh();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1.0f);
            params.setMargins(Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f), Ui.dp(this, 8.0f));
            bar.addView(tab, params);
        }
        this.wideViews.add(bar);
        return bar;
    }

    /** Locked accounts with their pages (fix, then press Repaired), followed by single flagged pages. */
    private List<View> buildRepair(List<Account> all, List<Account> broken) {
        List<View> views = new ArrayList<>();
        for (final Account account : all) {
            if (account.isPage() || !account.locked) {
                continue;
            }
            views.add(Ui.sectionTitle(this, "Locked  \u00b7  " + displayName(account, all)));
            views.add(buildCard(account, all));
            TextView repaired = Ui.primaryButton(this, "Repaired: open its pages again", R.color.primary);
            repaired.setOnClickListener(view -> {
                MainActivity.this.store.setLocked(account.id, false);
                AccountCheck.clear(MainActivity.this, account.id);
                MainActivity.this.refresh();
            });
            views.add(repaired);
            for (Account page : broken) {
                if (account.id.equals(page.parentId)) {
                    views.add(buildCard(page, all));
                }
            }
        }
        boolean titled = false;
        for (Account page : broken) {
            if (AccountStore.lockedOut(all, page)) {
                continue;
            }
            if (!titled) {
                views.add(Ui.sectionTitle(this, "Flagged pages"));
                titled = true;
            }
            views.add(buildCard(page, all));
        }
        if (views.isEmpty()) {
            views.add(emptyNote("Nothing to repair."));
        }
        return views;
    }

    private View segmentBar(int accounts, int safe, int disabled, int servers, int repair) {
        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        int inset = Ui.dp(this, 4.0f);
        track.setPadding(inset, inset, inset, inset);
        track.setBackground(Ui.shape(Ui.color(this, R.color.chip), Ui.dp(this, 14.0f)));
        addSegment(track, "accounts", "Accounts", accounts);
        addSegment(track, "safe", "Safe area", safe);
        addSegment(track, "disabled", "Disabled", disabled);
        addSegment(track, "servers", "Servers", servers);
        addSegment(track, "repair", "Repair", repair);
        scroll.addView(track, new android.widget.HorizontalScrollView.LayoutParams(Ui.WRAP, Ui.MATCH));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(scroll, new LinearLayout.LayoutParams(0, -2, 1.0f));
        android.widget.ImageButton more = Ui.iconButton(this, R.drawable.ic_more, R.string.more, R.color.text);
        more.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                MainActivity.this.showSectionMenu(view);
            }
        });
        LinearLayout.LayoutParams moreParams = new LinearLayout.LayoutParams(-2, -2);
        moreParams.leftMargin = Ui.dp(this, 8.0f);
        bar.addView(more, moreParams);
        this.wideViews.add(bar);
        return bar;
    }

    /** One section of the bar: a small caption above a bold count, inside a tappable pill. */
    private void addSegment(LinearLayout track, final String key, String label, int count) {
        boolean on = key.equals(this.activeSection);
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setMinimumWidth(Ui.dp(this, 68.0f));
        cell.setMinimumHeight(Ui.dp(this, 48.0f));
        cell.setWidth(Ui.dp(this, 76.0f));
        cell.setPadding(Ui.dp(this, 6.0f), Ui.dp(this, 7.0f), Ui.dp(this, 6.0f), Ui.dp(this, 7.0f));
        cell.setBackground(Ui.ripple(this,
                Ui.shape(Ui.color(this, on ? R.color.primary : R.color.chip), Ui.dp(this, 10.0f)), 10.0f));
        TextView caption = CardUi.label(this, label.toUpperCase(java.util.Locale.ENGLISH), 10.0f, on ? R.color.on_primary : R.color.muted, true);
        caption.setGravity(Gravity.CENTER);
        caption.setSingleLine(true);
        caption.setEllipsize(TextUtils.TruncateAt.END);
        caption.setLetterSpacing(0.04f);
        cell.addView(caption, new LinearLayout.LayoutParams(-1, -2));
        TextView number = CardUi.label(this, String.valueOf(count), 15.0f, on ? R.color.on_primary : R.color.text, true);
        number.setGravity(Gravity.CENTER);
        cell.addView(number, new LinearLayout.LayoutParams(-1, -2));
        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                MainActivity.this.activeSection = key;
                MainActivity.this.animateTiles = true;
                MainActivity.this.refresh();
            }
        });
        track.addView(cell, new LinearLayout.LayoutParams(Ui.dp(this, 76), -2));
    }

    /** A muted note shown when the chosen section is empty. */
    private View emptyNote(String text) {
        TextView note = CardUi.label(this, text, 13.0f, R.color.muted, false);
        note.setGravity(Gravity.CENTER);
        note.setPadding(Ui.dp(this, 8.0f), Ui.dp(this, 24.0f), Ui.dp(this, 8.0f), Ui.dp(this, 24.0f));
        this.wideViews.add(note);
        return note;
    }

    /** The ⋮ controls for the section that is on screen. */
    private void showSectionMenu(View anchor) {
        final List<Account> all = this.store.all();
        PopupMenu popup = new PopupMenu(this, anchor);
        if ("safe".equals(this.activeSection)) {
            popup.getMenu().add(0, 1, 0, "Disable all in safe area");
            popup.getMenu().add(0, 2, 1, "Enable all in safe area");
        } else if ("servers".equals(this.activeSection)) {
            popup.getMenu().add(0, 3, 0, "Remove all from server list");
        } else {
            popup.getMenu().add(0, 4, 0, "Check accounts now");
        }
        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                switch (item.getItemId()) {
                    case 1:
                    case 2:
                        boolean disable = item.getItemId() == 1;
                        for (Account a : all) {
                            if (!a.isPage() && Servers.isSafe(all, a) && !isSuspended(a) && a.disabled != disable) {
                                MainActivity.this.store.setDisabled(a.id, disable);
                            }
                        }
                        break;
                    case 3:
                        for (Account a : all) {
                            if (!a.isPage() && Servers.isServer(all, a)) {
                                MainActivity.this.store.setOffServer(a.id, true);
                            }
                        }
                        break;
                    default:
                        MainActivity.this.startService(new Intent(MainActivity.this, AccountCheckService.class));
                        Toast.makeText(MainActivity.this, "Checking accounts", Toast.LENGTH_SHORT).show();
                        break;
                }
                MainActivity.this.refresh();
                return true;
            }
        });
        popup.show();
    }

        /** Long-press on a server: add a page, disable it, take it off the server list, or remove the account. */
    private void showServerMenu(final Account account, View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 0, "Add new page");
        popup.getMenu().add(0, 2, 1, account.disabled ? "Enable account" : "Disable account");
        popup.getMenu().add(0, 3, 2, "Remove from server list");
        popup.getMenu().add(0, 4, 3, "Remove account from app");
        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                switch (item.getItemId()) {
                    case 1:
                        MainActivity.this.parentId = account.id;
                        MainActivity.this.newPage();
                        break;
                    case 2:
                        MainActivity.this.store.setDisabled(account.id, !account.disabled);
                        MainActivity.this.refresh();
                        break;
                    case 3:
                        MainActivity.this.store.setOffServer(account.id, true);
                        MainActivity.this.refresh();
                        break;
                    default:
                        Dialogs.confirmRemove(MainActivity.this, account, new Runnable() {
                            @Override
                            public void run() {
                                MainActivity.this.refresh();
                            }
                        });
                        break;
                }
                return true;
            }
        });
        popup.show();
    }

    public void exitSelection() {
        this.selecting = false;
        this.selected.clear();
        refresh();
    }

    public void openSelected() {
        ArrayList arrayList = new ArrayList();
        Iterator<String> it = this.selected.iterator();
        while (it.hasNext()) {
            Account find = this.store.find(it.next());
            if (find != null) {
                arrayList.add(find);
            }
        }
        if (!arrayList.isEmpty()) {
            openPopups(arrayList);
            exitSelection();
        }
    }

    private void openPopups(List<Account> list) {
        openPopups(list, "selection", getString(R.string.main_selected));
    }

    private void openPopups(final List<Account> list, final String str, final String str2) {
        if (!Popups.supported()) {
            Ui.toast(this, R.string.popup_old_android);
        } else if (!Popups.canDraw(this)) {
            Ui.toast(this, R.string.popup_need_permission);
            Popups.askPermission(this);
        } else {
            Dialogs.floatCount(this, list.size(), new Dialogs.CountCallback() { // from class: app.androidfarming.MainActivity.15
                @Override // app.androidfarming.Dialogs.CountCallback
                public void onCount(int i) {
                    int[] startRun = Popups.startRun(MainActivity.this, str, str2, null, MainActivity.this.parentId, list);
                    if (startRun[0] == 0) {
                        Ui.toast(MainActivity.this, R.string.popup_signin_first);
                    } else if (startRun[0] > i) {
                        Toast.makeText(MainActivity.this, getString(R.string.main_float_started, startRun[0], i), 1).show();
                    }
                }
            });
        }
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        if (this.selecting) {
            exitSelection();
        } else if (this.parentId != null) {
            exitAccount();
        } else {
            moveTaskToBack(true);
        }
    }

    public void onAdd() {
        if (this.parentId != null || !this.tab.equals("pages")) {
            if (this.parentId != null) {
                newPage();
            } else {
                addAccount(Platform.FACEBOOK);
            }
        }
    }

    public void addAccount(Platform platform) {
        Account create = this.store.create(this, platform.id);
        if (create == null) {
            Ui.toast(this, R.string.account_limit);
        } else {
            // Number and password first; the login opens only after Save.
            // The same "ID & password" dialog as the menu: Save opens the login, Cancel drops the new account.
            Dialogs.credentials(this, create, new Runnable() {
                @Override
                public void run() {
                    open(create);
                }
            }, new Runnable() {
                @Override
                public void run() {
                    MainActivity.this.store.remove(create.id);
                    MainActivity.this.refresh();
                }
            });
        }
    }

    public void open(Account account) {
        if (!this.opening) {
            this.opening = true;
            // The guard only stops a double tap. It is released by itself shortly after, so the
            // Add / open buttons can never stay disabled if the browser does not bring this screen back.
            getWindow().getDecorView().postDelayed(new Runnable() {
                @Override
                public void run() {
                    MainActivity.this.opening = false;
                }
            }, 1500L);
            try {
                Browsers.open(this, account);
            } catch (RuntimeException e) {
                this.opening = false;
                Ui.toast(this, R.string.no_browser);
            }
        }
    }

    /** Desktop windows are read from further away, so the text is made 20% larger, once per view. */
    private void enlargeForDesktop(View view) {
        if (!DesktopActivity.isOpen() || view == null) {
            return;
        }
        if (view instanceof TextView && !"big".equals(view.getTag())) {
            TextView t = (TextView) view;
            t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, t.getTextSize());
            t.setTag("big");
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                enlargeForDesktop(group.getChildAt(i));
            }
        }
    }
}
