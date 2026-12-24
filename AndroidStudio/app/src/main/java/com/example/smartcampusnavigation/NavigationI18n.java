package com.example.smartcampusnavigation;

import android.content.Context;

/**
 * Complete, contextual user-facing navigation messages for EN, ZH and MS.
 * Do not translate route IDs, destination matching names, Beacon IDs or QR payloads.
 * BLE signals represent approximate checkpoints, not continuous positioning.
 */
public final class NavigationI18n {
    private NavigationI18n() { }
    static String tr(Context c, String en, String zh, String ms) {
        String language = AppLanguage.get(c);
        if (AppLanguage.ZH.equals(language)) return zh;
        if (AppLanguage.MS.equals(language)) return ms;
        return en;
    }
    static String floor(Context c, int number) {
        return tr(c, "Level " + number, number + " 楼", "Aras " + number);
    }
    static String room(Context c, String source) {
        return AppLanguage.t(c, source == null ? "" : source);
    }
    static String level1Step(Context c, int target) {
        if (target == 1) return tr(c, "LEVEL 1 · MAP NAVIGATION", "1 楼 · 地图导航", "ARAS 1 · NAVIGASI PETA");
        return tr(c, "STEP 1 OF 2 · LEVEL 1", "第 1 / 2 步 · 1 楼", "LANGKAH 1 DARIPADA 2 · ARAS 1");
    }
    static String level1Route(Context c, String start, boolean stairs, String stairExit) {
        String connectorEn = stairs ? ("MIDDLE".equals(stairExit) ? "Middle Staircase" : "Upper Staircase") : "Lift";
        return room(c, start) + " → " + floor(c, 1) + " " + room(c, connectorEn);
    }
    static String level1StaticPosition(Context c) {
        return tr(c, "Level 1 · Blue dot = fixed start (not tracked)",
                "1 楼 · 蓝点表示固定起点（不是实时定位）",
                "Aras 1 · Titik biru menunjukkan tempat mula tetap (bukan lokasi langsung)");
    }
    static String level1Guidance(Context c, String start, boolean stairs,
                                 String stairExit, int targetFloor, boolean destinationHasStairRoute) {
        boolean entrance = "Main Entrance".equalsIgnoreCase(start);
        String en, zh, ms;
        if (!stairs) {
            if (entrance) {
                en = "Walk straight ahead from the Main Entrance. Follow the red route along the corridor. At the junction, turn right and continue to the Level 1 Lift.";
                zh = "从正门直走，沿走廊上的红色路线前进。到路口后右转，继续走到 1 楼电梯。";
                ms = "Jalan terus dari Pintu Masuk Utama mengikut laluan merah di koridor. Di simpang, belok kanan dan teruskan ke Lif Aras 1.";
            } else {
                en = "Follow the red route from " + start + " to the Level 1 Lift. Check corridor signs at each turn.";
                zh = "从" + room(c,start) + "沿红色路线前往 1 楼电梯，并在每个转角核对走廊标识。";
                ms = "Ikut laluan merah dari " + room(c,start) + " menuju Lif Aras 1. Semak papan tanda koridor di setiap selekoh.";
            }
        } else if ("MIDDLE".equals(stairExit)) {
            if (entrance) {
                en = "Walk straight ahead from the Main Entrance. At the corridor junction, turn left. Follow the red route to the Middle Staircase beside LT 1.";
                zh = "从正门直走，到走廊路口后左转。沿红色路线走到 LT 1 旁边的中间楼梯。";
                ms = "Jalan terus dari Pintu Masuk Utama. Di simpang koridor, belok kiri. Ikut laluan merah ke Tangga Tengah di sebelah LT 1.";
            } else {
                en = "Follow the red route from " + start + " to the Middle Staircase beside LT 1.";
                zh = "从" + room(c,start) + "沿红色路线前往 LT 1 旁边的中间楼梯。";
                ms = "Ikut laluan merah dari " + room(c,start) + " ke Tangga Tengah di sebelah LT 1.";
            }
        } else {
            if (entrance) {
                en = "Walk straight ahead from the Main Entrance. At the corridor junction, turn left and continue past LT 1. Follow the red route to the Upper Staircase near the Toilet.";
                zh = "从正门直走，到走廊路口后左转，经过 LT 1。沿红色路线走到厕所附近的上方楼梯。";
                ms = "Jalan terus dari Pintu Masuk Utama. Di simpang koridor, belok kiri melepasi LT 1. Ikut laluan merah ke Tangga Atas berhampiran tandas.";
            } else {
                en = "Follow the red route from " + start + " to the Upper Staircase near the Toilet.";
                zh = "从" + room(c,start) + "沿红色路线前往厕所附近的上方楼梯。";
                ms = "Ikut laluan merah dari " + room(c,start) + " ke Tangga Atas berhampiran tandas.";
            }
        }
        String nextEn, nextZh, nextMs;
        if (targetFloor == 1) {
            nextEn = "Tap Confirm after reaching your Level 1 destination.";
            nextZh = "到达 1 楼目的地后，点击确认。";
            nextMs = "Tekan Sahkan selepas tiba di destinasi Aras 1.";
        } else if (stairs && !destinationHasStairRoute) {
            nextEn = "On Level " + targetFloor + ", walk to that floor's Lift before continuing navigation.";
            nextZh = "到达" + targetFloor + " 楼后，请先走到该楼层的电梯，再继续导航。";
            nextMs = "Apabila tiba di Aras " + targetFloor + ", pergi ke lif di aras tersebut sebelum meneruskan navigasi.";
        } else if (destinationHasStairRoute) {
            nextEn = "On Level " + targetFloor + ", confirm at the selected staircase to continue navigation.";
            nextZh = "到达" + targetFloor + " 楼所选的楼梯出口后，请确认位置以继续导航。";
            nextMs = "Di Aras " + targetFloor + ", sahkan lokasi di tangga yang dipilih untuk meneruskan navigasi.";
        } else {
            nextEn = "Take the lift to Level " + targetFloor + ", then confirm your arrival to continue navigation.";
            nextZh = "乘电梯前往" + targetFloor + " 楼，到达后手动确认，再继续导航。";
            nextMs = "Naik lif ke Aras " + targetFloor + ", kemudian sahkan ketibaan untuk meneruskan navigasi.";
        }
        return "📍 " + tr(c, en + "\n" + nextEn, zh + "\n" + nextZh, ms + "\n" + nextMs);
    }
    static String level1Continue(Context c, int floor, boolean stairs, boolean actualStairEntry) {
        boolean chosenStairs = floor == 1 ? stairs : actualStairEntry;
        String loc = chosenStairs ? "Staircase" : "Lift";
        return tr(c, "I'M AT LEVEL " + floor + " " + loc.toUpperCase() + (floor == 1 ? " • CONFIRM" : " • CONTINUE"),
                "我已到达" + floor + " 楼" + (chosenStairs ? "楼梯" : "电梯") + (floor == 1 ? " · 确认" : " · 继续"),
                "SAYA DI " + (chosenStairs ? "TANGGA" : "LIF") + " ARAS " + floor + (floor == 1 ? " · SAHKAN" : " · TERUSKAN"));
    }
    static String level1ConfirmTitle(Context c, int floor, boolean stair) {
        if (floor == 1) return tr(c, "Confirm Level 1 destination", "确认 1 楼目的地", "Sahkan destinasi Aras 1");
        return tr(c, "Confirm Level " + floor + " " + (stair ? "Staircase" : "Lift"),
                "确认" + floor + " 楼" + (stair ? "楼梯" : "电梯"),
                "Sahkan " + (stair ? "Tangga" : "Lif") + " Aras " + floor);
    }
    static String level1ConfirmSameFloor(Context c, boolean stair) {
        return tr(c, "Are you physically at the Level 1 " + (stair ? "stairs" : "lift") + " entrance?",
                "你是否已经到达 1 楼" + (stair ? "楼梯" : "电梯") + "入口？",
                "Adakah anda benar-benar berada di pintu masuk " + (stair ? "tangga" : "lif") + " Aras 1?");
    }
    static String level1ConfirmBody(Context c, int target, boolean viaStairs, boolean needLift) {
        String connector = viaStairs ? "stairs" : "lift";
        String required = needLift ? "Lift" : (viaStairs ? "Staircase" : "Lift");
        String en = "Travel physically from the Level 1 " + connector + " to Level " + target + ". "
                + (needLift ? "There is NO supported BLE route starting from the staircase for this classroom. Walk to the Level " + target + " LIFT first, then confirm you are there. "
                : "Confirm you are physically at the Level " + target + " " + required + ". ")
                + "Level 1 does not detect your floor or track position.";
        String zh = "请从 1 楼" + (viaStairs ? "楼梯" : "电梯") + "实际前往" + target + " 楼。"
                + (needLift ? "此教室尚无从楼梯入口开始的 BLE 导航路线。请先走到" + target + " 楼电梯，再确认到达。"
                : "请确认你已实际到达" + target + " 楼" + (viaStairs ? "楼梯" : "电梯") + "。")
                + "1 楼无法自动识别你所在的楼层或实时追踪位置。";
        String ms = "Pergi secara fizikal dari " + (viaStairs ? "tangga" : "lif") + " Aras 1 ke Aras " + target + ". "
                + (needLift ? "Belum ada laluan BLE dari tangga untuk bilik ini. Pergi dahulu ke Lif Aras " + target + " dan sahkan ketibaan. "
                : "Sahkan bahawa anda benar-benar berada di " + (viaStairs ? "Tangga" : "Lif") + " Aras " + target + ". ")
                + "Aras 1 tidak mengesan aras atau menjejak lokasi anda secara langsung.";
        return tr(c, en, zh, ms);
    }
    static String level4Route(Context c, String start, String destination) {
        return floor(c, 4) + " " + room(c,start) + " → " + room(c,destination);
    }
    static String level4InitialTitle(Context c, String start) {
        return tr(c, "Start from " + start + " · route instruction (not BLE)",
                "从" + room(c,start) + "出发 · 路线指引（尚未经过 BLE 确认）",
                "Bermula dari " + room(c,start) + " · panduan laluan (belum disahkan BLE)");
    }
    static String level4BeaconTitle(Context c, String zone) {
        switch (zone) {
            case "Lift": return tr(c,"B1 · Lift beacon detected","B1 · 已检测到电梯信标","B1 · Beacon lif dikesan");
            case "First": return tr(c,"B2 · First Turn beacon detected","B2 · 已检测到第一个转角信标","B2 · Beacon selekoh pertama dikesan");
            case "Turn": return tr(c,"B3 · Second Turn beacon detected","B3 · 已检测到第二个转角信标","B3 · Beacon selekoh kedua dikesan");
            case "Lab": return tr(c,"B4 · Android Lab beacon detected","B4 · 已检测到 Android 实验室信标","B4 · Beacon Makmal Android dikesan");
            default: return tr(c,"BLE checkpoint detected","已检测到 BLE 检查点","Titik semak BLE dikesan");
        }
    }
    static String level4Initial(Context c, String room, boolean stairs, String stair) {
        if (stairs) return tr(c,
                "Start at the selected staircase exit and follow the red map line toward Android Lab. BLE confirmation has not occurred.",
                "请从所选楼梯出口出发，沿地图上的红色路线前往 Android 实验室。尚未经过 BLE 检查点确认。",
                "Mula di pintu keluar tangga yang dipilih. Ikut laluan merah pada peta menuju Makmal Android. Pengesahan BLE belum berlaku.");
        String guidance = level4Forward(c, room, "Lift");
        return guidance + tr(c, " Checkpoints are confirmed only when a BLE beacon is detected.",
                " 只有实际检测到 BLE 信标后，才会确认相应检查点。",
                " Titik semak hanya disahkan apabila beacon BLE benar-benar dikesan.");
    }
    static String level4Forward(Context c, String requested, String zone) {
        String room = Level4LocalRoutes.canonicalName(requested);
        String english = Level4LocalRoutes.bleInstruction(room, zone);
        if (english == null) return "";
        if (AppLanguage.EN.equals(AppLanguage.get(c))) return english;
        String zh = "", ms = "";
        if ("Lift".equals(zone)) {
            if (Level4LocalRoutes.TOILET.equals(room)) {
                zh = "已确认 B1 电梯检查点。沿主走廊前往 B2 第一个转角，在 B2 向右进入上方走廊，沿厕所支线前进，抵达门口后扫描厕所二维码。";
                ms = "Titik semak B1 Lif disahkan. Ikut koridor utama ke B2 Selekoh Pertama, kemudian belok kanan ke koridor atas menuju tandas. Imbas kod QR di pintu tandas.";
            } else if (Level4LocalRoutes.CEO_OFFICE.equals(room)) {
                zh = "从 B1 电梯沿 PA 走廊向左直走至 CEO 办公室门口。核对门牌并扫描二维码。";
                ms = "Dari Lif B1, ikut koridor PA ke kiri dan terus ke pintu Pejabat CEO. Semak papan tanda dan imbas kod QR.";
            } else {
                zh = "从 B1 电梯左转穿过大厅进入主走廊，再右转并直走至 B2 第一个转角。";
                ms = "Dari Lif B1, belok kiri melalui lobi ke koridor utama, kemudian belok kanan dan terus ke B2 Selekoh Pertama.";
            }
        } else if ("First".equals(zone)) {
            switch (room) {
                case Level4LocalRoutes.TOILET:
                    zh = "已确认 B2 第一个转角。沿上方走廊右转，前往红线标记的厕所，再从门口向左上方进入。核对厕所标识并扫描二维码。";
                    ms = "B2 Selekoh Pertama disahkan. Belok kanan di koridor atas menuju tandas yang ditandakan merah. Masuk melalui bukaan pintu di sebelah kiri atas, semak papan tanda dan imbas QR.";
                    break;
                case Level4LocalRoutes.IT_LECTURE:
                case Level4LocalRoutes.SE_LAB_2:
                    zh = "在 B2 右转沿上方走廊前往" + room(c,room) + "，到入口后向下走一小段至门口，再扫描教室二维码。";
                    ms = "Di B2, belok kanan mengikut koridor atas menuju " + room(c,room) + ". Turun sedikit ke pintu dan imbas kod QR bilik kuliah.";
                    break;
                case Level4LocalRoutes.IT_OFFICE:
                    zh = "在 B2 右转沿上方走廊前进，到 IT 办公室支路后左转至门口，扫描二维码。";
                    ms = "Di B2, belok kanan melalui koridor atas. Di simpang Pejabat IT, belok kiri ke pintu dan imbas kod QR.";
                    break;
                default:
                    zh = "在 B2 右转进入上方走廊，直走前往 B3 第二个转角。";
                    ms = "Di B2, belok kanan memasuki koridor atas dan teruskan perjalanan ke B3 Selekoh Kedua.";
            }
        } else if ("Turn".equals(zone)) {
            if (Level4LocalRoutes.OFFICE.equals(room)) {
                zh = "到 B3 后先左转进入办公室旁的短走廊，再右转至办公室门口，扫描二维码确认到达。";
                ms = "Di B3, belok kiri masuk ke laluan pendek bersebelahan Pejabat, kemudian belok kanan ke pintunya. Imbas QR untuk sahkan ketibaan.";
            } else if (Level4LocalRoutes.SE_LAB_1.equals(room)) {
                zh = "到 B3 后沿上方走廊继续向右至软件工程实验室 1 的红线标记门口。请在入口停止并扫描二维码。";
                ms = "Di B3, terus ke kanan melalui koridor atas ke pintu Makmal Kejuruteraan Perisian 1 yang ditanda merah. Berhenti di pintu dan imbas QR.";
            } else if (Level4LocalRoutes.ANDROID_LAB.equals(room) || Level4LocalRoutes.IT_LAB_2.equals(room)) {
                zh = "在 B3 右转沿右侧走廊向下，抵达" + room(c,room) + "后向右转至门口，核对门牌并扫描二维码。";
                ms = "Di B3, belok kanan menyusuri koridor sebelah kanan. Di " + room(c,room) + ", belok kanan ke pintu, semak papan tanda dan imbas QR.";
            } else {
                zh = "在 B3 右转沿右侧走廊向下，抵达" + room(c,room) + "后向左转至门口，核对门牌并扫描二维码。";
                ms = "Di B3, belok kanan menyusuri koridor sebelah kanan. Di " + room(c,room) + ", belok kiri ke pintu, semak papan tanda dan imbas QR.";
            }
        } else if ("Lab".equals(zone)) {
            zh = "已在 Android 实验室入口附近确认 B4 检查点。请核对实验室门牌，再扫描二维码确认到达。";
            ms = "B4 disahkan berhampiran pintu Makmal Android. Semak papan tanda makmal dan imbas QR untuk sahkan ketibaan.";
        }
        return tr(c, english, zh, ms);
    }
    static String level4ReverseStart(Context c, String requested) {
        String room = Level4LocalRoutes.canonicalName(requested);
        String en = Level4LocalRoutes.reverseStartInstruction(room);
        if (en == null) return "";
        String zh = "", ms = "";
        switch (room) {
            case Level4LocalRoutes.ANDROID_LAB:
                zh = "离开 Android 实验室，在地图上向右进入右侧走廊，再左转向上走至 B3 第二个转角。B4 用于确认实验室入口。";
                ms = "Keluar dari Makmal Android, bergerak ke kanan pada peta menuju koridor kanan, kemudian belok kiri dan menuju ke atas ke B3 Selekoh Kedua. B4 mengesahkan pintu makmal.";
                break;
            case Level4LocalRoutes.IT_LAB_2:
                zh = "离开信息技术实验室 2，在地图上向右进入右侧走廊，再左转向上前往 B3 第二个转角。";
                ms = "Keluar dari Makmal Teknologi Maklumat 2, bergerak ke kanan pada peta menuju koridor kanan, kemudian belok kiri dan ke atas menuju B3 Selekoh Kedua.";
                break;
            case Level4LocalRoutes.SE_LAB_1:
                zh = "从软件工程实验室 1 的上方走廊入口离开，沿走廊左转走到 B3 第二个转角。不要走入右侧向下的走廊。";
                ms = "Keluar dari Makmal Kejuruteraan Perisian 1 melalui pintu koridor atas. Belok kiri menuju B3 Selekoh Kedua. Jangan masuk ke koridor kanan yang menuju ke bawah.";
                break;
            case Level4LocalRoutes.IT_LAB_1:
                zh = "离开信息技术实验室 1，在地图上向左进入右侧走廊，再右转向上前往 B3 第二个转角。";
                ms = "Keluar dari Makmal Teknologi Maklumat 1, bergerak ke kiri pada peta menuju koridor kanan, kemudian belok kanan dan ke atas menuju B3 Selekoh Kedua.";
                break;
            case Level4LocalRoutes.IT_LECTURE_A301:
                zh = "离开 IT 讲课室（A301），在地图上向左进入右侧走廊，再右转向上前往 B3 第二个转角。";
                ms = "Keluar dari Bilik Kuliah IT (A301), bergerak ke kiri pada peta menuju koridor kanan, kemudian belok kanan dan ke atas menuju B3 Selekoh Kedua.";
                break;
            case Level4LocalRoutes.OFFICE:
                zh = "从办公室门口沿短走廊向左，接着左转向下至 B3 第二个转角。切勿斜穿墙壁。";
                ms = "Keluar dari Pejabat, pergi ke kiri melalui laluan pendek pintu, kemudian belok kiri ke bawah hingga B3 Selekoh Kedua. Jangan melintasi dinding secara menyerong.";
                break;
            case Level4LocalRoutes.IT_LECTURE:
                zh = "离开 IT 讲课室，沿入口向上至上方走廊，再左转前往 B2 第一个转角。";
                ms = "Keluar dari Bilik Kuliah IT, naik ke koridor atas kemudian belok kiri menuju B2 Selekoh Pertama.";
                break;
            case Level4LocalRoutes.SE_LAB_2:
                zh = "离开软件工程实验室 2，向上走到上方走廊，再左转前往 B2 第一个转角。";
                ms = "Keluar dari Makmal Kejuruteraan Perisian 2, naik ke koridor atas kemudian belok kiri menuju B2 Selekoh Pertama.";
                break;
            case Level4LocalRoutes.IT_OFFICE:
                zh = "离开 IT 办公室，向下走到上方走廊，再左转前往 B2 第一个转角。";
                ms = "Keluar dari Pejabat IT, turun ke koridor atas kemudian belok kiri menuju B2 Selekoh Pertama.";
                break;
            case Level4LocalRoutes.CEO_OFFICE:
                zh = "离开 CEO 办公室，沿笔直的 PA 走廊向右走到 B1 电梯。此短路线不经过 B2 或 B3。";
                ms = "Keluar dari Pejabat CEO, ke kanan melalui koridor PA yang lurus ke Lif B1. Laluan pendek ini tidak melalui B2 atau B3.";
                break;
            case Level4LocalRoutes.TOILET:
                zh = "离开厕所门口，向下进入上方走廊，再沿走廊向左前往 B2 第一个转角；然后向下沿主走廊走到 B1 电梯。起点尚未经过 BLE 确认。";
                ms = "Keluar dari pintu tandas, turun ke koridor atas dan berjalan ke kiri menuju B2 Selekoh Pertama. Belok ke bawah melalui koridor utama menuju Lif B1. Titik mula belum disahkan oleh BLE.";
                break;
        }
        return tr(c,en,zh,ms);
    }
    static String level4Reverse(Context c, String room, String zone) {
        String en = Level4LocalRoutes.reverseBleInstruction(room, zone);
        if (en == null) return "";
        switch (zone) {
            case "Lab": return tr(c,en,
                    "已确认 B4 Android 实验室入口。离开门口后，在地图上向右进入右侧走廊，再左转向上走到 B3。",
                    "Pintu Makmal Android B4 disahkan. Tinggalkan pintu, bergerak ke kanan pada peta menuju koridor kanan, kemudian belok kiri dan naik ke B3.");
            case "Turn": return tr(c,en,
                    "在 B3 第二个转角向左沿上方走廊前进，直走前往 B2 第一个转角。",
                    "Di B3 Selekoh Kedua, belok kiri melalui koridor atas dan terus menuju B2 Selekoh Pertama.");
            case "First": return tr(c,en,
                    "在 B2 第一个转角向左转入主走廊并向下走，到电梯大厅后左转前往 B1 电梯。",
                    "Di B2 Selekoh Pertama, belok kiri ke koridor utama menuju ke bawah. Di lobi lif, belok kiri ke Lif B1.");
            case "Lift": return tr(c,en,
                    "已到达 B1 电梯。请核对电梯标识。BLE 只能确认大致电梯区域；到达后请扫描电梯二维码。",
                    "Anda telah tiba di Lif B1. Semak papan tanda lif. BLE hanya mengesahkan zon lif secara anggaran; imbas QR lif selepas tiba.");
            default: return en;
        }
    }
    static String reverseTitle(Context c, String start) {
        return tr(c,"Leave " + start + " · route instruction (not BLE)",
                "从" + room(c,start) + "出发 · 路线指引（尚未经过 BLE 确认）",
                "Keluar dari " + room(c,start) + " · panduan laluan (belum disahkan BLE)");
    }
    static String crossTitle(Context c, String startLevel) {
        return tr(c,"STEP 1 OF 2 · " + startLevel,
                "第 1 / 2 步 · " + room(c,startLevel),
                "LANGKAH 1 DARIPADA 2 · " + room(c,startLevel));
    }
    static String crossRoute(Context c, String start, String endLevel, String end) {
        return room(c,start) + " → " + room(c,"Lift") + " → " + room(c,endLevel) + " → " + room(c,end);
    }
    static String crossChecking(Context c, String start, String startLevel) {
        return tr(c,"Checking Firebase for " + start + " → Lift on " + startLevel + "…\nA route will only appear if its coordinates exist.",
                "正在检查" + room(c,startLevel) + "从" + room(c,start) + "到电梯的 Firebase 路线……\n只有已保存有效坐标的路线才会显示。",
                "Menyemak laluan Firebase dari " + room(c,start) + " ke lif di " + room(c,startLevel) + "…\nLaluan hanya dipaparkan jika koordinatnya tersedia.");
    }
    static String crossLoaded(Context c, String start, String lift, String destinationLevel) {
        return tr(c, "FIREBASE route loaded: " + start + " → " + lift + "\nBlue point = selected starting point, NOT real-time positioning. After taking the lift, confirm arrival at " + destinationLevel + ".",
                "已加载 Firebase 路线：" + room(c,start) + " → " + room(c,lift) + "\n蓝点表示所选起点，不是实时位置。乘电梯后请确认已到达" + room(c,destinationLevel) + "。",
                "Laluan Firebase dimuatkan: " + room(c,start) + " → " + room(c,lift) + "\nTitik biru ialah tempat mula yang dipilih, bukan kedudukan masa nyata. Sahkan ketibaan di " + room(c,destinationLevel) + " selepas menaiki lif.");
    }
    static String crossMissing(Context c, String start, String lift) {
        return tr(c,"No verified Firebase route from " + start + " to " + lift + ".\nMap preview only — do not rely on a drawn path. After finding the lift, you can continue to the destination floor.",
                "没有从" + room(c,start) + "到" + room(c,lift) + "的已验证 Firebase 路线。\n目前仅可预览地图，请勿依赖未验证的路线；找到电梯后才能前往目的楼层。",
                "Tiada laluan Firebase yang disahkan dari " + room(c,start) + " ke " + room(c,lift) + ".\nIni hanya pratonton peta. Jangan bergantung pada laluan yang belum disahkan; pergi ke lif sebelum meneruskan ke aras destinasi.");
    }
    static String crossConfirm(Context c, String targetLevel, boolean pathAvailable) {
        return tr(c, pathAvailable
                    ? "Confirm that you have taken the lift and reached " + targetLevel + ". Continue navigation from that floor's lift?"
                    : "The route to the starting-floor lift has NOT been configured in Firebase. Only continue if you have independently reached " + targetLevel + ". Continue navigation from that floor's lift?",
                (pathAvailable ? "请确认你已经乘坐电梯并抵达" : "起点楼层到电梯的路线尚未在 Firebase 配置。请先自行确认你已经抵达")
                        + room(c,targetLevel) + "。是否从该楼层电梯继续导航？",
                (pathAvailable ? "Sahkan bahawa anda telah menaiki lif dan tiba di "
                         : "Laluan ke lif di aras mula belum dikonfigurasi dalam Firebase. Teruskan hanya jika anda sudah tiba sendiri di ")
                        + room(c,targetLevel) + ". Teruskan navigasi dari lif aras itu?");
    }
    static String qrWrong(Context c, String scanned, String expected) {
        return tr(c,"Wrong QR / floor. Scanned: " + scanned + ". Please scan the QR at " + expected + ".",
                "二维码或楼层不正确。扫描结果：" + scanned + "。请到" + room(c,expected) + "门口扫描正确的二维码。",
                "Kod QR atau aras tidak betul. Kod diimbas: " + scanned + ". Sila imbas QR di " + room(c,expected) + ".");
    }
    static String l4QrVerified(Context c, String room) {
        return tr(c, "✓ " + room + " QR verified • Destination reached",
                "✓ " + room(c,room) + " 二维码验证成功 · 已到达目的地",
                "✓ QR " + room(c,room) + " disahkan · Destinasi dicapai");
    }
}
