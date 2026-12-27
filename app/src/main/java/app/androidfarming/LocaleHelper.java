package app.androidfarming;

import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

/* loaded from: classes.dex */
final class LocaleHelper {
    static int version = 0;

    private LocaleHelper() {
    }

    public static Context wrap(Context context) {
        Locale locale = new Locale(Prefs.lang(context));
        Locale.setDefault(locale);
        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        configuration.setLocale(locale);
        // Very large system font settings break the fixed-height rows and window cards.
        configuration.fontScale = Math.min(configuration.fontScale, 1.1f);
        return context.createConfigurationContext(configuration);
    }

    public static void change(Context context, String str) {
        Prefs.setLang(context, str);
        version++;
    }
}
