package com.example.smartcampusnavigation;

import android.content.Context;
import java.util.HashMap;
import java.util.Map;

/** Exact help-page translations: avoid fragment-by-fragment mixed-language output. */
public final class HelpI18n {
    private static final Map<String, String[]> TRANSLATIONS = new HashMap<>();
    private HelpI18n() { }
    private static void add(String en, String zh, String ms) { TRANSLATIONS.put(en, new String[]{zh, ms}); }
    static {
        add("New here? We'll guide you step by step.", "第一次使用？我们会一步一步教你。", "Pengguna baharu? Kami akan membimbing anda langkah demi langkah.");
        add("Learn indoor navigation, solve common issues, or send a bug report.", "了解室内导航、解决常见问题，或提交错误报告。", "Pelajari navigasi dalaman, selesaikan masalah lazim atau laporkan pepijat.");
        add("▶  START STEP-BY-STEP GUIDE", "▶  开始分步指南", "▶  MULAKAN PANDUAN LANGKAH DEMI LANGKAH");
        add("A short interactive walkthrough for first-time users", "适合初次使用者的互动操作指南", "Panduan interaktif ringkas untuk pengguna kali pertama");
        add("USER GUIDE", "用户指南", "PANDUAN PENGGUNA");
        add("Sign in or explore", "登录或浏览", "Log masuk atau terokai");
        add("Sign in for personal features. Guests can browse available campus information and maps.", "登录后可使用个人功能；访客可以浏览开放的校园资讯和地图。", "Log masuk untuk ciri peribadi. Tetamu boleh melihat maklumat dan peta kampus yang tersedia.");
        add("Choose your route", "选择导航路线", "Pilih laluan anda");
        add("Tap Start Navigation, then choose the campus, floor, starting point and destination. On Level 3/4, routes run between Lift and the selected room.", "点击“开始导航”，选择校区、楼层、起点及目的地。3 楼与 4 楼支持电梯与指定课室之间的路线。2 楼路线需要先进行地图校准。", "Tekan Mula Navigasi, kemudian pilih kampus, aras, tempat mula dan destinasi. Di Aras 3/4, laluan menghubungkan lif dan bilik yang dipilih. Laluan Aras 2 perlu ditentukur dahulu.");
        add("Follow the floor map", "按照楼层地图前进", "Ikut peta aras");
        add("Follow the RED route. The BLUE marker shows the selected starting point or last confirmed BLE checkpoint, not an exact live GPS location.", "沿地图上的红色路线前进。蓝点表示所选起点或最后确认的 BLE 检查点，不代表精确实时 GPS 位置。", "Ikut laluan MERAH pada peta. Penanda BIRU menunjukkan tempat mula atau titik semak BLE terakhir yang disahkan, bukan lokasi GPS langsung yang tepat.");
        add("Use BLE and Camera", "使用 BLE 与相机", "Gunakan BLE dan kamera");
        add("Keep Bluetooth and Location on. BLE checkpoints may update your direction. Tap Hide camera to expand the map, or use + / − / Reset to zoom.", "保持蓝牙和定位功能开启。通过 BLE 检查点时，导航指引可能更新。点击“隐藏相机”可放大地图，也可以使用 +、− 或“重置”缩放。", "Pastikan Bluetooth dan Lokasi dihidupkan. Titik semak BLE boleh mengemas kini panduan. Ketik Sembunyikan kamera untuk membesarkan peta atau gunakan +, − dan Tetapkan semula untuk zum.");
        add("Scan QR to finish", "扫描 QR 确认到达", "Imbas QR untuk selesai");
        add("At the destination, tap Scan QR to Confirm and scan the correct classroom or Lift QR for your floor. The code must match your chosen destination.", "到达目的地后点击“扫描二维码确认”，扫描当前楼层对应课室或电梯的二维码。二维码必须与所选目的地一致。", "Setibanya di destinasi, tekan Imbas QR untuk Sahkan dan imbas QR bilik atau lif yang betul pada aras tersebut. Kod mesti sepadan dengan destinasi pilihan.");
        add("Check updates and profile", "查看公告与个人资料", "Semak pengumuman dan profil");
        add("Open Home → All Services → Announcements for campus updates. Complete missing profile information when the red ! appears on your avatar.", "前往“主页 → 所有服务 → 公告”查看校园资讯。如果头像显示红色感叹号，请补齐个人资料。", "Buka Laman Utama → Semua Perkhidmatan → Pengumuman untuk berita kampus. Lengkapkan profil jika tanda seru merah muncul pada avatar anda.");
        add("FREQUENTLY ASKED QUESTIONS", "常见问题", "SOALAN LAZIM");
        add("Why is the blue marker not moving?", "为什么蓝点没有移动？", "Mengapa penanda biru tidak bergerak?");
        add("The system uses BLE checkpoints indoors, not continuous room-level GPS. Check Bluetooth and Location permissions and move closer to the next beacon.", "系统使用室内 BLE 检查点，不提供连续的课室级 GPS 定位。请检查蓝牙与定位权限，并靠近下一个信标。", "Sistem menggunakan titik semak BLE di dalam bangunan, bukan GPS berterusan hingga aras bilik. Semak kebenaran Bluetooth dan Lokasi lalu bergerak lebih dekat ke beacon seterusnya.");
        add("Why can't my phone detect a beacon?", "为什么手机检测不到信标？", "Mengapa telefon saya tidak dapat mengesan beacon?");
        add("Turn on Bluetooth and Location, grant Nearby Devices permission, and move near the beacon. Some routes or areas may not have a beacon installed.", "开启蓝牙和定位，并允许“附近设备”权限，然后靠近信标。部分路线或区域可能尚未安装信标。", "Hidupkan Bluetooth dan Lokasi, benarkan Peranti Berdekatan dan dekati beacon. Sesetengah kawasan mungkin belum mempunyai beacon.");
        add("Why does the Camera arrow point the wrong way?", "为什么相机箭头方向不正确？", "Mengapa anak panah kamera menunjukkan arah salah?");
        add("Indoor magnetic interference and floor-map calibration can affect direction. Use the red map route as the primary guide and report repeated arrow errors.", "室内磁场干扰或地图校准误差可能影响方向。请以地图红色路线为主；若箭头持续错误，请提交反馈。", "Gangguan magnetik dalaman dan penentukuran peta boleh menjejaskan arah. Utamakan laluan merah pada peta dan laporkan kesilapan berulang.");
        add("Why is my QR code rejected?", "为什么二维码验证失败？", "Mengapa kod QR saya ditolak?");
        add("Check that you scanned the QR on the correct floor and at the destination you selected. A classroom QR cannot replace a Lift QR.", "请确认所扫描的二维码属于正确楼层和所选目的地。课室二维码不能代替电梯二维码。", "Pastikan anda mengimbas QR pada aras dan destinasi yang betul. QR bilik tidak boleh menggantikan QR lif.");
        add("Can I navigate from one classroom to another?", "可以从一间课室导航到另一间吗？", "Bolehkah saya menavigasi dari satu bilik ke bilik lain?");
        add("On the supported Level 3 and Level 4 routes, navigate from a room to Lift first, then choose Lift to the next room. Direct room-to-room routes have not been verified.", "在已支持的 3 楼和 4 楼路线中，请先从课室导航到电梯，再选择电梯前往另一间课室。尚未验证直接的课室到课室路线。", "Di Aras 3 dan 4, navigasi dari bilik ke lif dahulu, kemudian pilih lif ke bilik seterusnya. Laluan terus antara bilik belum disahkan.");
        add("Why didn't I receive a phone notification?", "为什么没有收到手机通知？", "Mengapa saya tidak menerima pemberitahuan?");
        add("Open Home → All Services → Announcements to read published campus news. Phone push notifications also require Android permission, internet and an active FCM backend.", "请前往“主页 → 所有服务 → 公告”阅读已发布内容。手机推送通知还需要 Android 通知权限、网络连接和正常运行的 FCM 后端。", "Buka Laman Utama → Semua Perkhidmatan → Pengumuman untuk membaca berita kampus. Pemberitahuan juga memerlukan kebenaran Android, internet dan backend FCM yang aktif.");
        add("How do I reset my password?", "如何重置密码？", "Bagaimanakah saya menetapkan semula kata laluan?");
        add("On the sign-in page, tap Forgot Password. If already signed in, open Profile and choose Reset password.", "在登录页点击“忘记密码”。如果已经登录，请打开“个人资料”并选择“重置密码”。", "Pada halaman log masuk, tekan Lupa Kata Laluan. Jika sudah log masuk, buka Profil dan pilih Tetapkan semula kata laluan.");
        add("NEED MORE HELP?", "需要更多帮助？", "PERLUKAN BANTUAN LANJUT?");
        add("🐞  REPORT A BUG", "🐞  报告问题", "🐞  LAPORKAN PEPIJAT");
        add("Describe the problem and send it securely to the project team", "描述遇到的问题，并安全地提交给项目团队。", "Terangkan masalah dan hantar laporan kepada pasukan projek dengan selamat.");
        add("Please do not include passwords or private emergency-contact details in a bug report. This app is not an emergency response service.", "提交问题报告时，请勿填写密码或私人紧急联系人资料。本应用不是紧急救援服务。", "Jangan sertakan kata laluan atau butiran peribadi kenalan kecemasan dalam laporan. Aplikasi ini bukan perkhidmatan kecemasan.");
        add("Welcome", "欢迎", "Selamat datang");
        add("Choose a route", "选择路线", "Pilih laluan");
        add("Read the map", "看懂地图", "Baca peta");
        add("Use BLE checkpoints", "使用 BLE 检查点", "Gunakan titik semak BLE");
        add("Use Camera and zoom", "使用相机和缩放", "Gunakan kamera dan zum");
        add("Confirm with QR", "通过二维码确认", "Sahkan dengan QR");
        add("Stay updated", "获取最新公告", "Ikuti perkembangan");
        add("Welcome to Smart Campus Navigation! Sign in for personal features, or explore available maps as a guest.", "欢迎使用智能校园导航！登录即可使用个人功能，也可以访客身份浏览开放地图。", "Selamat datang ke Navigasi Kampus Pintar! Log masuk untuk fungsi peribadi atau terokai peta sebagai tetamu.");
        add("Tap START NAVIGATION. Choose Stampin campus and your floor. Select Lift as the starting point to go to a classroom, or choose a room to return to Lift.", "点击“开始导航”，选择 Stampin 校区和楼层。要前往课室，请选电梯作为起点；要返回电梯，请选课室作为起点。", "Tekan MULA NAVIGASI. Pilih kampus Stampin dan aras. Pilih Lif sebagai tempat mula ke bilik atau pilih bilik untuk kembali ke Lif.");
        add("Follow the RED route on your floor map. The BLUE marker means your chosen start or last BLE checkpoint, not continuous real-time positioning.", "沿楼层地图上的红线前进。蓝点代表所选起点或最后的 BLE 检查点，并非连续实时定位。", "Ikut laluan MERAH pada peta. Penanda BIRU menunjukkan tempat mula atau titik semak BLE terakhir, bukan penjejakan masa nyata berterusan.");
        add("Keep Bluetooth and Location enabled and allow Nearby Devices access. As you reach a beacon, read the updated purple direction card.", "开启蓝牙、定位并允许附近设备权限。经过信标时，请查看更新后的紫色导航指示框。", "Hidupkan Bluetooth dan Lokasi serta benarkan Peranti Berdekatan. Baca kad panduan ungu yang dikemas kini apabila tiba di beacon.");
        add("You may show the camera view for approximate turn guidance. Hide camera for a larger map. Use +, − and Reset to control zoom.", "可以使用相机参考转向方向；隐藏相机能显示更大地图。使用 +、− 和“重置”进行缩放。", "Paparkan kamera untuk panduan arah anggaran. Sembunyikan kamera untuk peta lebih besar. Gunakan +, − dan Tetapkan semula untuk zum.");
        add("At your selected destination, scan the correct room or Lift QR code. Confirm with the code for the SAME floor.", "到达目的地后扫描正确的课室或电梯二维码。请确认二维码属于同一楼层。", "Di destinasi pilihan anda, imbas QR bilik atau lif yang betul pada ARAS YANG SAMA.");
        add("Find campus announcements under Home → All Services → Announcements. Update your Profile when it has a red exclamation mark. Use Report a Bug here if anything is wrong.", "在“主页 → 所有服务 → 公告”查看最新资讯。个人资料出现红色感叹号时请补齐信息；如果遇到问题，请在此报告。", "Lihat pengumuman di Laman Utama → Semua Perkhidmatan → Pengumuman. Lengkapkan Profil apabila tanda seru merah muncul. Gunakan Lapor Pepijat jika ada masalah.");
    }
    public static String t(Context c, String text) {
        if (text == null || AppLanguage.EN.equals(AppLanguage.get(c))) return text;
        String[] translated = TRANSLATIONS.get(text);
        if (translated != null) return translated[AppLanguage.ZH.equals(AppLanguage.get(c)) ? 0 : 1];
        // Respect prefixes for numbered guide cards and expandable FAQ titles.
        if (text.length() > 4 && (text.startsWith("＋  ") || text.startsWith("−  ")))
            return text.substring(0, 3) + t(c, text.substring(3));
        if (text.length() > 4 && Character.isDigit(text.charAt(0))
                && Character.isDigit(text.charAt(1)) && text.startsWith("  ", 2))
            return text.substring(0, 4) + t(c, text.substring(4));
        return AppLanguage.t(c, text);
    }
    public static String stepTitle(Context c, int step, int total, String heading) {
        String label = t(c, heading);
        if (AppLanguage.ZH.equals(AppLanguage.get(c)))
            return "第 " + step + " / " + total + " 步 · " + label;
        if (AppLanguage.MS.equals(AppLanguage.get(c)))
            return "Langkah " + step + " daripada " + total + " · " + label;
        return "Step " + step + " of " + total + " · " + label;
    }
}
