package jp.wolfx.mceew;

import jp.wolfx.mceew.testing.ProxyProcessorContract;

class BungeeMessageProcessorTest implements ProxyProcessorContract {
    @Override
    public WolfxMessageProcessor createProcessor(boolean[] enabled, String timeFormat) {
        return new BungeeMessageProcessor(
                enabled[0], enabled[1], enabled[2], enabled[3], enabled[4], enabled[5], timeFormat);
    }
}
