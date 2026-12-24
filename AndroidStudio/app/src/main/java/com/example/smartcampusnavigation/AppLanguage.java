package com.example.smartcampusnavigation;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * User-selectable EN / Simplified Chinese / Bahasa Melayu translations.
 * Uses presentation-only strings; never changes Firestore fields, QR payloads,
 * route IDs, MAC addresses, navigation intent extras or stored user data.
 * This ZIP contains only Java; locale-specific res/values folders can be added
 * later when the original Android XML files are provided.
 */
public final class AppLanguage {
    public static final String EN = "en";
    public static final String ZH = "zh";
    public static final String MS = "ms";
    private static final String PREF = "scns_ui_language_v1";
    private static final String KEY = "selected_language";
    private static final String[] CODES = {EN, ZH, MS};
    private static final String[] LABELS = {"English", "简体中文", "Bahasa Melayu"};
    private static final Map<String, String[]> TEXT = new HashMap<>();
    private static final List<String> PHRASES = new ArrayList<>();

    private AppLanguage() { }
    private static void put(String en, String zh, String ms) {
        TEXT.put(en, new String[]{zh, ms});
        PHRASES.add(en);
    }
    static {
        put("English", "英语", "Bahasa Inggeris");
        put("简体中文", "简体中文", "Cina Ringkas");
        put("Bahasa Melayu", "马来语", "Bahasa Melayu");
        put("Language", "语言", "Bahasa");
        put("App Language", "应用语言", "Bahasa Aplikasi");
        put("Choose Language", "选择语言", "Pilih Bahasa");
        put("Language changed", "语言已切换", "Bahasa telah ditukar");
        put("Sign in", "登录", "Log masuk");
        put("SIGN IN", "登录", "LOG MASUK");
        put("Signing in...", "正在登录...", "Sedang log masuk...");
        put("Log in", "登录", "Log masuk");
        put("Login", "登录", "Log masuk");
        put("Log out?", "确认退出登录？", "Log keluar?");
        put("LOG OUT", "退出登录", "LOG KELUAR");
        put("LOG IN", "登录", "LOG MASUK");
        put("Register", "注册", "Daftar");
        put("Create account", "创建账户", "Cipta akaun");
        put("Save profile / retry", "保存资料 / 重试", "Simpan profil / cuba lagi");
        put("Please wait...", "请稍候...", "Sila tunggu...");
        put("Guest mode", "访客模式", "Mod tetamu");
        put("Explore Campus", "探索校园", "Terokai Kampus");
        put("Explore as Guest", "以访客身份浏览", "Terokai sebagai Tetamu");
        put("Forgot password?", "忘记密码？", "Lupa kata laluan?");
        put("Forgot Password", "忘记密码", "Lupa Kata Laluan");
        put("Reset password", "重置密码", "Tetapkan semula kata laluan");
        put("Send Reset Link", "发送重置链接", "Hantar Pautan Tetap Semula");
        put("Sending...", "正在发送...", "Sedang menghantar...");
        put("Back to Login", "返回登录", "Kembali ke Log Masuk");
        put("Email", "电子邮箱", "E-mel");
        put("Email Address", "电子邮箱地址", "Alamat E-mel");
        put("Password", "密码", "Kata Laluan");
        put("Full name", "姓名", "Nama penuh");
        put("Student ID (optional)", "学生证号码（可选）", "ID Pelajar (pilihan)");
        put("Student ID", "学生证号码", "ID Pelajar");
        put("Welcome,", "欢迎，", "Selamat datang,");
        put("Welcome", "欢迎", "Selamat datang");
        put("Home", "主页", "Laman Utama");
        put("HOME", "主页", "LAMAN UTAMA");
        put("My Profile", "我的个人资料", "Profil Saya");
        put("Profile", "个人资料", "Profil");
        put("PROFILE", "个人资料", "PROFIL");
        put("Edit Profile", "编辑个人资料", "Edit Profil");
        put("✓ Profile complete", "✓ 个人资料完整", "✓ Profil lengkap");
        put("Profile incomplete", "个人资料未完成", "Profil belum lengkap");
        put("Profile information not yet verified", "个人资料尚未验证", "Maklumat profil belum disahkan");
        put("required fields remaining", "项必填资料尚未填写", "medan wajib belum diisi");
        put("ACCOUNT SETTINGS", "账户设置", "TETAPAN AKAUN");
        put("UNIVERSITY", "大学", "UNIVERSITI");
        put("Name, student ID, birthday, address and emergency contact", "姓名、学号、生日、地址及紧急联系人", "Nama, ID pelajar, tarikh lahir, alamat dan kenalan kecemasan");
        put("Send a reset link to your account email", "发送密码重置链接至账户邮箱", "Hantar pautan tetapan semula ke e-mel akaun");
        put("Help & Support", "帮助与支持", "Bantuan & Sokongan");
        put("User guide, FAQ and Report a Bug", "用户指南、常见问题及错误反馈", "Panduan pengguna, FAQ dan lapor pepijat");
        put("Location Tracking", "位置记录", "Penjejakan Lokasi");
        put("Automatic BLE tracking enabled · view history", "自动 BLE 记录已启用 · 查看历史", "Penjejakan BLE automatik aktif · lihat sejarah");
        put("Tracking off · enable it or view history", "追踪已关闭 · 启用或查看历史", "Penjejakan dimatikan · aktifkan atau lihat sejarah");
        put("BLE Location History", "BLE 位置历史", "Sejarah Lokasi BLE");
        put("My Detection History", "我的检测历史", "Sejarah Pengesanan Saya");
        put("Detected:", "检测时间：", "Dikesan:");
        put("Last detected", "最后检测", "Pengesanan terakhir");
        put("Last known location", "最后已知位置", "Lokasi terakhir diketahui");
        put("DELETE MY SAVED HISTORY", "删除我的历史记录", "PADAM SEJARAH SAYA");
        put("Delete saved BLE history?", "删除已保存的 BLE 历史？", "Padam sejarah BLE yang disimpan?");
        put("Saved history deleted", "历史记录已删除", "Sejarah tersimpan telah dipadam");
        put("Refresh", "刷新", "Muat semula");
        put("↻ Refresh", "↻ 刷新", "↻ Muat semula");
        put("Close", "关闭", "Tutup");
        put("CLOSE", "关闭", "TUTUP");
        put("Cancel", "取消", "Batal");
        put("CANCEL", "取消", "BATAL");
        put("Back", "返回", "Kembali");
        put("‹ Back", "‹ 返回", "‹ Kembali");
        put("NEXT", "下一步", "SETERUSNYA");
        put("PREVIOUS", "上一步", "SEBELUMNYA");
        put("GO TO SIGN IN", "前往登录", "PERGI KE LOG MASUK");
        put("DONE", "完成", "SELESAI");
        put("OK", "确定", "OK");
        put("Yes", "是", "Ya");
        put("Not yet", "还没有", "Belum lagi");
        put("Save", "保存", "Simpan");
        put("SAVE", "保存", "SIMPAN");
        put("SAVE PROFILE", "保存个人资料", "SIMPAN PROFIL");
        put("SAVING...", "正在保存...", "SEDANG MENYIMPAN...");
        put("Save classroom", "收藏教室", "Simpan bilik kuliah");
        put("♡ Save classroom", "♡ 收藏教室", "♡ Simpan bilik kuliah");
        put("✓ Saved in Favourites", "✓ 已收藏", "✓ Disimpan dalam Kegemaran");
        put("Saving…", "正在保存…", "Sedang menyimpan…");
        put("Remove", "移除", "Buang");
        put("REMOVE", "移除", "BUANG");
        put("Search", "搜索", "Cari");
        put("Search classrooms", "搜索教室", "Cari bilik kuliah");
        put("No classrooms match your search.", "没有符合搜索条件的教室。", "Tiada bilik kuliah sepadan dengan carian anda.");
        put("Facilities", "设施", "Kemudahan");
        put("FACILITIES", "设施", "KEMUDAHAN");
        put("Campus Facilities", "校园设施", "Kemudahan Kampus");
        put("Favourites", "收藏", "Kegemaran");
        put("FAVOURITES", "收藏", "KEGEMARAN");
        put("My Favourites", "我的收藏", "Kegemaran Saya");
        put("Announcements", "公告", "Pengumuman");
        put("ANNOUNCEMENTS", "公告", "PENGUMUMAN");
        put("Campus Announcements", "校园公告", "Pengumuman Kampus");
        put("Updates from TAHOTECH • Smart Campus Navigation", "TAHOTECH · 智能校园导航最新资讯", "Kemas kini TAHOTECH · Navigasi Kampus Pintar");
        put("No announcements have been published yet.", "目前还没有已发布的校园公告。", "Belum ada pengumuman kampus diterbitkan.");
        put("All Services", "所有服务", "Semua Perkhidmatan");
        put("View Campus Map", "查看校园地图", "Lihat Peta Kampus");
        put("Campus Map", "校园地图", "Peta Kampus");
        put("View floor map", "查看楼层地图", "Lihat peta aras");
        put("Campus Navigation", "校园导航", "Navigasi Kampus");
        put("Navigation", "导航", "Navigasi");
        put("NAVIGATION", "导航", "NAVIGASI");
        put("START NAVIGATION", "开始导航", "MULA NAVIGASI");
        put("Start Navigation", "开始导航", "Mula Navigasi");
        put("End Navigation", "结束导航", "Tamat Navigasi");
        put("END NAVIGATION", "结束导航", "TAMAT NAVIGASI");
        put("Navigation complete", "导航已完成", "Navigasi selesai");
        put("Destination reached", "已到达目的地", "Destinasi telah dicapai");
        put("Recent Route", "最近路线", "Laluan Terkini");
        put("RECENT ROUTE", "最近路线", "LALUAN TERKINI");
        put("Where do you want to go?", "你想去哪里？", "Ke mana anda mahu pergi?");
        put("Current Location", "当前位置", "Lokasi Semasa");
        put("Not detected", "尚未检测到", "Belum dikesan");
        put("📍 Current Location: Not detected", "📍 当前位置：尚未检测到", "📍 Lokasi Semasa: Belum dikesan");
        put("Select Location", "选择校区", "Pilih Lokasi");
        put("Select Level", "选择楼层", "Pilih Aras");
        put("Select Starting Point", "选择起点", "Pilih Tempat Mula");
        put("Select Destination", "选择目的地", "Pilih Destinasi");
        put("Starting Point", "起点", "Tempat Mula");
        put("Destination", "目的地", "Destinasi");
        put("Starting near", "起点附近", "Bermula berhampiran");
        put("Level 1", "1 楼", "Aras 1");
        put("Level 2", "2 楼", "Aras 2");
        put("Level 3", "3 楼", "Aras 3");
        put("Level 4", "4 楼", "Aras 4");
        put("Level 6", "6 楼", "Aras 6");
        put("Level", "楼层", "Aras");
        put("Floor", "楼层", "Aras");
        put("Ground Floor", "底楼", "Aras Bawah");
        put("First Floor", "一楼", "Aras Satu");
        put("Lift", "电梯", "Lif");
        put("Lift (Level 4)", "电梯（4 楼）", "Lif (Aras 4)");
        put("Staircase", "楼梯", "Tangga");
        put("Stairs", "楼梯", "Tangga");
        put("Upper Staircase", "上层楼梯", "Tangga Atas");
        put("Middle Staircase", "中间楼梯", "Tangga Tengah");
        put("First Turn", "第一个转角", "Selekoh Pertama");
        put("Second Turn", "第二个转角", "Selekoh Kedua");
        put("Corridor", "走廊", "Koridor");
        put("Main Corridor", "主走廊", "Koridor Utama");
        put("Toilet", "厕所", "Tandas");
        put("Male Toilet", "男厕", "Tandas Lelaki");
        put("Female Toilet", "女厕", "Tandas Perempuan");
        put("Office", "办公室", "Pejabat");
        put("Classroom", "教室", "Bilik Kuliah");
        put("Classrooms", "教室", "Bilik Kuliah");
        put("Information Technology Lab", "信息技术实验室", "Makmal Teknologi Maklumat");
        put("Android Lab", "Android 实验室", "Makmal Android");
        put("Software Engineering Lab", "软件工程实验室", "Makmal Kejuruteraan Perisian");
        put("Computer Lab", "电脑实验室", "Makmal Komputer");
        put("Server Room", "服务器室", "Bilik Pelayan");
        put("Foyer", "大厅", "Ruang Legar");
        put("Scan QR", "扫描二维码", "Imbas QR");
        put("SCAN QR", "扫描二维码", "IMBAS QR");
        put("SCAN DESTINATION QR TO CONFIRM", "扫描目的地二维码确认", "IMBAS QR DESTINASI UNTUK SAHKAN");
        put("SCAN CLASSROOM QR TO CONFIRM", "扫描教室二维码确认", "IMBAS QR BILIK KULIAH UNTUK SAHKAN");
        put("SCAN TOILET QR TO CONFIRM", "扫描厕所二维码确认", "IMBAS QR TANDAS UNTUK SAHKAN");
        put("QR VERIFIED", "二维码已验证", "QR DISAHKAN");
        put("QR VERIFIED · FINISH NAVIGATION", "二维码已验证 · 完成导航", "QR DISAHKAN · TAMAT NAVIGASI");
        put("OPENING QR SCANNER...", "正在打开二维码扫描器...", "MEMBUKA PENGIMBAS QR...");
        put("Confirm Arrival", "确认到达", "Sahkan Ketibaan");
        put("Confirm and Continue", "确认并继续", "Sahkan dan Teruskan");
        put("I'M AT LIFT", "我已到达电梯", "SAYA DI LIF");
        put("I'M ON LEVEL", "我在楼层", "SAYA DI ARAS");
        put("I'M AT LEVEL", "我已到达楼层", "SAYA DI ARAS");
        put("SHOW CAMERA", "显示相机", "TUNJUK KAMERA");
        put("HIDE CAMERA", "隐藏相机", "SEMBUNYI KAMERA");
        put("Show camera", "显示相机", "Tunjuk kamera");
        put("Hide camera", "隐藏相机", "Sembunyi kamera");
        put("Camera unavailable", "相机不可用", "Kamera tidak tersedia");
        put("Camera permission denied", "相机权限被拒绝", "Kebenaran kamera ditolak");
        put("Map remains available", "地图仍可使用", "Peta masih tersedia");
        put("Map still works", "地图仍可使用", "Peta masih boleh digunakan");
        put("Camera permission required", "需要相机权限", "Kebenaran kamera diperlukan");
        put("Follow the red route.", "沿红色路线前进。", "Ikut laluan merah.");
        put("Follow the red route", "沿红色路线前进", "Ikut laluan merah");
        put("Follow the route", "沿路线前进", "Ikut laluan");
        put("Confirm", "确认", "Sahkan");
        put("CONFIRM", "确认", "SAHKAN");
        put("Continue", "继续", "Teruskan");
        put("Continue navigation", "继续导航", "Teruskan navigasi");
        put("BLE checkpoint", "BLE 检查点", "Titik semak BLE");
        put("BLE CHECKPOINT ONLY", "仅使用 BLE 检查点", "TITIK SEMAK BLE SAHAJA");
        put("BLE checkpoint not confirmed", "BLE 检查点尚未确认", "Titik semak BLE belum disahkan");
        put("BLE checkpoint confirmed", "BLE 检查点已确认", "Titik semak BLE disahkan");
        put("BLE scanner", "BLE 扫描器", "Pengimbas BLE");
        put("BLE scan", "BLE 扫描", "Imbasan BLE");
        put("Automatic BLE scan in progress...", "正在自动扫描 BLE...", "Imbasan BLE automatik sedang berjalan...");
        put("Automatic BLE check", "自动 BLE 检查", "Semakan BLE automatik");
        put("BLE signal", "BLE 信号", "Isyarat BLE");
        put("Beacon", "信标", "Beacon");
        put("beacon detected", "检测到信标", "beacon dikesan");
        put("Waiting for BLE checkpoint", "等待 BLE 检查点", "Menunggu titik semak BLE");
        put("waiting for BLE checkpoint", "等待 BLE 检查点", "menunggu titik semak BLE");
        put("B1 Lift BLE checkpoint confirmed", "B1 电梯 BLE 检查点已确认", "Titik semak BLE B1 Lif disahkan");
        put("B2 First Turn BLE checkpoint confirmed", "B2 第一转角 BLE 检查点已确认", "Titik semak BLE B2 Selekoh Pertama disahkan");
        put("B3 Second Turn BLE checkpoint confirmed", "B3 第二转角 BLE 检查点已确认", "Titik semak BLE B3 Selekoh Kedua disahkan");
        put("Android Lab BLE checkpoint confirmed (approximate)", "Android 实验室 BLE 检查点已确认（近似）", "Titik semak BLE Makmal Android disahkan (anggaran)");
        put("Signal too weak", "信号太弱", "Isyarat terlalu lemah");
        put("Bluetooth off", "蓝牙已关闭", "Bluetooth dimatikan");
        put("Bluetooth", "蓝牙", "Bluetooth");
        put("Location permission", "定位权限", "Kebenaran lokasi");
        put("precise Location", "精确定位", "Lokasi tepat");
        put("Nearby Devices", "附近设备", "Peranti Berdekatan");
        put("Permission required", "需要权限", "Kebenaran diperlukan");
        put("Permission denied", "权限被拒绝", "Kebenaran ditolak");
        put("Unable to load", "无法加载", "Gagal memuatkan");
        put("Please sign in first.", "请先登录。", "Sila log masuk dahulu.");
        put("Sign in to edit your profile.", "请先登录以编辑个人资料。", "Sila log masuk untuk mengedit profil anda.");
        put("Loading your profile...", "正在加载个人资料...", "Sedang memuatkan profil anda...");
        put("Unable to load profile. Check your connection.", "无法加载个人资料，请检查网络。", "Gagal memuatkan profil. Semak sambungan anda.");
        put("Please enter your email address", "请输入电子邮箱地址", "Sila masukkan alamat e-mel anda");
        put("Please enter a valid email address", "请输入有效的电子邮箱地址", "Sila masukkan alamat e-mel yang sah");
        put("Unable to send reset email. Please try again.", "无法发送重置邮件，请重试。", "Gagal menghantar e-mel tetapan semula. Sila cuba lagi.");
        put("Password reset request completed", "密码重置请求已提交", "Permintaan tetapan semula kata laluan selesai");
        put("Account created. Complete your details in Profile.", "账户创建成功，请在个人资料中补充信息。", "Akaun berjaya dicipta. Lengkapkan butiran dalam Profil.");
        put("Registration failed", "注册失败", "Pendaftaran gagal");
        put("Account session expired. Please sign in again.", "账户会话已过期，请重新登录。", "Sesi akaun tamat tempoh. Sila log masuk semula.");
        put("Profile not saved", "个人资料未保存", "Profil belum disimpan");
        put("Return to sign in", "返回登录", "Kembali ke log masuk");
        put("Keep editing", "继续编辑", "Teruskan mengedit");
        put("User guide", "用户指南", "Panduan pengguna");
        put("FAQ", "常见问题", "Soalan Lazim");
        put("Report a Bug", "报告错误", "Laporkan Pepijat");
        put("Report Bug", "报告错误", "Laporkan Pepijat");
        put("Bug report submitted. Thank you!", "错误报告已提交，谢谢！", "Laporan pepijat dihantar. Terima kasih!");
        put("Where did the issue happen?", "问题发生在哪里？", "Di manakah masalah berlaku?");
        put("Describe what happened", "描述发生的情况", "Terangkan apa yang berlaku");
        put("SUBMIT", "提交", "HANTAR");
        put("Send", "发送", "Hantar");
        put("SEND", "发送", "HANTAR");
        put("View History", "查看历史", "Lihat Sejarah");
        put("VIEW HISTORY", "查看历史", "LIHAT SEJARAH");
        put("ENABLE TRACKING", "启用记录", "AKTIFKAN PENJEJAKAN");
        put("NOT NOW", "暂时不要", "BUKAN SEKARANG");
        put("I AGREE — AUTO TRACK", "我同意 — 自动记录", "SAYA SETUJU — JEJAK AUTOMATIK");
        put("Tracking will start after Bluetooth and Location are enabled.", "打开蓝牙及定位后才会开始记录。", "Penjejakan akan bermula selepas Bluetooth dan Lokasi diaktifkan.");
        put("Enable automatic BLE safety tracking?", "允许自动 BLE 安全位置记录？", "Benarkan penjejakan keselamatan BLE automatik?");
        put("Safety Monitoring", "安全监控", "Pemantauan Keselamatan");
        put("Admin", "管理员", "Pentadbir");
        put("Administrator", "管理员", "Pentadbir");
        put("Admin Dashboard", "管理员控制台", "Papan Pemuka Pentadbir");
        put("User Management", "用户管理", "Pengurusan Pengguna");
        put("Manage Users", "管理用户", "Urus Pengguna");
        put("Emergency Contact", "紧急联系人", "Kenalan Kecemasan");
        put("Emergency Contact Name", "紧急联系人姓名", "Nama Kenalan Kecemasan");
        put("Emergency Contact Relationship", "紧急联系人关系", "Hubungan Kenalan Kecemasan");
        put("Emergency Contact Phone", "紧急联系人电话号码", "Telefon Kenalan Kecemasan");
        put("Birth Date", "出生日期", "Tarikh Lahir");
        put("Birthday", "生日", "Tarikh Lahir");
        put("Gender", "性别", "Jantina");
        put("Male", "男", "Lelaki");
        put("Female", "女", "Perempuan");
        put("Other", "其他", "Lain-lain");
        put("Address", "地址", "Alamat");
        put("Postcode", "邮政编码", "Poskod");
        put("City", "城市", "Bandar");
        put("State", "州属", "Negeri");
        put("Country", "国家", "Negara");
        put("Required", "必填", "Wajib");
        put("Optional", "可选", "Pilihan");
        put("Status", "状态", "Status");
        put("Published", "已发布", "Diterbitkan");
        put("Draft", "草稿", "Draf");
        put("Loading...", "正在加载...", "Sedang memuatkan...");
        put("Loading notifications…", "正在加载通知…", "Sedang memuatkan pemberitahuan…");
        put("Tap to read", "点击阅读", "Ketik untuk baca");
        put("Show less", "收起", "Tunjuk kurang");
        put("Date", "日期", "Tarikh");
        put("Time", "时间", "Masa");
        put("User", "用户", "Pengguna");
        put("Room", "房间", "Bilik");
        put("Route", "路线", "Laluan");
        put("Campus", "校区", "Kampus");
        put("Search failed", "搜索失败", "Carian gagal");
        put("Check your connection", "请检查网络连接", "Semak sambungan anda");
        put("Connection error", "连接错误", "Ralat sambungan");
        put("Request submitted successfully.", "请求已成功提交。", "Permintaan berjaya dihantar.");
        put("Please check your Inbox or Spam folder.", "请检查收件箱或垃圾邮件文件夹。", "Sila semak Peti Masuk atau folder Spam anda.");
        put("If this email is registered, a password reset link will be sent.", "若此邮箱已注册，系统将发送密码重置链接。", "Jika e-mel ini didaftarkan, pautan tetapan semula kata laluan akan dihantar.");
        put("No history yet", "暂无历史记录", "Belum ada sejarah");
        put("No BLE records yet", "暂无 BLE 记录", "Belum ada rekod BLE");
        put("Location not available", "位置不可用", "Lokasi tidak tersedia");
        put("Unknown", "未知", "Tidak diketahui");
        put("Unknown error", "未知错误", "Ralat tidak diketahui");
        put("Not available", "不可用", "Tidak tersedia");
        put("No QR ID configured for this destination", "这个目的地尚未配置二维码 ID", "Tiada ID QR dikonfigurasi bagi destinasi ini");
        put("Route not ready", "路线尚未准备好", "Laluan belum tersedia");
        put("View / navigate", "查看 / 导航", "Lihat / navigasi");
        put("Navigate", "导航", "Navigasi");
        put("Navigate on Level 1", "在 1 楼导航", "Navigasi di Aras 1");
        put("Navigate (Level 6)", "导航（6 楼）", "Navigasi (Aras 6)");
        put("Select a classroom, then Save or Navigate.", "选择教室后，可收藏或导航。", "Pilih bilik kuliah, kemudian Simpan atau Navigasi.");
        put("Guest mode: browse classrooms and floor maps. Sign in to save or navigate.", "访客模式：可以浏览教室及楼层地图，登录后可收藏或导航。", "Mod tetamu: lihat bilik kuliah dan peta aras. Log masuk untuk simpan atau navigasi.");
        put("Guest mode: showing built-in rooms. Sign in to save or navigate.", "访客模式：显示内置教室；登录后可收藏或导航。", "Mod tetamu: memaparkan bilik sedia ada. Log masuk untuk simpan atau navigasi.");
        put("Start from Level 1", "从 1 楼出发", "Bermula dari Aras 1");
        put("Choose the target floor.", "选择目的楼层。", "Pilih aras destinasi.");
        put("Choose a destination", "选择目的地", "Pilih destinasi");
        put("Step", "步骤", "Langkah");
        put("STEP 2 OF 2 · LEVEL 3", "第 2 / 2 步 · 3 楼", "LANGKAH 2 DARIPADA 2 · ARAS 3");
        put("STEP 2 OF 2 · LEVEL 4", "第 2 / 2 步 · 4 楼", "LANGKAH 2 DARIPADA 2 · ARAS 4");
        put("Level 3 Navigation", "3 楼导航", "Navigasi Aras 3");
        put("Level 4 Navigation", "4 楼导航", "Navigasi Aras 4");
        put("QR verified", "二维码已验证", "QR disahkan");
        put("Confirm the Android Lab door", "确认 Android 实验室门口", "Sahkan pintu Makmal Android");
        put("Turn left", "左转", "Belok kiri");
        put("Turn right", "右转", "Belok kanan");
        put("Go straight", "直走", "Jalan terus");
        put("Walk straight", "直走", "Jalan terus");
        put("Go upstairs", "上楼", "Naik tangga");
        put("Go downstairs", "下楼", "Turun tangga");
        put("Toward", "前往", "Menuju");
        put("Next:", "下一步：", "Seterusnya:");
        put("At", "在", "Di");
        put("You have arrived", "你已到达", "Anda telah tiba");
        put("No route coordinates yet", "尚无路线坐标", "Tiada koordinat laluan lagi");
        put("Waiting for route coordinates", "等待路线坐标", "Menunggu koordinat laluan");
        put("Add the floor image to res/drawable", "请将楼层图片放入 res/drawable", "Tambah imej aras ke res/drawable");
        put("Camera unavailable:", "相机不可用：", "Kamera tidak tersedia:");
        put("Use map", "使用地图", "Gunakan peta");
        put("Help", "帮助", "Bantuan");
        put("Directions", "方向指引", "Arah");
        put("Start", "开始", "Mula");
        put("FINISH", "完成", "SELESAI");
        put("COMPLETE", "完成", "SELESAI");
        put("STOP TRACKING", "停止追踪", "HENTIKAN PENJEJAKAN");
        put("Smart Campus · Tracking ON", "智慧校园 · 追踪已启用", "Smart Campus · Penjejakan AKTIF");
        put("Campus BLE safety tracking", "校园 BLE 安全追踪", "Penjejakan keselamatan BLE kampus");
        put("Shows when opt-in BLE proximity history is being recorded", "显示已同意的 BLE 位置历史记录状态", "Memaparkan sejarah pengesanan BLE yang dibenarkan");
        put("Allow precise Location and Nearby devices permissions", "请允许精确定位及附近设备权限", "Benarkan lokasi tepat dan akses Peranti Berdekatan");
        put("Turn on Bluetooth", "请开启蓝牙", "Hidupkan Bluetooth");
        put("Turn on device Location services", "请开启设备定位服务", "Hidupkan perkhidmatan Lokasi peranti");
        put("Bluetooth and Location are ready", "蓝牙和定位服务已准备就绪", "Bluetooth dan Lokasi sudah sedia");
        put("Search classroom or lab", "搜索教室或实验室", "Cari bilik kuliah atau makmal");
        put("All campuses", "所有校区", "Semua kampus");
        put("Find your classrooms and save regular class locations", "查找教室并收藏经常使用的上课地点", "Cari bilik kuliah dan simpan lokasi kelas biasa");
        put("Loading campus updates…", "正在加载校区更新…", "Sedang memuatkan kemas kini kampus…");
        put("FROM LEVEL 1  →  LEVEL 3 / 4 (BLE + QR)", "从 1 楼 → 3 / 4 楼（BLE + QR）", "DARI ARAS 1 → ARAS 3 / 4 (BLE + QR)");
        put("You selected the starting point itself.", "你选择的目的地就是起点。", "Anda memilih tempat mula yang sama.");
        put("Checking saved route…", "正在检查已保存的路线…", "Sedang menyemak laluan tersimpan…");
        put("Could not check Firebase. Check the internet and permissions.", "无法检查 Firebase，请检查网络与权限。", "Gagal menyemak Firebase. Semak internet dan kebenaran.");
        put("This campus or floor does not have a supported navigation route yet.", "该校区或楼层尚无支持的导航路线。", "Kampus atau aras ini belum mempunyai laluan navigasi yang disokong.");
        put("Profile complete!", "个人资料已完整！", "Profil lengkap!");
        put("Profile saved.", "个人资料已保存。", "Profil disimpan.");
        put("Profile not saved. Check your connection and Firestore permissions.", "个人资料保存失败。请检查网络和 Firestore 权限。", "Profil gagal disimpan. Semak sambungan dan kebenaran Firestore.");
        put("EMERGENCY CONTACT", "紧急联系人", "KENALAN KECEMASAN");
        put("Phone Number", "电话号码", "Nombor Telefon");
        put("Relationship", "关系", "Hubungan");
        put("YYYY-MM-DD · tap to select", "年-月-日 · 点击选择", "TTTT-BB-HH · ketik untuk pilih");
        put("B1 Lift confirmed. Follow the SAME main corridor route toward B2 FIRST TURN. At B2, the Toilet branch continues RIGHT along the upper corridor. Scan the Toilet QR at its door.", "已确认 B1 电梯。沿主走廊前往 B2 第一个转角，沿上方走廊向右前往厕所，在门口扫描二维码。", "B1 Lif disahkan. Ikut koridor utama ke B2 Selekoh Pertama, belok kanan melalui koridor atas menuju tandas dan imbas QR di pintu.");
        put("From B1 Lift, head LEFT through the lobby to the main corridor, then turn RIGHT and walk straight toward B2 FIRST TURN.", "从 B1 电梯左转穿过大厅进入主走廊，然后右转直走至 B2 第一个转角。", "Dari B1 Lif, ke kiri melalui lobi ke koridor utama, kemudian belok kanan dan terus ke B2 Selekoh Pertama.");
        put("From B1 Lift, head LEFT along the PA corridor and continue straight to CEO's Office doorway. Check the sign and scan its QR.", "从 B1 电梯沿 PA 走廊向左直走至 CEO 办公室门口，确认门牌后扫描二维码。", "Dari B1 Lif, ke kiri sepanjang koridor PA ke pintu Pejabat CEO. Semak papan tanda dan imbas QR.");
        put("B2 FIRST TURN confirmed. Turn RIGHT along the upper corridor to the red-marked Toilet. Turn LEFT UP through its door opening and check the Toilet sign. Scan its QR to confirm arrival.", "已确认 B2 第一个转角。沿上方走廊向右前往红色标记的厕所，往左上方进入门口，确认门牌并扫描二维码。", "B2 Selekoh Pertama disahkan. Belok kanan di koridor atas ke tandas bertanda merah, masuk ke kiri atas melalui pintu, semak tanda dan imbas QR.");
        put("At B2, turn RIGHT into the upper corridor and continue straight toward B3 SECOND TURN.", "在 B2 右转进入上方走廊，直走至 B3 第二个转角。", "Di B2, belok kanan ke koridor atas dan terus ke B3 Selekoh Kedua.");
        put("At B3, turn LEFT up the short Office passage, then turn RIGHT to the Office doorway. Scan its QR to confirm arrival.", "在 B3 向左上方转入办公室短走廊，再向右转至办公室门口，扫描二维码确认到达。", "Di B3, belok kiri ke laluan pendek Pejabat, kemudian belok kanan ke pintunya. Imbas QR untuk sahkan ketibaan.");
        put("At B3, continue RIGHT along the upper corridor to the red-marked Software Engineering Lab 1 door. Stop at the entrance and scan the classroom QR.", "在 B3 沿上方走廊继续向右至软件工程实验室 1 的红色标记门口，停下并扫描二维码。", "Di B3, terus ke kanan di koridor atas ke pintu Makmal Kejuruteraan Perisian 1 bertanda merah. Berhenti dan imbas QR.");
        put("B4 confirmed near Android Lab entrance. Check the Android Lab door sign and scan its QR to confirm arrival.", "已在 Android 实验室入口附近确认 B4。核对实验室门牌，扫描二维码确认到达。", "B4 disahkan berhampiran pintu Makmal Android. Semak papan tanda dan imbas QR untuk sahkan ketibaan.");
        put("At B3, turn RIGHT down the right-side corridor. At", "在 B3 向右转沿右侧走廊往下走。到达", "Di B3, belok kanan menuruni koridor sebelah kanan. Di");
        put(", turn RIGHT to its doorway; check the sign and scan its QR.", "，向右转到门口，确认门牌并扫描二维码。", ", belok kanan ke pintunya; semak papan tanda dan imbas QR.");
        put(", turn LEFT to its doorway; check the sign and scan its QR.", "，向左转到门口，确认门牌并扫描二维码。", ", belok kiri ke pintunya; semak papan tanda dan imbas QR.");
        put("At B2, turn RIGHT along the upper corridor to the marked", "在 B2 沿上方走廊右转，前往标记的", "Di B2, belok kanan di koridor atas menuju");
        put("entrance. Turn DOWN a short distance to the door opening and scan the classroom QR.", "入口，往下走一小段距离到门口，扫描教室二维码。", "pintu masuk. Turun sedikit ke pintu dan imbas QR bilik kuliah.");
        put("At B2, turn RIGHT along the upper corridor. At the I.T Office branch, turn LEFT to its doorway and scan the QR.", "在 B2 沿上方走廊右转，在 IT 办公室路口左转至门口扫描二维码。", "Di B2, belok kanan di koridor atas. Di simpang Pejabat IT, belok kiri ke pintu dan imbas QR.");
        put("Leave Android Lab, head RIGHT on the map to the right-side corridor, then turn LEFT and go UP toward B3 SECOND TURN. B4 verifies the Lab entrance.", "离开 Android 实验室，在地图上向右前往右侧走廊，再左转往上走到 B3 第二个转角。B4 用于验证实验室入口。", "Keluar dari Makmal Android, ke kanan pada peta ke koridor kanan, kemudian belok kiri dan naik ke B3 Selekoh Kedua. B4 mengesahkan pintu makmal.");
        put("Leave Office, head LEFT along its short doorway passage, then turn LEFT DOWN to reach B3 SECOND TURN. Do not cut diagonally across the wall.", "离开办公室，沿门口短走廊向左走，再左转向下到 B3 第二个转角。不要斜穿墙壁。", "Keluar dari Pejabat, ke kiri sepanjang laluan pendek pintu, kemudian belok kiri ke bawah ke B3 Selekoh Kedua. Jangan melintas dinding secara menyerong.");
        put("Turn RIGHT", "向右转", "Belok KANAN");
        put("Turn LEFT", "向左转", "Belok KIRI");
        put("turn RIGHT", "向右转", "belok kanan");
        put("turn LEFT", "向左转", "belok kiri");
        put("head LEFT", "向左走", "ke kiri");
        put("head RIGHT", "向右走", "ke kanan");
        put("FIRST TURN", "第一个转角", "SELEKOH PERTAMA");
        put("SECOND TURN", "第二个转角", "SELEKOH KEDUA");
        put("upper corridor", "上方走廊", "koridor atas");
        put("right-side corridor", "右侧走廊", "koridor sebelah kanan");
        put("red-marked", "红色标记的", "bertanda merah");
        put("doorway", "门口", "pintu masuk");
        put("entrance", "入口", "pintu masuk");
        put("scan its QR", "扫描其二维码", "imbas QR-nya");
        put("check the sign", "确认门牌", "semak papan tanda");
        put("Select gender", "选择性别", "Pilih jantina");
        put("Prefer not to say", "不愿透露", "Memilih untuk tidak menyatakan");
        put("PERSONAL INFORMATION", "个人资料", "MAKLUMAT PERIBADI");
        put("HOME ADDRESS", "居住地址", "ALAMAT RUMAH");
        put("Date of Birth", "出生日期", "Tarikh Lahir");
        put("Profile saved. ", "个人资料已保存。", "Profil disimpan. ");
        put("Add your details after registration. You can save partially; the red ! on Profile disappears only when all required fields are complete.", "注册后填写个人资料；可以分次保存。必填资料填完后，个人资料图标上的红色 ! 才会消失。", "Isi butiran selepas pendaftaran. Anda boleh menyimpan sebahagian; tanda ! merah pada Profil hilang setelah semua medan wajib diisi.");
        put("* Required for a complete profile. Student ID is optional. Authorized campus administrators may view these details when a student needs assistance. Provide a trusted emergency contact. Firestore rules must restrict access to you and authorized admins.", "* 完整个人资料需要填写必填项，学号可选。获授权的校园管理员可在学生需要帮助时查看这些资料。请提供可信赖的紧急联系人；Firestore 权限应限制为本人和获授权的管理员。", "* Medan wajib diperlukan untuk profil lengkap. ID pelajar adalah pilihan. Pentadbir kampus yang diberi kuasa boleh melihat maklumat apabila pelajar memerlukan bantuan. Berikan kenalan kecemasan yang dipercayai; peraturan Firestore mesti menghadkan akses kepada anda dan pentadbir yang diberi kuasa.");
        // Full-length instructions avoid mixed Chinese/Malay/English word fragments.
        put("Choose a starting floor and a destination floor. Cross-floor travel uses a lift and requires manual floor confirmation.",
                "请选择起点楼层和目的地楼层。跨楼层时需要乘坐电梯，并在到达目标楼层后手动确认。",
                "Pilih aras permulaan dan aras destinasi. Perjalanan antara aras menggunakan lif dan memerlukan pengesahan manual selepas tiba.");
        put("Cross-floor navigation is only configured for Stampin.",
                "目前只有 Stampin 校区支持跨楼层导航。",
                "Navigasi antara aras hanya dikonfigurasi untuk kampus Stampin.");
        put("Cross-floor screen is not registered in AndroidManifest.xml.",
                "跨楼层导航页面尚未在 AndroidManifest.xml 注册。",
                "Skrin navigasi antara aras belum didaftarkan dalam AndroidManifest.xml.");
        put("You are starting at the lift. Take the lift and manually confirm the destination floor before continuing.",
                "你的起点就是电梯。请乘电梯到目的楼层后手动确认，再继续导航。",
                "Anda bermula di lif. Naik lif ke aras destinasi dan sahkan aras secara manual sebelum meneruskan navigasi.");
        put("Follow the approved map route to the lift. The blue point shows your selected starting point, not your live BLE position. Confirm the destination floor after taking the lift.",
                "请沿地图上的已确认路线前往电梯。蓝点表示你选择的起点，不是实时 BLE 定位。乘电梯抵达后，请手动确认目的楼层。",
                "Ikut laluan pada peta yang telah disahkan menuju lif. Titik biru menunjukkan tempat mula yang dipilih, bukan kedudukan BLE langsung. Sahkan aras destinasi selepas menaiki lif.");

        // Full navigation/camera/QR labels (added for multilingual showcase).
        put("Main Entrance", "正门", "Pintu Masuk Utama");
        put("Level 1 Navigation", "1 楼导航", "Navigasi Aras 1");
        put("LEVEL 1 · MAP NAVIGATION", "1 楼 · 地图导航", "ARAS 1 · NAVIGASI PETA");
        put("STEP 1 OF 2 · LEVEL 1", "第 1 / 2 步 · 1 楼", "LANGKAH 1 DARIPADA 2 · ARAS 1");
        put("STEP 2 OF 2 • LEVEL 4", "第 2 / 2 步 · 4 楼", "LANGKAH 2 DARIPADA 2 · ARAS 4");
        put("Route via:", "路线方式：", "Laluan melalui:");
        put("Select Level 1 Staircase", "选择 1 楼楼梯", "Pilih Tangga Aras 1");
        put("Upper Staircase (near Toilet)", "上方楼梯（靠近厕所）", "Tangga Atas (berhampiran tandas)");
        put("Middle Staircase (beside LT 1)", "中间楼梯（LT 1 旁）", "Tangga Tengah (sebelah LT 1)");
        put("CAMERA · REFERENCE DIRECTION (MAP)", "相机 · 地图参考方向", "KAMERA · ARAH RUJUKAN PETA");
        put("CAMERA HIDDEN · MAP ONLY", "相机已隐藏 · 仅显示地图", "KAMERA DISEMBUNYIKAN · PETA SAHAJA");
        put("CAMERA · LIVE VIEW (follow BLE + red map)", "相机 · 实时画面（结合 BLE 与红色路线）", "KAMERA · PAPARAN LANGSUNG (ikut BLE dan laluan merah)");
        put("CAMERA HIDDEN · MAP-ONLY", "相机已隐藏 · 仅使用地图", "KAMERA DISEMBUNYIKAN · PETA SAHAJA");
        put("CAMERA • LIVE VIEW (follow BLE + red map)", "相机 · 实时画面（结合 BLE 与红色路线）", "KAMERA · PAPARAN LANGSUNG (ikut BLE dan laluan merah)");
        put("CAMERA • STARTING LIVE PREVIEW", "相机 · 正在启动实时画面", "KAMERA · MEMULAKAN PAPARAN LANGSUNG");
        put("CAMERA · APPROX. DIRECTION (BLE + MAP)", "相机 · 大致方向（BLE 与地图）", "KAMERA · ARAH ANGGARAN (BLE + PETA)");
        put("CAMERA · PERMISSION REQUIRED", "相机 · 需要权限", "KAMERA · KEBENARAN DIPERLUKAN");
        put("Camera unavailable · Map still works", "相机不可用 · 仍可使用地图", "Kamera tidak tersedia · Peta masih boleh digunakan");
        put("Camera unavailable; map navigation still works", "相机不可用，但地图导航仍可使用", "Kamera tidak tersedia; navigasi peta masih berfungsi");
        put("Camera permission denied · Map remains available", "相机权限被拒绝 · 地图仍可使用", "Kebenaran kamera ditolak · Peta masih tersedia");
        put("Blue marker advances only at relevant BLE checkpoints; confirm arrival with classroom QR.", "只有检测并确认相应的 BLE 检查点后，蓝色标记才会前进。到达教室后请扫描二维码确认。", "Penanda biru hanya bergerak selepas titik semak BLE berkaitan disahkan. Imbas kod QR bilik kuliah untuk sahkan ketibaan.");
        put("Follow the original B1-to-B2 corridor, turn RIGHT at B2, then turn UP to the Toilet doorway. BLE confirms zones, not the exact doorway; scan the Toilet QR at the door.", "沿原定 B1 至 B2 走廊前进，到 B2 后右转，再沿路线向上走到厕所门口。BLE 只能确认大致区域，不能识别准确门口；请扫描厕所二维码。", "Ikut koridor asal dari B1 ke B2. Belok kanan di B2 kemudian naik ke pintu tandas. BLE hanya mengesahkan zon anggaran, bukan pintu tepat; imbas QR tandas di pintu.");
        put("Follow the red route. Each confirmed BLE checkpoint hides the part already passed.", "请沿地图上的红色路线前进。每确认一个 BLE 检查点，已走过的路线就会隐藏。", "Ikut laluan merah pada peta. Setiap titik semak BLE yang disahkan akan menyembunyikan bahagian laluan yang telah dilalui.");
        put("BLE scanning will start automatically on Level 4.", "到达 4 楼后，系统会自动开始扫描 BLE 信标。", "Pengimbasan BLE akan bermula secara automatik apabila berada di Aras 4.");
        put("BLE checkpoints along selected route •", "所选路线的 BLE 检查点 ·", "Titik semak BLE sepanjang laluan dipilih ·");
        put("BLE checkpoint not confirmed • starting from Lift", "尚未确认 BLE 检查点 · 从电梯出发", "Titik semak BLE belum disahkan · Bermula dari lif");
        put("BLE checkpoints only. Blue marker stays at the last confirmed zone.", "仅使用 BLE 检查点；蓝点停留在最后确认的位置区域。", "Hanya titik semak BLE; penanda biru kekal di zon terakhir yang disahkan.");
        put("Starting from", "从", "Bermula dari");
        put("awaiting BLE checkpoint", "等待 BLE 检查点", "menunggu titik semak BLE");
        put("Follow the red route toward", "沿红色路线前往", "Ikut laluan merah menuju");
        put("B1 Lift:", "B1 电梯：", "B1 Lif:");
        put("B2 First Turn:", "B2 第一个转角：", "B2 Selekoh Pertama:");
        put("B3 Second Turn:", "B3 第二个转角：", "B3 Selekoh Kedua:");
        put("B4 Android Lab:", "B4 Android 实验室：", "B4 Makmal Android:");
        put("Lift beacon detected", "已检测到电梯信标", "Beacon lif dikesan");
        put("BLE location check", "BLE 位置检测", "Semakan lokasi BLE");
        put("Keep stair route", "保留楼梯路线", "Kekalkan laluan tangga");
        put("I am at Lift", "我已到达电梯", "Saya berada di lif");
        put("Confirm destination floor", "确认目的楼层", "Sahkan aras destinasi");
        put("No beacon checkpoint confirmed. Walk closer and keep scanning.", "尚未确认任何信标检查点。请走近一些并继续扫描。", "Tiada titik semak beacon disahkan. Dekati beacon dan teruskan pengimbasan.");
        put("B4 Android Lab checkpoint confirmed (approximate).", "已确认 B4 Android 实验室检查点（大致位置）。", "Titik semak B4 Makmal Android disahkan (anggaran).");
        put("B3 Second Turn checkpoint confirmed (approximate).", "已确认 B3 第二个转角检查点（大致位置）。", "Titik semak B3 Selekoh Kedua disahkan (anggaran).");
        put("B2 First Turn checkpoint confirmed (approximate).", "已确认 B2 第一个转角检查点（大致位置）。", "Titik semak B2 Selekoh Pertama disahkan (anggaran).");
        put("B1 Lift checkpoint confirmed (approximate).", "已确认 B1 电梯检查点（大致位置）。", "Titik semak B1 Lif disahkan (anggaran).");
        put("This is not a Smart Campus classroom QR code.", "这不是 Smart Campus 的教室二维码。", "Ini bukan kod QR bilik kuliah Smart Campus.");
        put("Unable to scan QR. Check Google Play services and try again.", "无法扫描二维码。请检查 Google Play 服务后重试。", "Gagal mengimbas QR. Semak Google Play Services dan cuba lagi.");
        put("QR scanner unavailable on this phone.", "此手机无法使用二维码扫描功能。", "Pengimbas QR tidak tersedia pada telefon ini.");
        put("Room not verified", "尚未验证教室", "Bilik belum disahkan");
        put("Correct classroom QR scanned. Navigation completed.", "已扫描正确的教室二维码，导航完成。", "Kod QR bilik kuliah yang betul diimbas. Navigasi selesai.");
        put("Loading route from Firebase…", "正在从 Firebase 加载路线……", "Sedang memuatkan laluan daripada Firebase…");
        put("SCAN LEVEL 4 LIFT QR TO CONFIRM", "扫描 4 楼电梯二维码确认", "IMBAS QR LIF ARAS 4 UNTUK SAHKAN");
        put("QR verified • Toilet, Level 4", "二维码验证成功 · 4 楼厕所", "QR disahkan · Tandas Aras 4");
        put("📍 You are here:", "📍 你在这里：", "📍 Anda di sini:");
        put("Selected start (not BLE)", "所选起点（非 BLE 检测）", "Tempat mula dipilih (bukan BLE)");
        put("Route start (unconfirmed)", "路线起点（尚未确认）", "Tempat mula laluan (belum disahkan)");
        put("Camera permission is needed for live view", "实时相机画面需要相机权限", "Kebenaran kamera diperlukan untuk paparan langsung");
        put("Allow BLE permissions first, then enable camera", "请先授予 BLE 权限，再启用相机", "Benarkan kebenaran BLE dahulu, kemudian hidupkan kamera");
        put("Select Stampin or Tropic City first.", "请先选择 Stampin 或 Tropic City 校区。", "Sila pilih kampus Stampin atau Tropic City terlebih dahulu.");
        put("Starting floor image not found; cannot display map.", "找不到起点楼层地图，无法显示路线。", "Imej aras permulaan tidak ditemui; peta tidak dapat dipaparkan.");
        put("Level 1 · Blue dot = fixed start (not tracked)", "1 楼 · 蓝点表示固定起点（不是实时定位）", "Aras 1 · Titik biru menunjukkan tempat mula tetap (bukan lokasi langsung)");
        put("BLE scanning", "BLE 扫描中", "Sedang mengimbas BLE");
        put("Bluetooth permission required.", "需要蓝牙权限。", "Kebenaran Bluetooth diperlukan.");
        put("Please turn on Bluetooth.", "请开启蓝牙。", "Sila hidupkan Bluetooth.");
        put("Bluetooth is not available.", "此设备不支持蓝牙。", "Bluetooth tidak tersedia pada peranti ini.");
        put("LEVEL 1", "1 楼", "ARAS 1");
        put("LEVEL 4", "4 楼", "ARAS 4");
        put("✓ Level 4 detected\n📍 Current Location: Level 4 Lift", "✓ 检测到 4 楼\n📍 当前位置：4 楼电梯", "✓ Aras 4 dikesan\n📍 Lokasi semasa: Lif Aras 4");
        put("📍 Current Location: Level 1 Lift\nWaiting to move to Level 4...", "📍 当前位置：1 楼电梯\n等待前往 4 楼……", "📍 Lokasi semasa: Lif Aras 1\nMenunggu untuk bergerak ke Aras 4...");
        put("📍 Current Location: Level 1 Lift\nWaiting for Level 4...", "📍 当前位置：1 楼电梯\n等待检测 4 楼……", "📍 Lokasi semasa: Lif Aras 1\nMenunggu Aras 4...");
        put("Level 4 reached!", "已到达 4 楼！", "Anda telah tiba di Aras 4!");
        put("Not now", "暂时不要", "Bukan sekarang");
        put("SAVE TOILET ROUTE", "保存厕所路线", "SIMPAN LALUAN TANDAS");
        put("Toilet route unavailable. Check that the Level 4 map and local route data match.", "厕所路线不可用。请检查 4 楼地图与本地路线数据是否一致。", "Laluan ke tandas tidak tersedia. Semak peta Aras 4 dan data laluan setempat.");
        put("Follow the original B1 Lift to B2 First Turn route. At B2, go RIGHT along the upper corridor, then UP at the Toilet doorway. Scan the Toilet QR at the door.", "沿原定 B1 电梯至 B2 第一个转角的路线前进，在 B2 右转进入上方走廊，再向上走至厕所门口并扫描二维码。", "Ikut laluan asal dari Lif B1 ke B2 Selekoh Pertama. Di B2, belok kanan di koridor atas kemudian naik ke pintu tandas dan imbas QR di situ.");
        put("If you are physically at Level 4 Lift you can switch to the Lift route. BLE alone does not identify a floor.", "如果你已实际到达 4 楼电梯，可以切换至电梯路线。单凭 BLE 无法判断你所在楼层。", "Jika anda benar-benar berada di Lif Aras 4, anda boleh beralih ke laluan lif. BLE sahaja tidak dapat menentukan aras anda.");
        put("I.T Lecture Room", "IT 讲课室", "Bilik Kuliah IT");
        put("I.T Lecture Room (A3A01)", "IT 讲课室（A3A01）", "Bilik Kuliah IT (A3A01)");
        put("Information Technology Lab 1", "信息技术实验室 1", "Makmal Teknologi Maklumat 1");
        put("Information Technology Lab 2", "信息技术实验室 2", "Makmal Teknologi Maklumat 2");
        put("Software Engineering Lab 1", "软件工程实验室 1", "Makmal Kejuruteraan Perisian 1");
        put("Software Engineering Lab 2", "软件工程实验室 2", "Makmal Kejuruteraan Perisian 2");
        put("CEO's Office", "CEO 办公室", "Pejabat CEO");
        put("I.T Office", "IT 办公室", "Pejabat IT");
        put("LIFT", "电梯", "LIF");
        put("STAIRS", "楼梯", "TANGGA");
        put("Lift (Level 1)", "电梯（1 楼）", "Lif (Aras 1)");
        put("Lift (Level 3)", "电梯（3 楼）", "Lif (Aras 3)");
        put("Camera: reference direction at route start only. Follow the red floorplan line and check corridor signs.", "相机只显示起点的参考方向。请沿楼层地图上的红线前进，并核对走廊标识。", "Kamera hanya menunjukkan arah rujukan di tempat mula. Ikut garisan merah pada pelan aras dan semak papan tanda koridor.");
        put("Follow the red map route to the selected connector.", "请沿地图上的红色路线前往所选电梯或楼梯。", "Ikut laluan merah pada peta ke lif atau tangga yang dipilih.");
        put("Level 4 Lift", "4 楼电梯", "Lif Aras 4");
        put("Level 3 Lift", "3 楼电梯", "Lif Aras 3");
        put("no signal", "无信号", "tiada isyarat");
        put("BLE starting", "BLE 正在启动", "BLE sedang bermula");
        put("Waiting for scanner", "等待扫描器", "Menunggu pengimbas");
        put("Last confirmed:", "最后确认：", "Terakhir disahkan:");
        put("none", "无", "tiada");
        put("This route is not available yet.", "此路线尚未开放。", "Laluan ini belum tersedia.");
        put("Reset", "重置", "Tetap semula");
        put("放大地图", "放大地图", "Besarkan peta");
        put("缩小地图", "缩小地图", "Kecilkan peta");
        put("重置地图缩放", "重置地图缩放", "Tetapkan semula zum peta");
        put("STAMPIN · LEVEL 1", "STAMPIN · 1 楼", "STAMPIN · ARAS 1");
        put("STAMPIN · LEVEL 2", "STAMPIN · 2 楼", "STAMPIN · ARAS 2");
        put("STAMPIN · LEVEL 3", "STAMPIN · 3 楼", "STAMPIN · ARAS 3");
        put("STAMPIN · LEVEL 4", "STAMPIN · 4 楼", "STAMPIN · ARAS 4");
        put("TROPIC CITY · LEVEL 6", "TROPIC CITY · 6 楼", "TROPIC CITY · ARAS 6");
        put("Moving between floors...", "正在跨楼层移动……", "Sedang bergerak antara aras...");
        put("Level 4 confirmation:", "4 楼确认次数：", "Pengesahan Aras 4:");
        put("Level 1 Lift Beacon:", "1 楼电梯信标：", "Beacon Lif Aras 1:");
        put("Level 4 Lift Beacon:", "4 楼电梯信标：", "Beacon Lif Aras 4:");
        put("BLE error:", "BLE 错误：", "Ralat BLE:");
        put("Please allow Nearby Devices and Location for BLE scanning", "请允许附近设备和定位权限，以便扫描 BLE 信标", "Benarkan Peranti Berdekatan dan Lokasi untuk mengimbas BLE");
        put("BLE permission denied; position is not verified", "BLE 权限被拒绝，无法确认位置", "Kebenaran BLE ditolak; lokasi tidak disahkan");
        put("Camera permission denied • map and BLE remain available", "相机权限被拒绝 · 仍可使用地图和 BLE", "Kebenaran kamera ditolak · peta dan BLE masih tersedia");
        put("QR VERIFIED · Stampin Level 3 destination confirmed.", "二维码已验证 · 已确认 Stampin 3 楼目的地", "QR DISAHKAN · Destinasi Stampin Aras 3 telah disahkan.");
        put("Destination QR is required to finish.", "必须扫描目的地二维码才能完成导航。", "Kod QR destinasi diperlukan untuk menamatkan navigasi.");
        put("Blue marker stays at the last confirmed zone.", "蓝点会停留在最后确认的区域。", "Penanda biru kekal di zon terakhir yang disahkan.");
        put("Last confirmed: none", "最后确认：无", "Terakhir disahkan: tiada");
        put("not tracked", "非实时追踪", "tidak dijejak secara langsung");
        put("No step tracking. Previously visited route is removed after a confirmed checkpoint.", "不使用步数定位。确认新检查点后，会隐藏已经过的路线。", "Tiada penjejakan langkah. Laluan yang telah dilalui disembunyikan selepas titik semak disahkan.");
        put("BLE packets received • waiting for stable proximity", "已收到 BLE 广播 · 等待信号稳定", "Paket BLE diterima · menunggu isyarat jarak dekat yang stabil");
        put("Automatic BLE check: allow Nearby Devices and precise Location.", "自动 BLE 检测需要允许附近设备及精确定位权限。", "Pemeriksaan BLE automatik memerlukan kebenaran Peranti Berdekatan dan Lokasi tepat.");
        put("Automatic BLE scan in progress... (~3.5 seconds)", "正在自动扫描 BLE……（约 3.5 秒）", "Imbasan BLE automatik sedang berjalan... (sekitar 3.5 saat)");
        put("SCAN DESTINATION QR", "扫描目的地二维码", "IMBAS QR DESTINASI");
        put("No route", "没有路线", "Tiada laluan");
        put("Fixed route start (not tracked)", "固定路线起点（不是实时定位）", "Tempat mula laluan tetap (bukan lokasi langsung)");
        put("TOILET", "厕所", "TANDAS");
        put("Save local Toilet route?", "保存本地厕所路线？", "Simpan laluan tandas setempat?");
        put("Save on this phone", "保存在此手机", "Simpan pada telefon ini");
        put("Recalibrate Toilet route", "重新校准厕所路线", "Kalibrasi semula laluan tandas");
        put("Toilet route — local setup", "厕所路线 · 本地设置", "Laluan tandas · tetapan setempat");
        put("Draw route", "绘制路线", "Lukis laluan");
        put("Mark route", "标记路线", "Tandakan laluan");
        put("QR verified • Destination reached", "二维码已验证 · 已到达目的地", "QR disahkan · Destinasi dicapai");
        put("✓ Stampin Level 4 Lift QR verified · Destination reached", "✓ Stampin 4 楼电梯二维码验证成功 · 已到达", "✓ QR Lif Stampin Aras 4 disahkan · Destinasi dicapai");
        put("Waiting for Level 3 BLE scanner", "等待 3 楼 BLE 扫描器", "Menunggu pengimbas BLE Aras 3");
        put("Scan QR to confirm arrival", "扫描二维码以确认到达", "Imbas QR untuk sahkan ketibaan");
        put("The app already has a fixed Lift ↔ Toilet route based on the red-marked map. Only recalibrate if a real-world walk confirms that its corridor turns or doorway are wrong. A custom route is saved on THIS phone only.", "系统已经内置依据红线地图绘制的电梯 ↔ 厕所路线。只有现场行走确认转角或门口位置不正确时才需要重新校准。自定义路线只保存在本手机。", "Aplikasi sudah mempunyai laluan tetap Lif ↔ Tandas berdasarkan peta bertanda merah. Kalibrasi semula hanya jika pemeriksaan di lokasi mendapati selekoh atau pintu tidak tepat. Laluan tersuai disimpan pada telefon ini sahaja.");
        put("The fixed Toilet route is ready. You only need this editor if the map doorway needs recalibration after a real-world check. Tap corridor turns in walking order and the door LAST. Custom points are saved only on this phone; never to Firebase.", "厕所的固定路线已经准备好。只有实地核对后发现地图门口位置需要调整，才需要使用此编辑器。请按照行走顺序点击每个走廊转角，最后点击厕所门口。自定义坐标只保存在本手机，不会上传 Firebase。", "Laluan tetap ke tandas sudah tersedia. Editor ini hanya diperlukan jika pemeriksaan di lokasi menunjukkan kedudukan pintu perlu dilaraskan. Ketik setiap selekoh koridor mengikut urutan berjalan dan pintu TANDAS paling akhir. Titik tersuai disimpan pada telefon ini sahaja, bukan Firebase.");
        put("Tap the corridor turns in order, then the actual Toilet door last. Long-press SAVE to undo a point.", "请依次点击各个走廊转角，最后点击厕所门口。长按“保存”可撤销上一个标记点。", "Ketik setiap selekoh koridor mengikut turutan, kemudian pintu tandas yang sebenar paling akhir. Tekan lama SIMPAN untuk membatalkan titik terakhir.");
        put("Tap the next horizontal/vertical corridor corner, not diagonally.", "请点击下一个水平或垂直走廊转角，不要画斜线。", "Ketik selekoh koridor seterusnya secara mendatar atau menegak, bukan menyerong.");
        put("Mark at least one corridor turn and the Toilet doorway.", "请至少标记一个走廊转角和厕所门口。", "Tandakan sekurang-kurangnya satu selekoh koridor dan pintu tandas.");
        put("Is the LAST marked point exactly at the Toilet door, and are all segments inside real corridors (no walls)?", "最后一个标记点是否准确位于厕所门口？所有路线线段是否都沿实际走廊、没有穿墙？", "Adakah titik TERAKHIR tepat pada pintu tandas, dan semua segmen berada di koridor sebenar tanpa merentas dinding?");
        put("Could not save route. Check that each segment is straight.", "无法保存路线。请确认各线段都是直线。", "Laluan tidak dapat disimpan. Pastikan setiap segmen lurus.");
        put("Custom Toilet route saved on this phone. Follow its red path to the Toilet doorway and check the sign.", "自定义厕所路线已保存在本手机。请沿红色路线前往厕所门口并核对标识。", "Laluan tandas tersuai disimpan pada telefon ini. Ikut laluan merah ke pintu tandas dan semak papan tanda.");
        put("Custom Toilet route saved locally • no Firebase", "自定义厕所路线已保存在本机 · 不会上传 Firebase", "Laluan tandas tersuai disimpan setempat · bukan Firebase");
        put("Tap SAVE or long-press SAVE to undo.", "点击“保存”完成，或长按“保存”撤销。", "Tekan SIMPAN untuk selesai atau tekan lama SIMPAN untuk membatalkan.");
        put("Local Toilet route editor:", "厕所路线本地编辑：", "Editor laluan tandas setempat:");
        put("points after Lift. Last point must be the Toilet doorway.", "个电梯之后的路径点。最后一个点必须在厕所门口。", "titik selepas lif. Titik terakhir mesti berada di pintu tandas.");
        put("✓ QR verified", "✓ 二维码已验证", "✓ QR disahkan");
        put("Map missing: add res/drawable/level3_map.png", "地图缺失：请添加 res/drawable/level3_map.png", "Peta tiada: tambah res/drawable/level3_map.png");
        put("I.T Lecture Room (A301)", "IT 讲课室（A301）", "Bilik Kuliah IT (A301)");
        PHRASES.sort(Comparator.comparingInt(String::length).reversed());
    }

