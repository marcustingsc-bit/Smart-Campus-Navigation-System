package com.example.smartcampusnavigation;

import android.content.Context;
import java.util.HashMap;
import java.util.Map;

/**
 * Whole-sentence translations for Level 3 route guidance.
 * Room IDs, BLE checkpoint IDs and QR payloads remain unchanged.
 * Never translate individual words in route instructions: that mixes grammar.
 */
final class Level3GuideText {
    private static final Map<String, String[]> SENTENCES = new HashMap<>();
    private Level3GuideText() { }
    private static void add(String en, String zh, String ms) {
        SENTENCES.put(en, new String[]{zh, ms});
    }
    static {
        add("Leave the lower A304/A305 doorway, turn LEFT to the right corridor and walk UP toward L3B4 wall.",
                "从 A304/A305 下方门口离开，左转进入右侧走廊，沿走廊向上走至 L3B4 墙边。",
                "Keluar melalui pintu bawah A304/A305, belok kiri ke koridor sebelah kanan dan berjalan ke atas menuju dinding L3B4.");
        add("Leave Registrar Office and walk RIGHT to L3B1 Lift; scan the Level 3 Lift QR.",
                "离开 Registrar Office 后向右走至 L3B1 电梯，在电梯处扫描 3 楼电梯二维码。",
                "Keluar dari Pejabat Pendaftar dan berjalan ke kanan menuju Lif L3B1; imbas kod QR Lif Aras 3.");
        add("Leave Academic Office, turn RIGHT into main corridor, then DOWN to L3B1 Lift.",
                "离开 Academic Office，右转进入主走廊，再沿地图向下走至 L3B1 电梯。",
                "Keluar dari Pejabat Akademik, belok kanan ke koridor utama, kemudian berjalan ke bawah pada peta menuju Lif L3B1.");
        add("Leave the Hall, turn RIGHT along upper corridor toward L3B2 FIRST TURN.",
                "离开礼堂后右转，沿上方走廊前往 L3B2 第一个转角。",
                "Keluar dari dewan, belok kanan melalui koridor atas menuju L3B2 Selekoh Pertama.");
        add("Leave Toilet, walk LEFT along the upper corridor toward L3B2 FIRST TURN.",
                "离开厕所后向左沿上方走廊走至 L3B2 第一个转角。",
                "Keluar dari tandas, berjalan ke kiri melalui koridor atas menuju L3B2 Selekoh Pertama.");
        add("Leave A301 and follow upper corridor LEFT toward L3B2 FIRST TURN.",
                "离开 A301 后沿上方走廊向左走至 L3B2 第一个转角。",
                "Keluar dari A301 dan ikut koridor atas ke kiri menuju L3B2 Selekoh Pertama.");
        add("Leave A306 upper doorway, go RIGHT to the corridor, then UP toward L3B3 SECOND TURN.",
                "从 A306 上方门口离开，向右进入走廊，再沿地图向上走至 L3B3 第二个转角。",
                "Keluar melalui pintu atas A306, berjalan ke kanan ke koridor, kemudian ke atas menuju L3B3 Selekoh Kedua.");
        add("Leave the classroom and follow the red route toward Level 3 Lift.",
                "离开教室，沿地图上的红色路线前往 3 楼电梯。",
                "Keluar dari bilik kuliah dan ikut laluan merah menuju Lif Aras 3.");
        add("At L3B4 A304/A305 wall, go UP along the right corridor toward L3B3 SECOND TURN.",
                "到达 L3B4（A304/A305 墙边）后，沿右侧走廊向上走至 L3B3 第二个转角。",
                "Di L3B4 (dinding A304/A305), ikut koridor kanan ke atas menuju L3B3 Selekoh Kedua.");
        add("At L3B3 SECOND TURN, turn LEFT along the upper corridor toward L3B2 FIRST TURN.",
                "到达 L3B3 第二个转角后左转，沿上方走廊前往 L3B2 第一个转角。",
                "Di L3B3 Selekoh Kedua, belok kiri melalui koridor atas menuju L3B2 Selekoh Pertama.");
        add("At L3B2 FIRST TURN, turn DOWN along the main corridor toward L3B1 LIFT.",
                "到达 L3B2 第一个转角后沿主走廊向下，前往 L3B1 电梯。",
                "Di L3B2 Selekoh Pertama, berjalan ke bawah melalui koridor utama menuju Lif L3B1.");
        add("Level 3 Lift zone detected. Check the lift sign and scan the LEVEL 3 LIFT QR to finish.",
                "已检测到 3 楼电梯区域。请确认电梯标识，并扫描 3 楼电梯二维码以完成导航。",
                "Zon Lif Aras 3 dikesan. Semak papan tanda lif dan imbas kod QR Lif Aras 3 untuk menamatkan navigasi.");
        add("From L3B1 Lift, go LEFT to Registrar Office doorway and scan its QR.",
                "从 L3B1 电梯向左走至 Registrar Office 门口，并扫描该处二维码。",
                "Dari Lif L3B1, berjalan ke kiri menuju pintu Pejabat Pendaftar dan imbas kod QR di situ.");
        add("From L3B1 Lift, head UP the main corridor, then LEFT toward Academic Office doorway.",
                "从 L3B1 电梯沿主走廊向上走，再左转至 Academic Office 门口。",
                "Dari Lif L3B1, ikut koridor utama ke atas kemudian belok kiri menuju pintu Pejabat Akademik.");
        add("From L3B1 Lift, follow the main corridor UP toward L3B2 FIRST TURN.",
                "从 L3B1 电梯沿主走廊向上直走至 L3B2 第一个转角。",
                "Dari Lif L3B1, ikut koridor utama ke atas menuju L3B2 Selekoh Pertama.");
        add("At L3B2, turn LEFT to the TSA entrance and scan its QR.",
                "到达 L3B2 后左转，前往 TSA 入口并扫描二维码。",
                "Di L3B2, belok kiri menuju pintu masuk TSA dan imbas kod QR.");
        add("At L3B2, turn RIGHT along the upper corridor toward Toilet (left of A301); scan the QR at the entrance.",
                "到达 L3B2 后右转，沿上方走廊前往 A301 左侧的厕所，并在入口扫描二维码。",
                "Di L3B2, belok kanan melalui koridor atas menuju tandas di kiri A301; imbas kod QR di pintu masuk.");
        add("At L3B2, go RIGHT toward A301 south doorway; check the door sign and scan its QR.",
                "到达 L3B2 后向右前往 A301 南侧门口，确认门牌并扫描二维码。",
                "Di L3B2, ke kanan menuju pintu selatan A301; semak papan tanda dan imbas kod QR.");
        add("At L3B2, turn RIGHT along the upper corridor toward L3B3 SECOND TURN.",
                "到达 L3B2 后右转，沿上方走廊前往 L3B3 第二个转角。",
                "Di L3B2, belok kanan melalui koridor atas menuju L3B3 Selekoh Kedua.");
        add("At L3B3, continue RIGHT to the A302 vestibule, then UP briefly and RIGHT to its doorway. Scan QR.",
                "到达 L3B3 后继续向右至 A302 门厅，再稍微向上走并右转至门口，扫描二维码。",
                "Di L3B3, terus ke kanan menuju ruang masuk A302, kemudian sedikit ke atas dan belok kanan ke pintunya. Imbas QR.");
        add("At L3B3, continue RIGHT toward A303 doorway; scan its QR.",
                "到达 L3B3 后继续向右前往 A303 门口，并扫描二维码。",
                "Di L3B3, terus ke kanan menuju pintu A303 dan imbas kod QR.");
        add("At L3B3, turn DOWN briefly and LEFT to A306 upper doorway; scan QR.",
                "到达 L3B3 后先稍微向下走，再左转至 A306 上方门口，并扫描二维码。",
                "Di L3B3, berjalan sedikit ke bawah kemudian belok kiri menuju pintu atas A306; imbas QR.");
        add("At L3B3, turn DOWN the right corridor toward L3B4 A304/A305 wall.",
                "到达 L3B3 后沿右侧走廊向下走，前往 L3B4（A304/A305 墙边）。",
                "Di L3B3, berjalan ke bawah melalui koridor kanan menuju dinding L3B4 A304/A305.");
        add("Near L3B4 A304/A305 wall, continue DOWN to the lower Science Lab doorway, then RIGHT; scan the lab QR.",
                "到达 L3B4（A304/A305 墙边）附近后继续向下走至科学实验室下方门口，再右转并扫描实验室二维码。",
                "Berhampiran dinding L3B4 A304/A305, terus ke bawah menuju pintu bawah Makmal Sains, kemudian belok kanan dan imbas QR makmal.");
        add("Follow the red corridor route and scan the destination QR at the door.",
                "请沿走廊上的红色路线前进，到达门口后扫描目的地二维码。",
                "Ikut laluan merah di koridor dan imbas kod QR destinasi di pintu.");
        add("Leave A302 and head LEFT along the upper corridor toward L3B3 SECOND TURN.",
                "离开 A302 后沿上方走廊向左走至 L3B3 第二个转角。",
                "Keluar dari A302 dan berjalan ke kiri melalui koridor atas menuju L3B3 Selekoh Kedua.");
        add("Leave A303 and head LEFT along the upper corridor toward L3B3 SECOND TURN.",
                "离开 A303 后沿上方走廊向左走至 L3B3 第二个转角。",
                "Keluar dari A303 dan berjalan ke kiri melalui koridor atas menuju L3B3 Selekoh Kedua.");
    }

