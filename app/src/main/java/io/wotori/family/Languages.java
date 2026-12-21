package io.wotori.family;

import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;

final class Languages {
    // An empty tag clears the override and follows the device languages.
    static final String[] TAGS = {"", "ru", "en", "zh-Hans"};

    static Context wrap(Context base) {
        if (Build.VERSION.SDK_INT >= 33) return base;
        String tag = base.getSharedPreferences("parent", 0).getString("language", "");
        if (tag.isEmpty()) return base;
        Configuration config = new Configuration();
        config.setLocales(LocaleList.forLanguageTags(tag));
        return base.createConfigurationContext(config);
    }

    static int selected(Context context) {
        String tag = Build.VERSION.SDK_INT >= 33
                ? context.getSystemService(LocaleManager.class).getApplicationLocales().toLanguageTags()
                : context.getSharedPreferences("parent", 0).getString("language", "");
        for (int i = 1; i < TAGS.length; i++) {
            if (tag.equals(TAGS[i]) || tag.startsWith(TAGS[i] + "-")) return i;
        }
        return 0;
    }

    static void apply(MainActivity activity, int index) {
        if (selected(activity) == index) return;
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager.class)
                    .setApplicationLocales(LocaleList.forLanguageTags(TAGS[index]));
        } else {
            activity.getSharedPreferences("parent", 0).edit().putString("language", TAGS[index]).apply();
            activity.recreate();
        }
    }
}
