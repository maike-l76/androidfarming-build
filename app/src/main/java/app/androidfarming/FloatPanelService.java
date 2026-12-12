package app.androidfarming;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The control panel above the floating windows. It is a round app-icon button when closed; tapped, it opens
 * the controls. It stays above every window and stays open until the user closes it with the × button.
 */
public class FloatPanelService extends Service {
    private static final long POLL_MS = 1000L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> selected = new HashSet<>();
    private Context ui;
    private WindowManager wm;
    private LinearLayout panel;
    /** The control panel's content, shown only when opened. */
    private LinearLayout body;
    /** The round app-icon button shown while the panel is closed. */
    private ImageView fab;
    private TextView subtitle;
    private TextView selectAll;
    private TextView closeSelected;
    private TextView emptyText;
    private ScrollView scroll;
    private LinearLayout list;
    /** Each link's progress: how many of its pages are finished, as a bar. */
    private LinearLayout progressBox;
    private boolean attached;
    private boolean expanded;
    private int lastCount = -1;
    private List<String[]> shown = new ArrayList<>();

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // A window was brought to the front or opened: put the control panel back on top of it.
        if (this.attached && this.wm != null && this.panel != null) {
            try {
                this.wm.removeView(this.panel);
            } catch (Throwable ignored) {
            }
            this.attached = false;
        }
        if (this.panel == null) {
            build();
        }
        refresh();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        this.handler.removeCallbacksAndMessages(null);
        try {
            if (this.wm != null && this.panel != null && this.attached) {
                this.wm.removeView(this.panel);
            }
        } catch (Throwable ignored) {
        }
        this.attached = false;
        this.panel = null;
        super.onDestroy();
    }

    private void build() {
        this.ui = new ContextThemeWrapper(this, R.style.AppTheme);
        this.wm = (WindowManager) getSystemService("window");
        this.panel = new LinearLayout(this.ui);
        this.panel.setOrientation(LinearLayout.VERTICAL);

        // Closed: a round app-icon button. Opened: the control card above it.
        this.fab = new ImageView(this.ui);
        this.fab.setImageResource(R.mipmap.ic_launcher);
        this.fab.setScaleType(ImageView.ScaleType.CENTER_CROP);
        this.fab.setBackground(Ui.card(this.ui, Ui.dp(this.ui, 28.0f)));
        this.fab.setClipToOutline(true);
        this.fab.setElevation(Ui.dp(this.ui, 8.0f));
        this.fab.setOnClickListener(v -> {
            this.expanded = true;
            refresh();
        });
        this.panel.addView(this.fab, new LinearLayout.LayoutParams(Ui.dp(this.ui, 56.0f), Ui.dp(this.ui, 56.0f)));

        this.body = new LinearLayout(this.ui);
        this.body.setOrientation(LinearLayout.VERTICAL);
        this.body.setBackground(Ui.card(this.ui, Ui.dp(this.ui, 18.0f)));
        this.body.setElevation(Ui.dp(this.ui, 8.0f));
        int pad = Ui.dp(this.ui, 14.0f);
        this.body.setPadding(pad, pad, pad, pad);
        this.panel.addView(this.body, new LinearLayout.LayoutParams(-1, -2));

        // Header: app icon, title with the count, minimise to the button, close the panel.
        LinearLayout head = new LinearLayout(this.ui);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this.ui);
        icon.setImageResource(R.mipmap.ic_launcher);
        head.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this.ui, 32.0f), Ui.dp(this.ui, 32.0f)));
        LinearLayout titles = new LinearLayout(this.ui);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleGap = new LinearLayout.LayoutParams(0, -2, 1.0f);
        titleGap.leftMargin = Ui.dp(this.ui, 10.0f);
        titles.addView(Ui.text(this.ui, "Control panel", 16.0f, R.color.text, true), new LinearLayout.LayoutParams(-1, -2));
        this.subtitle = Ui.text(this.ui, "", 12.0f, R.color.muted, false);
        titles.addView(this.subtitle, new LinearLayout.LayoutParams(-1, -2));
        head.addView(titles, titleGap);
        TextView minimise = Ui.textButton(this.ui, "–", R.color.muted);
        minimise.setTextSize(22.0f);
        minimise.setOnClickListener(v -> {
            this.expanded = false;
            refresh();
        });
        head.addView(minimise, new LinearLayout.LayoutParams(Ui.dp(this.ui, 40.0f), -2));
        TextView close = Ui.textButton(this.ui, "×", R.color.danger);
        close.setTextSize(22.0f);
        close.setOnClickListener(v -> {
            // The user closes the panel: it stays closed until the next window opens.
            Prefs.setPanelClosed(getApplicationContext(), true);
            stopSelf();
        });
        head.addView(close, new LinearLayout.LayoutParams(Ui.dp(this.ui, 40.0f), -2));
        this.body.addView(head, new LinearLayout.LayoutParams(-1, -2));

        // Windows: select them, or close the selected ones.
        this.body.addView(section("WINDOWS"));
        LinearLayout row = new LinearLayout(this.ui);
        row.setOrientation(LinearLayout.HORIZONTAL);
        this.selectAll = Ui.tonalButton(this.ui, "Select all");
        this.selectAll.setOnClickListener(v -> {
            if (this.selected.size() == this.shown.size()) {
                this.selected.clear();
            } else {
                for (String[] w : this.shown) {
                    this.selected.add(w[0]);
                }
            }
            refresh();
        });
        this.closeSelected = Ui.tonalButton(this.ui, "Close selected");
        this.closeSelected.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            final List<String> ids = new ArrayList<>(this.selected);
            this.selected.clear();
            BgWork.run(() -> {
                for (String id : ids) {
                    Popups.closeByUser(app, id);
                }
            });
            refresh();
        });
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1.0f);
        LinearLayout.LayoutParams halfGap = new LinearLayout.LayoutParams(0, -2, 1.0f);
        halfGap.leftMargin = Ui.dp(this.ui, 8.0f);
        row.addView(this.selectAll, half);
        row.addView(this.closeSelected, halfGap);
        this.body.addView(row, new LinearLayout.LayoutParams(-1, -2));

        // Layout: put the windows side by side again, all of them on the screen.
        this.body.addView(section("LAYOUT"));
        TextView arrange = Ui.tonalButton(this.ui, "Arrange windows");
        arrange.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            Popups.arrange(app);
        });
        this.body.addView(arrange, new LinearLayout.LayoutParams(-1, -2));

        // Run: stop every window and every link at once.
        this.body.addView(section("RUN"));
        TextView stopAll = Ui.primaryButton(this.ui, "Stop all", R.color.danger);
        stopAll.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            this.selected.clear();
            BgWork.run(() -> Popups.stopAll(app));
        });
        this.body.addView(stopAll, new LinearLayout.LayoutParams(-1, -2));

        // Progress of every link, in percent of its pages finished.
        this.body.addView(section("PROGRESS"));
        this.progressBox = new LinearLayout(this.ui);
        this.progressBox.setOrientation(LinearLayout.VERTICAL);
        this.body.addView(this.progressBox, new LinearLayout.LayoutParams(-1, -2));

        // The open windows, numbered as on the screen.
        this.body.addView(section("OPEN WINDOWS"));
        this.list = new LinearLayout(this.ui);
        this.list.setOrientation(LinearLayout.VERTICAL);
        this.emptyText = Ui.text(this.ui, "No open windows", 13.0f, R.color.muted, false);
        this.list.addView(this.emptyText, new LinearLayout.LayoutParams(-1, -2));
        this.scroll = new ScrollView(this.ui);
        this.scroll.addView(this.list);
        this.body.addView(this.scroll, new LinearLayout.LayoutParams(-1, Ui.dp(this.ui, 190.0f)));
    }

    /** A small grey heading that groups the controls. */
    private TextView section(String label) {
        TextView t = Ui.text(this.ui, label, 11.0f, R.color.muted, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this.ui, 14.0f);
        lp.bottomMargin = Ui.dp(this.ui, 6.0f);
        t.setLayoutParams(lp);
        return t;
    }

    private void refresh() {
        if (this.panel == null) {
            return;
        }
        List<String[]> now = Popups.openWindows(this);
        this.shown = now;
        Set<String> ids = new HashSet<>();
        for (String[] w : now) {
            ids.add(w[0]);
        }
        this.selected.retainAll(ids);
        if (now.size() != this.lastCount && this.attached) {
            // Windows opened or closed: the panel is put back on top of them.
            try {
                this.wm.removeView(this.panel);
            } catch (Throwable ignored) {
            }
            this.attached = false;
        }
        this.lastCount = now.size();
        updateCounts();
        boolean none = now.isEmpty();
        this.emptyText.setVisibility(none ? View.VISIBLE : View.GONE);
        this.scroll.setVisibility(none ? View.GONE : View.VISIBLE);
        this.selectAll.setText(!none && this.selected.size() == now.size() ? "Clear selection" : "Select all");
        this.closeSelected.setEnabled(!this.selected.isEmpty());
        this.closeSelected.setAlpha(this.selected.isEmpty() ? 0.4f : 1.0f);
        this.body.setVisibility(this.expanded ? View.VISIBLE : View.GONE);
        this.fab.setVisibility(this.expanded ? View.GONE : View.VISIBLE);
        if (this.expanded) {
            rebuildList();
            rebuildProgress();
        }
        try {
            if (!this.attached) {
                this.wm.addView(this.panel, panelParams());
                this.attached = true;
            } else {
                this.wm.updateViewLayout(this.panel, panelParams());
            }
        } catch (Throwable ignored) {
        }
        this.handler.removeCallbacksAndMessages(null);
        this.handler.postDelayed(this::refresh, POLL_MS);
    }

    private void updateCounts() {
        this.subtitle.setText(this.shown.size() + " open  ·  " + this.selected.size() + " selected");
    }

    private void rebuildProgress() {
        this.progressBox.removeAllViews();
        List<RunStore.Run> runs = RunStore.all(this);
        if (runs.isEmpty()) {
            this.progressBox.addView(Ui.text(this.ui, "No link is running", 13.0f, R.color.muted, false), new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        for (RunStore.Run run : runs) {
            Set<String> finished = OpenedStore.finishedFor(this, run.linkId);
            int total = run.ids.size();
            int done = 0;
            for (String id : run.ids) {
                if (finished.contains(id)) {
                    done++;
                }
            }
            int pct = total == 0 ? 100 : done * 100 / total;
            String name = run.title != null && !run.title.isEmpty() ? run.title : (run.url != null ? run.url : run.linkId);
            LinearLayout row = new LinearLayout(this.ui);
            row.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.topMargin = Ui.dp(this.ui, 8.0f);
            LinearLayout top = new LinearLayout(this.ui);
            top.setOrientation(LinearLayout.HORIZONTAL);
            TextView label = Ui.text(this.ui, name, 13.0f, R.color.text, true);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            top.addView(label, new LinearLayout.LayoutParams(0, -2, 1.0f));
            TextView figure = Ui.text(this.ui, done + "/" + total + "  \u00b7  " + pct + "%", 12.0f, R.color.muted, false);
            top.addView(figure, new LinearLayout.LayoutParams(-2, -2));
            row.addView(top, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout track = new LinearLayout(this.ui);
            track.setOrientation(LinearLayout.HORIZONTAL);
            track.setBackground(Ui.shape(Ui.color(this.ui, R.color.chip), Ui.dp(this.ui, 4.0f)));
            View fill = new View(this.ui);
            fill.setBackground(Ui.shape(Ui.color(this.ui, R.color.primary), Ui.dp(this.ui, 4.0f)));
            track.addView(fill, new LinearLayout.LayoutParams(0, -1, pct));
            track.addView(new View(this.ui), new LinearLayout.LayoutParams(0, -1, 100 - pct));
            LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(-1, Ui.dp(this.ui, 8.0f));
            trackLp.topMargin = Ui.dp(this.ui, 4.0f);
            row.addView(track, trackLp);
            this.progressBox.addView(row, rowLp);
        }
    }

    private void rebuildList() {
        this.list.removeAllViews();
        this.list.addView(this.emptyText, new LinearLayout.LayoutParams(-1, -2));
        int number = 0;
        for (String[] w : this.shown) {
            final String id = w[0];
            number++;
            LinearLayout row = new LinearLayout(this.ui);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox box = new CheckBox(this.ui);
            box.setChecked(this.selected.contains(id));
            box.setOnCheckedChangeListener((b, checked) -> {
                if (checked) {
                    this.selected.add(id);
                } else {
                    this.selected.remove(id);
                }
                updateCounts();
            });
            row.addView(box, new LinearLayout.LayoutParams(-2, -2));
            TextView label = Ui.text(this.ui, "Floating " + number + "  \u00b7  " + w[1], 14.0f, R.color.text, false);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1.0f));
            TextView restart = Ui.tonalButton(this.ui, "Restart");
            restart.setOnClickListener(v -> {
                final Context app = getApplicationContext();
                BgWork.run(() -> Popups.restartWindow(app, id));
            });
            LinearLayout.LayoutParams btn = new LinearLayout.LayoutParams(-2, -2);
            btn.leftMargin = Ui.dp(this.ui, 6.0f);
            row.addView(restart, btn);
            TextView close = Ui.textButton(this.ui, "Close", R.color.danger);
            close.setOnClickListener(v -> {
                final Context app = getApplicationContext();
                this.selected.remove(id);
                BgWork.run(() -> Popups.closeByUser(app, id));
            });
            row.addView(close, new LinearLayout.LayoutParams(-2, -2));
            this.list.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private WindowManager.LayoutParams panelParams() {
        int screen = getResources().getDisplayMetrics().widthPixels;
        int width = this.expanded ? Math.min(screen - Ui.dp(this.ui, 24.0f), Ui.dp(this.ui, 360.0f)) : WindowManager.LayoutParams.WRAP_CONTENT;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(width, WindowManager.LayoutParams.WRAP_CONTENT,
                Compat.OVERLAY_TYPE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        p.y = Ui.dp(this.ui, 24.0f);
        return p;
    }
}