    public static String get(Context context) {
        if (context == null) return EN;
        String value = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString(KEY, EN);
        return ZH.equals(value) || MS.equals(value) ? value : EN;
    }

    public static Context wrap(Context base) {
        String code = get(base);
        if (EN.equals(code)) return base;
        Configuration config = new Configuration(base.getResources().getConfiguration());
        Locale locale = ZH.equals(code) ? Locale.SIMPLIFIED_CHINESE : new Locale("ms", "MY");
        config.setLocale(locale);
        return base.createConfigurationContext(config);
    }

    public static String t(Context context, String source) {
        if (source == null || EN.equals(get(context)) || source.isEmpty()) return source;
        int index = ZH.equals(get(context)) ? 0 : 1;
        String[] exact = TEXT.get(source);
        if (exact != null) return exact[index];
        // Prefix and interpolated status strings (e.g. "Level 4", "Welcome, Alex").
        // Only substitute complete UI phrases, never raw Firebase identifiers.
        String result = source;
        for (String key : PHRASES) {
            if (key.length() < 4) continue;
            if (result.indexOf(key) < 0) continue;
            String replacement = TEXT.get(key)[index];
            int from = 0;
            while ((from = result.indexOf(key, from)) >= 0) {
                int end = from + key.length();
                // Protect English words embedded in other words or IDs.
                boolean left = from > 0 && Character.isLetter(result.charAt(from - 1));
                boolean right = end < result.length() && Character.isLetter(result.charAt(end));
                if (!left && !right) {
                    result = result.substring(0, from) + replacement + result.substring(end);
                    from += replacement.length();
                } else from = end;
            }
        }
        return result;
    }

