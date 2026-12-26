package app.androidfarming;

import app.androidfarming.backup.Backup;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Moves chosen accounts between phones. Export puts only the selected accounts (and their pages) in an
 * encrypted .swbk file locked with a password the user types; import reads such a file and adds
 * what this phone does not have yet. Nothing already on the phone is removed.
 */
final class AccountTransfer {
    static final int REQ_IMPORT_FILE = 93;
    private static final int MAX_FILE = 64 * 1024 * 1024;
    private static final int MIN_PASSWORD = 12;

    private AccountTransfer() {
    }

    // ------------------------------------------------------------------ export

    /**
     * The chosen accounts plus what belongs with them: a chosen account brings all its pages, a chosen
     * page brings its account (a page cannot be restored without it).
     */
    static List<Account> withRelatives(Context c, Collection<String> ids) {
        List<Account> all = AccountStore.get(c).allForBackup();
        Set<String> chosen = new HashSet<>(ids);
        Set<String> roots = new HashSet<>();
        for (Account a : all) {
            if (chosen.contains(a.id)) {
                roots.add(a.isPage() && a.parentId != null ? a.parentId : a.id);
            }
        }
        List<Account> out = new ArrayList<>();
        for (Account a : all) {
            boolean isRoot = !a.isPage() && roots.contains(a.id);
            boolean pageOfChosen = a.isPage() && (chosen.contains(a.id) || (a.parentId != null && chosen.contains(a.parentId)));
            if (isRoot || pageOfChosen) {
                out.add(a);
            }
        }
        return out;
    }

    /** Asks for a password, builds the encrypted file in the background and saves it in Downloads. */
    static void export(final Activity host, Collection<String> ids) {
        final List<Account> chosen = withRelatives(host, ids);
        if (chosen.isEmpty()) {
            Ui.toast(host, R.string.transfer_nothing);
            return;
        }
        int mains = 0;
        for (Account a : chosen) {
            if (!a.isPage()) {
                mains++;
            }
        }
        final int accountCount = mains;
        askPassword(host, "Export " + mains + (mains == 1 ? " account" : " accounts"),
                "The file is locked with this password. Write it down: without it the file cannot be opened.", "Export", true, password -> {
                    Ui.toast(host, R.string.transfer_working);
                    final Context app = host.getApplicationContext();
                    BgWork.run(() -> {
                        try {
                            Set<String> marked = new HashSet<>();
                            Set<String> allMarked = Prefs.marked(app);
                            for (Account a : chosen) {
                                if (allMarked.contains(a.id)) {
                                    marked.add(a.id);
                                }
                            }
                            byte[] file = Backup.create(chosen, marked, password);
                            String name = "AndroidFarming-accounts-"
                                    + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(new Date()) + ".swbk";
                            final Uri uri = HistoryExport.save(app, name, "application/octet-stream", file);
                            final String shown = name;
                            host.runOnUiThread(() -> {
                                if (!host.isFinishing()) {
                                    exported(host, shown, uri, accountCount);
                                }
                            });
                        } catch (Throwable th) {
                            CrashLog.record("Account export failed", th);
                            host.runOnUiThread(() -> Ui.toast(host, R.string.transfer_failed));
                        }
                    });
                });
    }

