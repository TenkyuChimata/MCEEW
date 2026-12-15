package jp.wolfx.mceew.i18n;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;

/** A resolved server language. Resolve auto once per configuration snapshot. */
public enum Language {
    EN("en"), JA("ja"), ZH_CN("zh-CN"), ZH_TW("zh-TW");

    private final String tag;
    private final Properties messages;
    final Properties comments;

    Language(String tag) {
        this.tag = tag;
        messages = load("messages");
        comments = load("comments");
    }

    public String tag() {
        return tag;
    }

    public static Language resolve(Object setting) {
        if ("auto".equals(setting)) return detect(Locale.getDefault());
        for (Language language : values()) {
            if (language.tag.equals(setting)) return language;
        }
        throw new IllegalArgumentException("language must be auto, en, ja, zh-CN or zh-TW");
    }

    static Language detect(Locale locale) {
        if ("ja".equals(locale.getLanguage())) return JA;
        if (!"zh".equals(locale.getLanguage())) return EN;
        if ("Hant".equals(locale.getScript())) return ZH_TW;
        if ("Hans".equals(locale.getScript())) return ZH_CN;
        switch (locale.getCountry()) {
            case "TW": case "HK": case "MO": return ZH_TW;
            default: return ZH_CN;
        }
    }

    public String text(String key, Object... args) {
        String pattern = messages.getProperty(key, EN.messages.getProperty(key, key));
        // Query templates contain literal %field% tokens for PlaceholderRenderer.
        return args.length == 0 ? pattern : String.format(Locale.ROOT, pattern, args);
    }

    private Properties load(String bundle) {
        String name = bundle + "-" + tag + ".properties";
        Properties values = new Properties();
        try (InputStream input = Language.class.getResourceAsStream(name)) {
            if (input != null) {
                values.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            } else if ("en".equals(tag)) {
                throw new IllegalStateException("Missing English resource " + name);
            }
            return values;
        } catch (IOException error) {
            throw new IllegalStateException("Cannot read " + name, error);
        }
    }
}