    private static String translated(Context c, String english) {
        if (AppLanguage.EN.equals(AppLanguage.get(c))) return english;
        String[] values = SENTENCES.get(english);
        if (values == null) return english; // Clear fallback, never word-salad.
        return AppLanguage.ZH.equals(AppLanguage.get(c)) ? values[0] : values[1];
    }

    static String title(Context context, String room, boolean reverse, String beacon) {
        String language = AppLanguage.get(context);
        if (beacon == null || beacon.isEmpty()) {
            if (AppLanguage.ZH.equals(language)) {
                return (reverse ? "从 " + AppLanguage.t(context, room) : "从 3 楼电梯")
                        + "出发 · 路线指引（尚未经过 BLE 确认）";
            }
            if (AppLanguage.MS.equals(language)) {
                return "Mula dari " + (reverse ? AppLanguage.t(context, room) : "Lif Aras 3")
                        + " · Panduan laluan (belum disahkan BLE)";
            }
            return (reverse ? "Leave " + room : "Start from Level 3 Lift")
                    + " · route instruction (not BLE)";
        }
        if (AppLanguage.ZH.equals(language)) return beacon + " · 已确认 BLE 检查点（大致位置）";
        if (AppLanguage.MS.equals(language)) return beacon + " · Titik semak BLE disahkan (anggaran)";
        return beacon + " · BLE checkpoint confirmed (approximate)";
    }

    static String guidance(Context context, String room, boolean reverse, String beacon) {
        if (beacon != null && !beacon.isEmpty()) {
            return translated(context, Level3LocalRoutes.guidance(room, reverse, beacon));
        }
        String english = Level3LocalRoutes.initialGuidance(room, reverse);
        if (AppLanguage.EN.equals(AppLanguage.get(context))) return english;
        if (!reverse) {
            String destination = AppLanguage.t(context, Level3LocalRoutes.canonicalName(room));
            if (AppLanguage.ZH.equals(AppLanguage.get(context))) {
                return "从 3 楼电梯出发，沿地图上的红色路线前往 " + destination
                        + "。途中经过相应 BLE 检查点时，导航提示会自动更新。到达后请扫描目的地二维码确认。";
            }
            return "Bermula dari Lif Aras 3, ikut laluan merah pada peta menuju " + destination
                    + ". Arahan akan dikemas kini apabila titik semak BLE yang berkaitan dikesan. "
                    + "Imbas kod QR destinasi apabila tiba.";
        }
        return translated(context, english);
    }
}
