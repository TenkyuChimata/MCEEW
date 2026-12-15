package jp.wolfx.mceew.i18n;

import java.util.function.Consumer;

/** Keep command syntax and legacy chat formatting independent of the translated descriptions. */
public enum CommandHelp {
    ROOT("", "test", "info", "reload"),
    PUBLIC("", "info"),
    ADMIN("test", "reload"),
    INFO("info jma", "info cenc", "info tsunami|special"),
    TEST("test forecast", "test alert", "test sc", "test fj", "test cwa", "test cenc", "test cq",
            "test tsunami|special");

    private final String[] arguments;

    CommandHelp(String... arguments) {
        this.arguments = arguments;
    }

    public void send(Language language, Consumer<String> send) {
        for (String argument : arguments) {
            String suffix = argument.isEmpty() ? "" : " " + argument;
            String key = argument.isEmpty() ? "root" : argument.replace(' ', '.');
            send.accept("§a[MCEEW] §3/eew" + suffix + "§a - " + language.text("help." + key));
        }
    }
}