    public static CharSequence t(Context context, CharSequence text) {
        if (text == null) return null;
        String original = text.toString();
        String translated = t(context, original);
        return original.equals(translated) ? text : translated;
    }

    // Preserve APIs taking a string resource ID; the view text is localised after inflation.
    public static int t(Context context, int resId) { return resId; }

    public static void translateTree(View view) {
        if (view == null) return;
        // Spinner's displayed text must remain an adapter model value. Translating
        // its selection would break comparisons like "Level 3" / "Lift".
        if (view instanceof Spinner) return;
        if (view instanceof TextView) {
            TextView t = (TextView) view;
            if (!(t instanceof EditText)) {
                CharSequence text = t.getText();
                CharSequence translated = t(view.getContext(), text);
                if (text != translated && translated != null) t.setText(translated);
            }
            CharSequence hint = t.getHint();
            CharSequence translatedHint = t(view.getContext(), hint);
            if (hint != translatedHint && translatedHint != null) t.setHint(translatedHint);
        }
        if (view instanceof ViewGroup) {
            ViewGroup container = (ViewGroup) view;
            for (int i = 0; i < container.getChildCount(); i++) {
                translateTree(container.getChildAt(i));
            }
        }
    }

    public static String[] options(Context context, String[] labels) {
        if (labels == null || EN.equals(get(context))) return labels;
        String[] result = new String[labels.length];
        for (int i = 0; i < labels.length; i++) result[i] = t(context, labels[i]);
        return result;
    }

