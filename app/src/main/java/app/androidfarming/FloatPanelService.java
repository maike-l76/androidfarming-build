package app.androidfarming;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The control panel: one overlay that stays above every floating window. It lists the open windows,
 * selects them, and runs the actions on the selected ones (Remove followers, Close, Restart).
 */
public class FloatPanelService extends Service {
    private static final long POLL_MS = 1000L;
    private static final long CLOSED_POLL_MS = 3000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = this::refresh;
    private LinearLayout orders;
    private String lastOrdersSignature = "";
    private final Set<String> selected = new HashSet<>();
    private Context ui;
    private WindowManager wm;
    private LinearLayout panel;
    private LinearLayout body;
    private ImageView fab;
    private TextView subtitle;
    private TextView selectAll;
    private TextView closeSelected;
    private TextView emptyText;
    private ScrollView scroll;
    private LinearLayout list;
    private boolean attached;
    private boolean expanded;
    private int panelX = -1;
    private int panelY = -1;
    private int lastCount = -1;
    private String lastSignature = "";
    private List<String[]> shown = new ArrayList<>();

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (this.panel == null) {
            build();
        }
        // A window was opened or raised: the panel is put back on top of it, so no window ever covers it.
        if (this.attached) {
            try {
                this.wm.removeView(this.panel);
            } catch (Throwable ignored) {
            }
            this.attached = false;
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
        this.panelX = Prefs.panelX(this);
        this.panelY = Prefs.panelY(this);
        this.panel = new LinearLayout(this.ui);
        this.panel.setOrientation(LinearLayout.VERTICAL);

        // Closed: a round app-icon button. Tap it to open; drag it to move it.
        this.fab = new ImageView(this.ui);
        this.fab.setImageResource(R.mipmap.ic_launcher);
        this.fab.setScaleType(ImageView.ScaleType.CENTER_CROP);
        this.fab.setBackground(Ui.card(this.ui, Ui.dp(this.ui, 28.0f)));
        this.fab.setClipToOutline(true);
        this.fab.setElevation(Ui.dp(this.ui, 8.0f));
        this.fab.setOnTouchListener(drag(true));
        this.panel.addView(this.fab, new LinearLayout.LayoutParams(Ui.dp(this.ui, 56.0f), Ui.dp(this.ui, 56.0f)));

        this.body = new LinearLayout(this.ui);
        this.body.setOrientation(LinearLayout.VERTICAL);
        this.body.setBackground(Ui.card(this.ui, Ui.dp(this.ui, 24.0f)));
        this.body.setElevation(Ui.dp(this.ui, 12.0f));
        int pad = Ui.dp(this.ui, 14.0f);
        this.body.setPadding(pad, pad, pad, pad);
        this.panel.addView(this.body, new LinearLayout.LayoutParams(-1, -2));

        // Header: logo and title drag the panel; the – and × buttons sit outside the drag area.
        LinearLayout head = new LinearLayout(this.ui);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout grab = new LinearLayout(this.ui);
        grab.setOrientation(LinearLayout.HORIZONTAL);
        grab.setGravity(Gravity.CENTER_VERTICAL);
        grab.setOnTouchListener(drag(false));
        ImageView icon = new ImageView(this.ui);
        icon.setImageResource(R.mipmap.ic_launcher);
        grab.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this.ui, 36.0f), Ui.dp(this.ui, 36.0f)));
        LinearLayout titles = new LinearLayout(this.ui);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.leftMargin = Ui.dp(this.ui, 12.0f);
        titles.addView(Ui.text(this.ui, "Control panel", 15.0f, R.color.text, true), new LinearLayout.LayoutParams(-1, -2));
        this.subtitle = Ui.text(this.ui, "", 12.0f, R.color.muted, false);
        titles.addView(this.subtitle, new LinearLayout.LayoutParams(-1, -2));
        grab.addView(titles, titleLp);
        head.addView(grab, new LinearLayout.LayoutParams(0, -2, 1.0f));
        FrameLayout minimise = headerButton(false);
        minimise.setOnClickListener(v -> {
            this.expanded = false;
            refresh();
        });
        head.addView(minimise, new LinearLayout.LayoutParams(Ui.dp(this.ui, 36.0f), Ui.dp(this.ui, 36.0f)));
        FrameLayout close = headerButton(true);
        close.setOnClickListener(v -> {
            // The user closes the panel: it stays closed until the next window opens.
            Prefs.setPanelClosed(getApplicationContext(), true);
            stopSelf();
        });
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(Ui.dp(this.ui, 36.0f), Ui.dp(this.ui, 36.0f));
        closeLp.leftMargin = Ui.dp(this.ui, 8.0f);
        head.addView(close, closeLp);
        this.body.addView(head, new LinearLayout.LayoutParams(-1, -2));

        // Selection and layout.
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
        row.addView(this.selectAll, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView arrange = Ui.tonalButton(this.ui, "Arrange");
        arrange.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            Popups.arrange(app);
        });
        LinearLayout.LayoutParams arrangeLp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        arrangeLp.leftMargin = Ui.dp(this.ui, 8.0f);
        row.addView(arrange, arrangeLp);
        this.body.addView(row, new LinearLayout.LayoutParams(-1, -2));

        this.closeSelected = Ui.tonalButton(this.ui, "Close selected");
        this.closeSelected.setTextColor(Ui.color(this.ui, R.color.danger));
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
        LinearLayout.LayoutParams closeSelLp = new LinearLayout.LayoutParams(-1, Ui.dp(this.ui, 44.0f));
        closeSelLp.topMargin = Ui.dp(this.ui, 8.0f);
        this.body.addView(this.closeSelected, closeSelLp);

        // Orders: the running and the waiting ones, with hold, resume and stop.
        this.body.addView(section("ORDERS"));
        this.orders = new LinearLayout(this.ui);
        this.orders.setOrientation(LinearLayout.VERTICAL);
        this.body.addView(this.orders, new LinearLayout.LayoutParams(-1, -2));

        // Open windows, one card each.
        this.body.addView(section("OPEN WINDOWS"));
        this.list = new LinearLayout(this.ui);
        this.list.setOrientation(LinearLayout.VERTICAL);
        this.emptyText = Ui.text(this.ui, "No open windows", 13.0f, R.color.muted, false);
        this.scroll = new ScrollView(this.ui);
        this.scroll.addView(this.list);
        this.body.addView(this.scroll, new LinearLayout.LayoutParams(-1, Ui.dp(this.ui, 210.0f)));

        // Stop everything.
        TextView stopAll = Ui.textButton(this.ui, "Stop all windows", R.color.danger);
        stopAll.setOnClickListener(v -> {
            final Context app = getApplicationContext();
            this.selected.clear();
            BgWork.run(() -> Popups.stopAll(app));
        });
        LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(-1, -2);
        stopLp.topMargin = Ui.dp(this.ui, 10.0f);
        this.body.addView(stopAll, stopLp);
    }

    /** Drags the panel. The round button is also tapped to open the controls; a drag does not count as a tap. */
    private View.OnTouchListener drag(final boolean isButton) {
        return new View.OnTouchListener() {
            private float downX;
            private float downY;
            private int startX;
            private int startY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        this.downX = e.getRawX();
                        this.downY = e.getRawY();
                        this.startX = FloatPanelService.this.panelX;
                        this.startY = FloatPanelService.this.panelY;
                        this.moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - this.downX);
                        int dy = (int) (e.getRawY() - this.downY);
                        if (Math.abs(dx) > Ui.dp(FloatPanelService.this.ui, 4.0f) || Math.abs(dy) > Ui.dp(FloatPanelService.this.ui, 4.0f)) {
                            this.moved = true;
                        }
                        if (this.moved) {
                            FloatPanelService.this.panelX = this.startX + dx;
                            FloatPanelService.this.panelY = this.startY + dy;
                            placePanel();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (this.moved) {
                            Prefs.setPanelPos(getApplicationContext(), FloatPanelService.this.panelX, FloatPanelService.this.panelY);
                        } else if (isButton) {
                            FloatPanelService.this.expanded = true;
                            refresh();
                        }
                        return true;
                    default:
                        return true;
                }
            }
        };
    }

    /** A round header button with a drawn minus or cross, so it looks the same on every phone. */
    private FrameLayout headerButton(boolean cross) {
        FrameLayout btn = new FrameLayout(this.ui);
        btn.setBackground(Ui.ripple(this.ui, Ui.shape(Ui.color(this.ui, R.color.chip), Ui.dp(this.ui, 18.0f)), 18.0f));
        btn.setClickable(true);
        btn.addView(new GlyphView(this.ui, cross, Ui.color(this.ui, cross ? R.color.text : R.color.muted)),
                new FrameLayout.LayoutParams(-1, -1));
        return btn;
    }

    /** Draws the minus or the cross of a header button. */
    private static final class GlyphView extends View {
        private final boolean cross;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        GlyphView(android.content.Context c, boolean cross, int color) {
            super(c);
            this.cross = cross;
            this.paint.setColor(color);
            this.paint.setStrokeWidth(Ui.dp(c, 2.0f));
            this.paint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float r = Math.min(getWidth(), getHeight()) * 0.2f;
            if (this.cross) {
                canvas.drawLine(cx - r, cy - r, cx + r, cy + r, this.paint);
                canvas.drawLine(cx + r, cy - r, cx - r, cy + r, this.paint);
            } else {
                canvas.drawLine(cx - r, cy, cx + r, cy, this.paint);
            }
        }
    }

    /** A small caps heading that groups the controls. */
    private TextView section(String label) {
        TextView t = Ui.text(this.ui, label, 11.0f, R.color.muted, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this.ui, 16.0f);
        lp.bottomMargin = Ui.dp(this.ui, 8.0f);
        t.setLayoutParams(lp);
        return t;
    }

    /** Reads the open windows on a background thread, then updates the panel on the screen thread. */
    private void refresh() {
        if (this.panel == null) {
            return;
        }
        this.handler.removeCallbacks(this.poll);
        final Context app = getApplicationContext();
        BgWork.run(() -> {
            final List<String[]> now = Popups.openWindows(app);
            this.handler.post(() -> apply(now));
        });
    }

    /** Updates the panel with the windows read in the background. Redraws the list only when something changed. */
    private void apply(List<String[]> now) {
        if (this.panel == null) {
            return;
        }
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
        boolean none = now.isEmpty();
        this.subtitle.setText(now.size() + " open  \u00b7  " + this.selected.size() + " selected");
        this.emptyText.setVisibility(none ? View.VISIBLE : View.GONE);
        this.scroll.setVisibility(none ? View.GONE : View.VISIBLE);
        this.selectAll.setText(!none && this.selected.size() == now.size() ? "Clear selection" : "Select all");
        this.closeSelected.setAlpha(this.selected.isEmpty() ? 0.4f : 1.0f);
        this.body.setVisibility(this.expanded ? View.VISIBLE : View.GONE);
        this.fab.setVisibility(this.expanded ? View.GONE : View.VISIBLE);
        if (this.expanded) {
            refreshOrders();
            StringBuilder sig = new StringBuilder();
            for (String[] w : now) {
                sig.append(w[0]).append(':').append(w[1]).append(this.selected.contains(w[0]) ? '*' : '-').append(';');
            }
            String signature = sig.toString();
            if (!signature.equals(this.lastSignature)) {
                this.lastSignature = signature;
                rebuildList();
            }
        } else {
            this.lastSignature = "";
        }
        placePanel();
        // Open panel: refreshed every second. Closed panel: every 3 seconds, so the phone is not kept busy for nothing.
        this.handler.postDelayed(this.poll, this.expanded ? POLL_MS : CLOSED_POLL_MS);
    }

    /** Reads the orders on a background thread: the running ones and the ones waiting for their turn. */
    private void refreshOrders() {
        final Context app = getApplicationContext();
        BgWork.run(() -> {
            final List<String[]> rows = new ArrayList<>();
            Set<String> busy = Popups.busyAccounts(app);
            for (RunStore.Run r : RunStore.all(app)) {
                boolean running = false;
                for (String id : r.ids) {
                    running |= busy.contains(id);
                }
                boolean held = Prefs.isLinkHeld(app, r.linkId);
                if (!running && r.waiting() <= 0) {
                    continue;
                }
                String status = held ? "Held" : running ? "Running" : "Pending";
                rows.add(new String[]{r.linkId, r.title == null ? r.url : r.title, status,
                        r.openedCount() + " of " + r.total(), held ? "1" : "0"});
            }
            final StringBuilder sig = new StringBuilder();
            for (String[] row : rows) {
                sig.append(TextUtils.join("|", row)).append(';');
            }
            this.handler.post(() -> {
                if (!sig.toString().equals(this.lastOrdersSignature)) {
                    this.lastOrdersSignature = sig.toString();
                    renderOrders(rows);
                }
            });
        });
    }

    private void renderOrders(List<String[]> rows) {
        this.orders.removeAllViews();
        if (rows.isEmpty()) {
            this.orders.addView(Ui.text(this.ui, "No orders running or waiting", 13.0f, R.color.muted, false),
                    new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        for (final String[] row : rows) {
            final String linkId = row[0];
            final boolean held = "1".equals(row[4]);
            LinearLayout card = new LinearLayout(this.ui);
            card.setOrientation(LinearLayout.VERTICAL);
            int pad = Ui.dp(this.ui, 10.0f);
            card.setPadding(pad, pad, pad, pad);
            card.setBackground(Ui.card(this.ui, 16.0f));
            card.addView(Ui.text(this.ui, row[1], 14.0f, R.color.text, true));
            card.addView(CardUi.label(this.ui, row[2] + "  \u00b7  " + row[3] + " pages", 12.0f, R.color.muted, false),
                    new LinearLayout.LayoutParams(-1, -2));
            LinearLayout buttons = new LinearLayout(this.ui);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            TextView holdBtn = Ui.tonalButton(this.ui, held ? "Resume" : "Hold");
            holdBtn.setOnClickListener(v -> {
                final Context app = getApplicationContext();
                BgWork.run(() -> {
                    Prefs.setLinkHeld(app, linkId, !held);
                    if (held) {
                        Popups.pump(app, 0);
                    }
                });
            });
            buttons.addView(holdBtn, new LinearLayout.LayoutParams(0, -2, 1.0f));
            TextView stopBtn = Ui.textButton(this.ui, "Stop", R.color.danger);
            stopBtn.setOnClickListener(v -> {
                final Context app = getApplicationContext();
                BgWork.run(() -> Popups.stopLink(app, linkId));
            });
            buttons.addView(stopBtn, new LinearLayout.LayoutParams(-2, -2));
            card.addView(buttons, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.dp(this.ui, 6.0f);
            this.orders.addView(card, lp);
        }
    }

    private void rebuildList() {
        this.list.removeAllViews();
        this.list.addView(this.emptyText, new LinearLayout.LayoutParams(-1, -2));
        int number = 0;
        for (String[] w : this.shown) {
            final String id = w[0];
            number++;
            LinearLayout card = new LinearLayout(this.ui);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(Ui.shape(Ui.color(this.ui, R.color.chip), Ui.dp(this.ui, 12.0f)));
            int p = Ui.dp(this.ui, 8.0f);
            card.setPadding(Ui.dp(this.ui, 6.0f), p, p, p);
            CheckBox box = new CheckBox(this.ui);
            box.setChecked(this.selected.contains(id));
            box.setOnCheckedChangeListener((b, checked) -> {
                if (checked) {
                    this.selected.add(id);
                } else {
                    this.selected.remove(id);
                }
                refresh();
            });
            card.addView(box, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout names = new LinearLayout(this.ui);
            names.setOrientation(LinearLayout.VERTICAL);
            TextView title = Ui.text(this.ui, "Window " + number, 14.0f, R.color.text, true);
            TextView account = Ui.text(this.ui, w[1], 12.0f, R.color.muted, false);
            account.setSingleLine(true);
            account.setEllipsize(TextUtils.TruncateAt.END);
            names.addView(title, new LinearLayout.LayoutParams(-1, -2));
            names.addView(account, new LinearLayout.LayoutParams(-1, -2));
            card.addView(names, new LinearLayout.LayoutParams(0, -2, 1.0f));
            TextView restart = Ui.textButton(this.ui, "Restart", R.color.primary_text);
            restart.setOnClickListener(v -> {
                final Context app = getApplicationContext();
                BgWork.run(() -> Popups.restartWindow(app, id));
            });
            card.addView(restart, new LinearLayout.LayoutParams(-2, -2));
            TextView close = Ui.textButton(this.ui, "Close", R.color.danger);
            close.setOnClickListener(v -> {
                final Context app = getApplicationContext();
                this.selected.remove(id);
                BgWork.run(() -> Popups.closeByUser(app, id));
            });
            card.addView(close, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
            cardLp.bottomMargin = Ui.dp(this.ui, 6.0f);
            this.list.addView(card, cardLp);
        }
    }

    /** Adds the panel to the screen, or moves it to its place, keeping it on screen. */
    private void placePanel() {
        if (this.wm == null || this.panel == null) {
            return;
        }
        WindowManager.LayoutParams p = panelParams();
        try {
            if (!this.attached) {
                this.wm.addView(this.panel, p);
                this.attached = true;
            } else {
                this.wm.updateViewLayout(this.panel, p);
            }
        } catch (Throwable ignored) {
            // the screen may be changing; the next update places it again
        }
    }

    private WindowManager.LayoutParams panelParams() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int screenW = dm.widthPixels;
        int screenH = dm.heightPixels;
        // Compact card: narrower on phones, a little wider on tablets, never wider than the screen minus a margin.
        int maxW = Ui.dp(this.ui, dm.widthPixels >= 600 * dm.density ? 340.0f : 290.0f);
        int width = this.expanded ? Math.min(screenW - Ui.dp(this.ui, 24.0f), maxW) : Ui.dp(this.ui, 56.0f);
        int height = this.expanded ? Math.min(screenH - Ui.dp(this.ui, 48.0f), Ui.dp(this.ui, 560.0f)) : Ui.dp(this.ui, 56.0f);
        if (this.panelX < 0 || this.panelY < 0) {
            // Not placed yet: bottom right, above the navigation bar.
            this.panelX = screenW - width - Ui.dp(this.ui, 16.0f);
            this.panelY = screenH - height - Ui.dp(this.ui, 120.0f);
        }
        this.panelX = Math.max(0, Math.min(this.panelX, screenW - width));
        this.panelY = Math.max(0, Math.min(this.panelY, screenH - Ui.dp(this.ui, 56.0f)));
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(width, WindowManager.LayoutParams.WRAP_CONTENT,
                Compat.OVERLAY_TYPE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START;
        p.x = this.panelX;
        p.y = this.panelY;
        return p;
    }
}
