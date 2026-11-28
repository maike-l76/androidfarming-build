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
        // The chosen theme is applied here, so every screen and floating window resolves values-night the same way.
        String theme = Prefs.theme(context);
        if (!"system".equals(theme)) {
            int night = "dark".equals(theme) ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
            configuration.uiMode = (configuration.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;
        }
        return context.createConfigurationContext(configuration);
    }

    public static void change(Context context, String str) {
        Prefs.setLang(context, str);
        version++;
    }
}
