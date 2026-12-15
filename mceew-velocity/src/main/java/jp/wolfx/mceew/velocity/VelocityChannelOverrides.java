package jp.wolfx.mceew.velocity;

/** Nullable configuration values that override an inherited channel policy. */
record VelocityChannelOverrides(Boolean chat, Boolean title, Boolean sound, Boolean bossBar) {
    static final VelocityChannelOverrides EMPTY = new VelocityChannelOverrides(null, null, null, null);

    VelocityChannelPolicy applyTo(VelocityChannelPolicy inherited) {
        return new VelocityChannelPolicy(
                chat == null ? inherited.chat() : chat,
                title == null ? inherited.title() : title,
                sound == null ? inherited.sound() : sound,
                bossBar == null ? inherited.bossBar() : bossBar);
    }
}
