package app.androidfarming;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Keeps the stack trace of the last crash on the phone. The next time the app opens it offers
 * the report to share, so a crash can be fixed instead of disappearing.
 */
final class CrashReport {
    private static final String FILE = "last_crash.txt";

    private CrashReport() {
    }

    static void install(final Context app) {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                try {
                    StringWriter trace = new StringWriter();
                    error.printStackTrace(new PrintWriter(trace));
                    String stamp = new SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.US).format(new Date());
                    write(app, "Time: " + stamp + "\nThread: " + thread.getName() + "\n\n" + trace);
                } catch (Throwable ignored) {
                    // Never let the reporter itself hide the original crash.
                }
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                }
            }
        });
    }

    private static void write(Context context, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(new File(context.getFilesDir(), FILE))) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String read(Context context) {
        try {
            File file = new File(context.getFilesDir(), FILE);
            if (!file.exists()) {
                return null;
            }
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private static void clear(Context context) {
        new File(context.getFilesDir(), FILE).delete();
    }

    /** Shows the saved report, if the last run crashed, with Share and Dismiss. */
    static void offer(final Context context) {
        final String report = read(context);
        if (report == null) {
            return;
        }
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(1);
        int pad = Ui.dp(context, 20.0f);
        box.setPadding(pad, pad, pad, Ui.dp(context, 16.0f));
        box.addView(Ui.text(context, "The app closed unexpectedly", 18.0f, R.color.text, true));
        TextView body = Ui.text(context, "Share this report so the problem can be fixed. It stays on this phone until you share or dismiss it.", 14.0f, R.color.muted, false);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(-1, -2);
        bodyParams.topMargin = Ui.dp(context, 8.0f);
        box.addView(body, bodyParams);
        LinearLayout buttons = new LinearLayout(context);
        buttons.setOrientation(0);
        buttons.setGravity(8388629);
        final Dialog[] holder = new Dialog[1];
        TextView dismiss = Ui.textButton(context, "Dismiss", R.color.muted);
        dismiss.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                clear(context);
                holder[0].dismiss();
            }
        });
        TextView share = Ui.primaryButton(context, "Share report", R.color.primary);
        share.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("text/plain");
                send.putExtra(Intent.EXTRA_SUBJECT, "Android Farming crash report");
                send.putExtra(Intent.EXTRA_TEXT, report);
                context.startActivity(Intent.createChooser(send, "Share report"));
                clear(context);
                holder[0].dismiss();
            }
        });
        buttons.addView(dismiss);
        buttons.addView(share);
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, -2);
        buttonParams.topMargin = Ui.dp(context, 14.0f);
        box.addView(buttons, buttonParams);
        holder[0] = Ui.modal(context, box);
        holder[0].show();
    }
}
