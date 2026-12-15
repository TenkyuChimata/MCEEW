package jp.wolfx.mceew.velocity;

/** Immutable effective delivery-channel policy for one notification recipient. */
record VelocityChannelPolicy(boolean chat, boolean title, boolean sound, boolean bossBar) {
}