    private static void exported(final Activity host, String name, final Uri uri, int count) {
        LinearLayout box = box(host);
        box.addView(Ui.text(host, "Saved to Downloads", 19.0f, R.color.text, true));
        TextView info = Ui.text(host, count + (count == 1 ? " account" : " accounts") + "  \u00b7  " + name, 14.0f, R.color.muted, false);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(-1, -2);
        infoLp.topMargin = Ui.dp(host, 6.0f);
        infoLp.bottomMargin = Ui.dp(host, 16.0f);
        box.addView(info, infoLp);
        final Dialog sheet = Ui.sheet(host, box);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-1, -2);
        gap.bottomMargin = Ui.dp(host, 10.0f);
        if (uri != null) {
            TextView share = Ui.primaryButton(host, "Share the file", R.color.primary);
            box.addView(share, gap);
            share.setOnClickListener(v -> {
                sheet.dismiss();
                try {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("application/octet-stream");
                    send.putExtra(Intent.EXTRA_STREAM, uri);
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    host.startActivity(Intent.createChooser(send, "Share accounts file"));
                } catch (Throwable th) {
                    Ui.toast(host, R.string.transfer_failed);
                }
            });
        }
        TextView close = Ui.textButton(host, "Done", R.color.muted);
        box.addView(close, new LinearLayout.LayoutParams(-1, -2));
        close.setOnClickListener(v -> sheet.dismiss());
        sheet.show();
    }

    // ------------------------------------------------------------------ import

        /** Handles the file the user picked. Returns true when the request code was ours. */
    static boolean onResult(final Activity host, int request, int result, Intent data, final Runnable refresh) {
        if (request != REQ_IMPORT_FILE) {
            return false;
        }
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) {
            return true;
        }
        final Uri uri = data.getData();
        byte[] bytes;
        try {
            bytes = read(host, uri);
        } catch (Throwable th) {
            CrashLog.record("Account import: file could not be read", th);
            Ui.toast(host, R.string.transfer_unreadable);
            return true;
        }
        final byte[] file = bytes;
        askPassword(host, "Import accounts", "Type the password this file was locked with.", "Import", false, password -> {
            Ui.toast(host, R.string.transfer_working);
            final Context app = host.getApplicationContext();
            BgWork.run(() -> {
                try {
                    final Backup.Data parsed = Backup.open(file, password);
                    int mains = 0;
                    for (Account a : parsed.accounts) {
                        if (!a.isPage()) {
                            mains++;
                        }
                    }
                    final int accountCount = mains;
                    if (!parsed.accounts.isEmpty()) {
                        AccountStore.get(app).importAccounts(parsed.accounts);
                    }
                    for (String id : parsed.marked) {
                        Prefs.setMarked(app, id, true);
                    }
                    host.runOnUiThread(() -> {
                        android.widget.Toast.makeText(host, host.getString(R.string.transfer_done, accountCount), android.widget.Toast.LENGTH_LONG).show();
                        refresh.run();
                    });
                } catch (java.security.GeneralSecurityException | org.json.JSONException bad) {
                    host.runOnUiThread(() -> Ui.toast(host, R.string.transfer_wrong_password));
                } catch (Throwable th) {
                    CrashLog.record("Account import failed", th);
                    host.runOnUiThread(() -> Ui.toast(host, R.string.transfer_failed));
                }
            });
        });
        return true;
    }

    private static byte[] read(Context c, Uri uri) throws Exception {
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new java.io.IOException("no stream");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > MAX_FILE) {
                    throw new java.io.IOException("file too large");
                }
            }
            return out.toByteArray();
        }
    }

    // ------------------------------------------------------------------ password dialog

    interface PasswordResult {
        void onPassword(String password);
    }

    private static LinearLayout box(Activity host) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(host, 24.0f);
        box.setPadding(pad, Ui.dp(host, 14.0f), pad, Ui.dp(host, 20.0f));
        return box;
    }

    private static void askPassword(final Activity host, String title, String note, String action, boolean confirm, final PasswordResult result) {
        LinearLayout box = box(host);
        box.addView(Ui.text(host, title, 19.0f, R.color.text, true));
        TextView text = Ui.text(host, note, 14.0f, R.color.muted, false);
        text.setLineSpacing(0.0f, 1.2f);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(-1, -2);
        textLp.topMargin = Ui.dp(host, 6.0f);
        textLp.bottomMargin = Ui.dp(host, 12.0f);
        box.addView(text, textLp);
        final EditText first = field(host, "Password");
        box.addView(first, new LinearLayout.LayoutParams(-1, Ui.dp(host, 48.0f)));
        final EditText second = confirm ? field(host, "Type the password again") : null;
        if (second != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(host, 48.0f));
            lp.topMargin = Ui.dp(host, 8.0f);
            box.addView(second, lp);
        }
        TextView go = Ui.primaryButton(host, action, R.color.primary);
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(-1, -2);
        goLp.topMargin = Ui.dp(host, 14.0f);
        box.addView(go, goLp);
        TextView cancel = Ui.textButton(host, host.getString(R.string.cancel), R.color.muted);
        box.addView(cancel, new LinearLayout.LayoutParams(-1, -2));
        final Dialog sheet = Ui.sheet(host, box);
        if (sheet.getWindow() != null) {
            sheet.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        cancel.setOnClickListener(v -> sheet.dismiss());
        go.setOnClickListener(v -> {
            String one = first.getText().toString();
            if (one.length() < MIN_PASSWORD) {
                first.setError("At least " + MIN_PASSWORD + " characters");
                return;
            }
            if (weakPassword(one)) {
                first.setError("Use a unique passphrase, not a repeated or common password");
                return;
            }
            if (second != null && !one.equals(second.getText().toString())) {
                second.setError("The passwords are not the same");
                return;
            }
            sheet.dismiss();
            result.onPassword(one);
        });
        sheet.show();
    }

    private static boolean weakPassword(String password) {
        if (password == null) {
            return true;
        }
        String normalized = password.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return true;
        }
        boolean repeated = true;
        for (int i = 1; i < normalized.length(); i++) {
            if (normalized.charAt(i) != normalized.charAt(0)) {
                repeated = false;
                break;
            }
        }
        if (repeated) {
            return true;
        }
        return normalized.equals("password123")
                || normalized.equals("123456789012")
                || normalized.equals("qwerty123456")
                || normalized.equals("androidfarming");
    }

    private static EditText field(Activity host, String hint) {
        EditText input = new EditText(host);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setTextSize(2, 16.0f);
        input.setTextColor(Ui.color(host, R.color.text));
        input.setHintTextColor(Ui.color(host, R.color.muted));
        input.setBackground(Ui.card(host, 14.0f));
        input.setPadding(Ui.dp(host, 16.0f), 0, Ui.dp(host, 16.0f), 0);
        return input;
    }
}