    public static void choose(AppCompatActivity activity) {
        String current = get(activity);
        int selected = ZH.equals(current) ? 1 : MS.equals(current) ? 2 : 0;
        new AlertDialog.Builder(activity)
                .setTitle(t(activity, "Choose Language"))
                .setSingleChoiceItems(LABELS, selected, (dialog, which) -> {
                    dialog.dismiss();
                    String chosen = CODES[which];
                    if (!chosen.equals(get(activity))) {
                        activity.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                                .edit().putString(KEY, chosen).apply();
                        activity.recreate();
                    }
                })
                .setNegativeButton(t(activity, "Cancel"), null)
                .show();
    }

    public static String consentMessage(Context activity) {
        String en = "Smart Campus can automatically save BLE beacon detections when you "
                + "use the app, and continue scanning while you switch apps or lock "
                + "your phone where Android allows. It saves your account ID, "
                + "nearby beacon (Level 3 L3B1–L3B4 / Level 4 B1–B4), approximate location, detection time "
                + "and signal strength to Firebase. Authorized administrators "
                + "can review your movement history to help find people who are "
                + "lost or during emergencies. This is not precise/live location "
                + "or a guaranteed rescue system. You can stop tracking or "
                + "delete history from My Profile > Location Tracking at any time. "
                + "\n\nAllow automatic tracking on this device for this account?";
        if (ZH.equals(get(activity))) return "Smart Campus 会在你使用 App 时自动记录检测到的 BLE 信标；在 Android 允许的情况下，切换 App 或锁屏后仍可继续扫描。"
                + "系统会将账户 ID、附近信标（3 楼 L3B1–L3B4 / 4 楼 B1–B4）、大概位置、检测时间和信号强度保存至 Firebase。"
                + "获授权的管理员可查看移动历史，在有人迷路或发生紧急情况时提供协助。"
                + "这不是精确实时定位，也不能保证紧急救援成功。"
                + "你可随时在 我的个人资料 > 位置记录 停止追踪或删除历史。"
                + "\n\n是否同意在此设备上为当前账户启用自动追踪？";
        if (MS.equals(get(activity))) return "Smart Campus boleh menyimpan pengesanan beacon BLE secara automatik semasa anda menggunakan aplikasi. "
                + "Pengimbasan boleh diteruskan apabila anda beralih aplikasi atau mengunci telefon, jika dibenarkan oleh Android. "
                + "ID akaun, beacon berhampiran (Aras 3 L3B1–L3B4 / Aras 4 B1–B4), lokasi anggaran, masa dan kekuatan isyarat disimpan di Firebase. "
                + "Pentadbir yang diberi kuasa boleh menyemak sejarah pergerakan untuk membantu orang yang sesat atau semasa kecemasan. "
                + "Ini bukan lokasi langsung yang tepat atau sistem penyelamat yang dijamin. "
                + "Anda boleh menghentikan penjejakan atau memadam sejarah melalui Profil Saya > Penjejakan Lokasi pada bila-bila masa. "
                + "\n\nBenarkan penjejakan automatik pada peranti ini untuk akaun ini?";
        return en;
    }
}
