package jp.wolfx.mceew.format;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlaceholderRendererTest {
    @Test
    void rendersEveryCurrentPlaceholderInCallerOrder() {
        assertEquals(
                "警報|report|origin|46|37.6|137.2|region|7.4|10km|§d7|最終報|info",
                PlaceholderRenderer.render(
                        "%flag%|%report_time%|%origin_time%|%num%|%lat%|%lon%|"
                                + "%region%|%mag%|%depth%|%shindo%|%type%|%info%",
                        "%flag%", "警報",
                        "%report_time%", "report",
                        "%origin_time%", "origin",
                        "%num%", "46",
                        "%lat%", "37.6",
                        "%lon%", "137.2",
                        "%region%", "region",
                        "%mag%", "7.4",
                        "%depth%", "10km",
                        "%shindo%", "§d7",
                        "%type%", "最終報",
                        "%info%", "info"));
    }

    @Test
    void replacementsAreNeverInterpretedAsTemplateTokens() {
        assertEquals("%mag%|%mag%", PlaceholderRenderer.render(
                "%region%|%region%",
                "%region%", "%mag%",
                "%mag%", "5.0"));
    }

    @Test
    void dollarReplacementIsLiteral() {
        assertEquals("$1", PlaceholderRenderer.render(
                "%region%", "%region%", "$1"));
    }

    @Test
    void backslashReplacementIsLiteral() {
        assertEquals("A\\B", PlaceholderRenderer.render(
                "%region%", "%region%", "A\\B"));
    }

    @Test
    void optionalTextOwnsItsLabelsSeparatorsAndNewlines() {
        String template = "速報{? %type%}{?\n階級 %max_lpgm%}{?\n位置 %lat% / %lon%}{?\n震度 %shindo%}";
        assertEquals("速報\n階級 0", PlaceholderRenderer.render(template,
                "%type%", "", "%max_lpgm%", "0", "%lat%", "-34", "%lon%", "", "%shindo%", "§f不明"));
        assertEquals("速報 最終報\n位置 -34 / 0\n震度 §c6弱", PlaceholderRenderer.render(template,
                "%type%", "最終報", "%lat%", "-34", "%lon%", "0", "%shindo%", "§c6弱"));
        assertEquals("仮定値", PlaceholderRenderer.render("%depth%{? / %depth%}", "%depth%", "仮定値"));
    }

    @Test
    void optionalValuesAreLiteralAndExistingCustomSpacingIsPreserved() {
        String wire = "{?\n%mag%} $1\\x";
        assertEquals("\n [" + wire + "]\n\n%custom% ", PlaceholderRenderer.render(
                "\n [{?%info%}]\n\n%custom% ", "%info%", wire, "%mag%", "9"));
    }
}
