package jp.wolfx.mceew.notification;

/**
 * Identifies the existing notification path and its source-specific permission node.
 */
public enum NotificationSource {
    JMA_ALERT("mceew.notify.jma.alert", "緊急地震速報", "EEW"),
    JMA_FORECAST("mceew.notify.jma.forecast", "緊急地震速報", "EEW"),
    SICHUAN_EEW("mceew.notify.sc", "四川地震预警", "四川"),
    FUJIAN_EEW("mceew.notify.fj", "福建预警", "福建"),
    CWA_EEW("mceew.notify.cwa", "氣象署預警", "地震預警"),
    CENC_EEW("mceew.notify.cenc.eew", "台网地震预警", "台网"),
    CHONGQING_EEW("mceew.notify.cq", "重庆地震预警", "重庆"),
    JMA_EARTHQUAKE_LIST("mceew.notify.jma.eqlist"),
    CENC_EARTHQUAKE_LIST("mceew.notify.cenc.eqlist"),
    JMA_TSUNAMI("mceew.notify.jma.tsunami"),
    JMA_SPECIAL_EQ("mceew.notify.jma.special");

    private final String permissionNode;

    private final String screenTitle;
    private final String testScreenTitle;

    NotificationSource(String permissionNode) {
        this(permissionNode, "", "");
    }

    NotificationSource(String permissionNode, String screenTitle, String testScreenTitle) {
        this.screenTitle = screenTitle;
        this.testScreenTitle = testScreenTitle;
        this.permissionNode = permissionNode;
    }

    String screenTitle(boolean test) {
        return test ? testScreenTitle : screenTitle;
    }

    public String getPermissionNode() {
        return permissionNode;
    }
}
