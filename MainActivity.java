package com.ogx.mobile;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ConfigurationInfo;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.ogx.mobile.render.RenderTestActivity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * OGX Mobile Android shell. Xbox game execution remains outside the current graphics milestone.
 * It does not yet execute Xbox XBE files or emulate Xbox hardware.
 */
public class MainActivity extends Activity {
    private static final int REQUEST_IMPORT_GAME = 4101;
    private static final String PREFS = "ogx_mobile_settings";
    private static final String PREF_GAMES = "library_json";

    private static final int BG = Color.rgb(7, 13, 29);
    private static final int PANEL = Color.rgb(15, 27, 52);
    private static final int PANEL_ALT = Color.rgb(19, 38, 72);
    private static final int TEXT = Color.rgb(239, 245, 255);
    private static final int MUTED = Color.rgb(151, 173, 207);
    private static final int BLUE = Color.rgb(57, 151, 255);
    private static final int CYAN = Color.rgb(75, 214, 239);

    private final ArrayList<GameEntry> games = new ArrayList<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private FrameLayout root;
    private AuroraBackgroundView backgroundView;
    private LinearLayout screenContent;
    private LinearLayout navBar;
    private ScrollView screenScroll;
    private TextView hardwareInfoText;
    private TextView engineStatusText;
    private String activeTab = "HOME";
    private String hardwareReport = "Checking Android graphics capabilities…";
    private String vulkanReport = "Checking Vulkan devices…";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setStatusBarColor(Color.rgb(5, 10, 23));
        getWindow().setNavigationBarColor(Color.rgb(5, 10, 23));
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);

        loadGames();
        buildShell();
        showDashboard();
        refreshHardwareInfo();
    }

    private void buildShell() {
        root = new FrameLayout(this);
        backgroundView = new AuroraBackgroundView(this);
        root.addView(backgroundView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setPadding(dp(20), dp(12), dp(20), dp(12));
        root.addView(shell, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        shell.addView(buildHeader(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)));

        navBar = new LinearLayout(this);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setGravity(Gravity.CENTER_VERTICAL);
        navBar.setPadding(0, dp(5), 0, dp(9));
        shell.addView(navBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)));
        refreshNavigation();

        View divider = new View(this);
        divider.setBackgroundColor(0x445D8AC2);
        shell.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        screenScroll = new ScrollView(this);
        screenScroll.setFillViewport(true);
        screenScroll.setClipToPadding(false);
        screenScroll.setVerticalScrollBarEnabled(false);
        screenContent = new LinearLayout(this);
        screenContent.setOrientation(LinearLayout.VERTICAL);
        screenContent.setPadding(0, dp(14), 0, dp(28));
        screenScroll.addView(screenContent, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        shell.addView(screenScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView logo = new TextView(this);
        logo.setText("OGX");
        logo.setTextColor(Color.WHITE);
        logo.setTextSize(25);
        logo.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        logo.setLetterSpacing(0.08f);
        GradientDrawable logoBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(37, 132, 255), Color.rgb(26, 67, 154)});
        logoBg.setCornerRadius(dp(12));
        logo.setBackground(logoBg);
        logo.setGravity(Gravity.CENTER);
        header.addView(logo, new LinearLayout.LayoutParams(dp(62), dp(42)));

        LinearLayout brandText = new LinearLayout(this);
        brandText.setOrientation(LinearLayout.VERTICAL);
        brandText.setPadding(dp(11), 0, 0, 0);
        TextView name = text("OGX MOBILE", 16, TEXT, true);
        name.setLetterSpacing(0.12f);
        TextView subtitle = text("ORIGINAL XBOX EMULATOR", 9, MUTED, true);
        subtitle.setLetterSpacing(0.14f);
        brandText.addView(name);
        brandText.addView(subtitle);
        header.addView(brandText, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView stage = pill("STAGE 02  •  GRAPHICS", 0x333D91E8, CYAN);
        header.addView(stage, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)));
        return header;
    }

    private void refreshNavigation() {
        navBar.removeAllViews();
        addNavButton("HOME", "HOME");
        addNavButton("LIBRARY", "LIBRARY");
        addNavButton("SETTINGS", "SETTINGS");
        addNavButton("ABOUT", "ABOUT");
    }

    private void addNavButton(String label, String tab) {
        TextView button = new TextView(this);
        button.setText(label);
        button.setTextSize(11);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        button.setGravity(Gravity.CENTER);
        button.setLetterSpacing(0.10f);
        boolean selected = activeTab.equals(tab);
        button.setTextColor(selected ? Color.WHITE : MUTED);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(selected ? 0x553B91EB : 0x00111D33);
        bg.setCornerRadius(dp(9));
        if (selected) bg.setStroke(dp(1), 0x8854A8FF);
        button.setBackground(bg);
        button.setOnClickListener(v -> showTab(tab));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins(0, 0, dp(7), 0);
        navBar.addView(button, lp);
    }

    private void showTab(String tab) {
        activeTab = tab;
        refreshNavigation();
        screenScroll.smoothScrollTo(0, 0);
        switch (tab) {
            case "LIBRARY": showLibrary(); break;
            case "SETTINGS": showSettings(); break;
            case "ABOUT": showAbout(); break;
            default: showDashboard(); break;
        }
    }

    private void showDashboard() {
        screenContent.removeAllViews();
        hardwareInfoText = null;
        addText(screenContent, "WELCOME TO YOUR CONSOLE", 10, CYAN, true);
        addGap(screenContent, 5);
        addText(screenContent, "Your Original Xbox library.", 25, TEXT, true);
        addText(screenContent,
                "A native Android foundation built for ARM64, Mali and Adreno devices.",
                12, MUTED, false);
        addGap(screenContent, 14);

        LinearLayout hero = panel();
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout heroLeft = new LinearLayout(this);
        heroLeft.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow = text("OGX MOBILE  /  DASHBOARD", 10, CYAN, true);
        eyebrow.setLetterSpacing(0.12f);
        heroLeft.addView(eyebrow);
        addGap(heroLeft, 6);
        heroLeft.addView(text("Bring your Xbox library together.", 18, TEXT, true));
        addGap(heroLeft, 4);
        heroLeft.addView(text("Import a game image or XBE file to add it to the library.",
                11, MUTED, false));
        addGap(heroLeft, 13);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(actionButton("IMPORT GAME", true, this::launchGamePicker));
        View actionGap = new View(this);
        actions.addView(actionGap, new LinearLayout.LayoutParams(dp(9), 1));
        actions.addView(actionButton("OPEN LIBRARY", false, () -> showTab("LIBRARY")));
        heroLeft.addView(actions);
        hero.addView(heroLeft, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout heroRight = new LinearLayout(this);
        heroRight.setOrientation(LinearLayout.VERTICAL);
        heroRight.setGravity(Gravity.CENTER);
        TextView big = text("XBOX", 28, Color.WHITE, true);
        big.setLetterSpacing(0.18f);
        TextView small = text("ORIGINAL  •  2001", 9, CYAN, true);
        small.setLetterSpacing(0.16f);
        heroRight.addView(big);
        heroRight.addView(small);
        GradientDrawable badgeBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0x55458BEE, 0x22204D91});
        badgeBg.setCornerRadius(dp(18));
        heroRight.setBackground(badgeBg);
        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(dp(138),
                LinearLayout.LayoutParams.MATCH_PARENT);
        rightParams.setMargins(dp(12), 0, 0, 0);
        hero.addView(heroRight, rightParams);
        screenContent.addView(hero, matchWrap());

        addGap(screenContent, 14);
        addText(screenContent, "QUICK STATUS", 10, MUTED, true);
        addGap(screenContent, 8);
        LinearLayout metrics = new LinearLayout(this);
        metrics.setOrientation(LinearLayout.HORIZONTAL);
        metrics.addView(metricCard("LIBRARY", String.valueOf(games.size()), "games added"),
                new LinearLayout.LayoutParams(0, dp(76), 1f));
        metrics.addView(horizontalGap(8), new LinearLayout.LayoutParams(dp(8), 1));
        metrics.addView(metricCard("TARGET", "30 FPS", "performance goal"),
                new LinearLayout.LayoutParams(0, dp(76), 1f));
        metrics.addView(horizontalGap(8), new LinearLayout.LayoutParams(dp(8), 1));
        metrics.addView(metricCard("NATIVE", "ARM64", "C++20 bridge"),
                new LinearLayout.LayoutParams(0, dp(76), 1f));
        screenContent.addView(metrics, matchWrap());

        addGap(screenContent, 17);
        LinearLayout section = new LinearLayout(this);
        section.setGravity(Gravity.CENTER_VERTICAL);
        section.addView(text("RECENTLY ADDED", 11, TEXT, true),
                new LinearLayout.LayoutParams(0, dp(28), 1f));
        section.addView(actionButton("VIEW ALL", false, () -> showTab("LIBRARY")));
        screenContent.addView(section, matchWrap());
        addGap(screenContent, 7);

        HorizontalScrollView gamesStrip = new HorizontalScrollView(this);
        gamesStrip.setHorizontalScrollBarEnabled(false);
        LinearLayout tiles = new LinearLayout(this);
        tiles.setOrientation(LinearLayout.HORIZONTAL);
        if (games.isEmpty()) {
            tiles.addView(gameTile("YOUR LIBRARY", "No games imported", "ADD A GAME",
                    () -> launchGamePicker(), 0));
            tiles.addView(gameTile("GRAPHICS", "Check device support", "OPEN SETTINGS",
                    () -> showTab("SETTINGS"), 1));
            tiles.addView(gameTile("EMULATOR", "Foundation in progress", "VIEW STATUS",
                    () -> showTab("ABOUT"), 2));
        } else {
            int count = Math.min(games.size(), 8);
            for (int i = games.size() - 1; i >= games.size() - count; i--) {
                GameEntry entry = games.get(i);
                tiles.addView(gameTile(entry.name, entry.formatLabel(), "VIEW DETAILS",
                        () -> showGameDetails(entry), i));
            }
        }
        gamesStrip.addView(tiles);
        screenContent.addView(gamesStrip, matchWrap());

        addGap(screenContent, 15);
        engineStatusText = text("ENGINE STATUS  •  STAGE 3B: X86-32 INTEGER INSTRUCTION EXTENSIONS + VULKAN/OPENGL ES GRAPHICS FOUNDATION. XBOX GAME EXECUTION IS NOT AVAILABLE YET.",
                10, MUTED, false);
        engineStatusText.setPadding(dp(12), dp(10), dp(12), dp(10));
        engineStatusText.setBackground(roundRect(0x55314F7C, dp(9), 0x334C78B8));
        screenContent.addView(engineStatusText, matchWrap());
    }

    private void showLibrary() {
        screenContent.removeAllViews();
        hardwareInfoText = null;
        addText(screenContent, "GAME LIBRARY", 25, TEXT, true);
        addText(screenContent, "Your imported game files are stored as Android document references.",
                12, MUTED, false);
        addGap(screenContent, 13);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(text(games.size() + " ITEM(S)", 10, CYAN, true),
                new LinearLayout.LayoutParams(0, dp(38), 1f));
        toolbar.addView(actionButton("IMPORT GAME", true, this::launchGamePicker));
        toolbar.addView(horizontalGap(8), new LinearLayout.LayoutParams(dp(8), 1));
        toolbar.addView(actionButton("RESCAN", false, this::rescanLibrary));
        screenContent.addView(toolbar, matchWrap());
        addGap(screenContent, 10);

        if (games.isEmpty()) {
            LinearLayout empty = panel();
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(20), dp(28), dp(20), dp(28));
            TextView icon = text("＋", 36, CYAN, true);
            empty.addView(icon);
            addGap(empty, 5);
            empty.addView(text("YOUR LIBRARY IS EMPTY", 14, TEXT, true));
            addGap(empty, 4);
            empty.addView(text("Select an .iso, .xiso or .xbe file to add it here.",
                    11, MUTED, false));
            addGap(empty, 12);
            empty.addView(actionButton("CHOOSE GAME FILE", true, this::launchGamePicker));
            screenContent.addView(empty, matchWrap());
            return;
        }

        for (int i = games.size() - 1; i >= 0; i--) {
            GameEntry entry = games.get(i);
            LinearLayout row = panel();
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));

            LinearLayout cover = new LinearLayout(this);
            cover.setGravity(Gravity.CENTER);
            cover.setOrientation(LinearLayout.VERTICAL);
            cover.setBackground(roundRect(i % 2 == 0 ? 0xFF174A83 : 0xFF263C78,
                    dp(10), 0x665C9AE7));
            TextView coverText = text("X", 25, Color.WHITE, true);
            coverText.setLetterSpacing(0.08f);
            cover.addView(coverText);
            row.addView(cover, new LinearLayout.LayoutParams(dp(52), dp(52)));

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(dp(11), 0, dp(7), 0);
            TextView title = text(entry.name, 13, TEXT, true);
            title.setMaxLines(1);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            info.addView(title);
            info.addView(text(entry.formatLabel() + "  •  " + formatBytes(entry.size),
                    10, MUTED, false));
            info.addView(text("COMPATIBILITY: NOT TESTED  |  CURRENT BUILD DOES NOT RUN GAMES",
                    9, CYAN, true));
            row.addView(info, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(actionButton("DETAILS", false, () -> showGameDetails(entry)));
            LinearLayout.LayoutParams rowParams = matchWrap();
            rowParams.bottomMargin = dp(8);
            screenContent.addView(row, rowParams);
        }
    }

    private void showSettings() {
        screenContent.removeAllViews();
        addText(screenContent, "SYSTEM SETTINGS", 25, TEXT, true);
        addText(screenContent, "Configure the native graphics renderer and inspect the graphics and experimental CPU cores.",
                12, MUTED, false);
        addGap(screenContent, 13);

        LinearLayout graphics = panel();
        graphics.setOrientation(LinearLayout.VERTICAL);
        graphics.setPadding(dp(15), dp(14), dp(15), dp(14));
        graphics.addView(text("GRAPHICS", 12, CYAN, true));
        addGap(graphics, 10);

        Spinner backendSpinner = settingSpinner(new String[]{"Auto Detect", "Vulkan", "OpenGL ES"},
                "backend", "Auto Detect");
        addSetting(graphics, "Graphics backend", backendSpinner,
                "Vulkan is selected only when a compatible device and driver are available.");

        Spinner resolutionSpinner = settingSpinner(new String[]{
                "520p (924 × 520)", "540p (960 × 540)", "720p (1280 × 720)",
                "900p (1600 × 900)", "1080p (1920 × 1080)",
                "1440p (2560 × 1440)", "4K UHD (3840 × 2160)"},
                "resolution", "520p (924 × 520)");
        addSetting(graphics, "Internal resolution", resolutionSpinner,
                "The native renderer draws to an offscreen target at this resolution, then scales it to the display. 520p is recommended on 4 GB devices; 4K needs substantially more GPU memory.");

        Spinner fpsSpinner = settingSpinner(new String[]{"15 FPS", "20 FPS", "25 FPS", "30 FPS", "60 FPS", "Native"},
                "fps", "30 FPS");
        addSetting(graphics, "Frame limiter", fpsSpinner,
                "Limits the diagnostic renderer loop; actual presentation timing remains driver/display dependent.");

        Spinner profileSpinner = settingSpinner(new String[]{"Low End", "Balanced", "High", "Ultra"},
                "profile", "Low End");
        addSetting(graphics, "Performance profile", profileSpinner,
                "Low End is the suggested initial profile for 4 GB RAM devices.");

        addGap(graphics, 10);
        graphics.addView(actionButton("SAVE GRAPHICS SETTINGS", true, () -> {
            getPreferences(MODE_PRIVATE).edit()
                    .putString("backend", String.valueOf(backendSpinner.getSelectedItem()))
                    .putString("resolution", String.valueOf(resolutionSpinner.getSelectedItem()))
                    .putString("fps", String.valueOf(fpsSpinner.getSelectedItem()))
                    .putString("profile", String.valueOf(profileSpinner.getSelectedItem()))
                    .apply();
            toast("Graphics settings saved.");
        }));
        addGap(graphics, 8);
        graphics.addView(actionButton("RUN NATIVE GRAPHICS TEST", false, () -> {
            String backend = String.valueOf(backendSpinner.getSelectedItem());
            String fps = String.valueOf(fpsSpinner.getSelectedItem());
            getPreferences(MODE_PRIVATE).edit()
                    .putString("backend", backend)
                    .putString("resolution", String.valueOf(resolutionSpinner.getSelectedItem()))
                    .putString("fps", fps)
                    .putString("profile", String.valueOf(profileSpinner.getSelectedItem()))
                    .apply();
            launchRenderTest(backend, fps, String.valueOf(resolutionSpinner.getSelectedItem()));
        }));
        screenContent.addView(graphics, matchWrap());

        addGap(screenContent, 12);
        LinearLayout system = panel();
        system.setOrientation(LinearLayout.VERTICAL);
        system.setPadding(dp(15), dp(14), dp(15), dp(14));
        system.addView(text("DEVICE & GRAPHICS CAPABILITIES", 12, CYAN, true));
        addGap(system, 8);
        hardwareInfoText = text(hardwareReport, 10, TEXT, false);
        hardwareInfoText.setLineSpacing(dp(3), 1f);
        system.addView(hardwareInfoText, matchWrap());
        addGap(system, 9);
        system.addView(actionButton("REFRESH DEVICE INFO", false, this::refreshHardwareInfo));
        addGap(system, 10);
        system.addView(text("VULKAN DEVICE QUERY", 10, MUTED, true));
        TextView vkInfo = text(vulkanReport, 10, TEXT, false);
        vkInfo.setLineSpacing(dp(3), 1f);
        system.addView(vkInfo, matchWrap());
        addGap(system, 8);
        system.addView(actionButton("RUN NATIVE SELF-TEST", false, () -> {
            boolean passed = NativeBridge.runSelfTest();
            new AlertDialog.Builder(this)
                    .setTitle("Native bridge self-test")
                    .setMessage(passed
                            ? "PASS: ARM64 native library loaded and returned a 64-bit result.\n\nThis does not test Xbox CPU/GPU emulation."
                            : "FAILED: native library was not loaded or the native check failed.")
                    .setPositiveButton("OK", null)
                    .show();
        }));
        screenContent.addView(system, matchWrap());

        addGap(screenContent, 12);
        LinearLayout cpuPanel = panel();
        cpuPanel.setOrientation(LinearLayout.VERTICAL);
        cpuPanel.setPadding(dp(15), dp(14), dp(15), dp(14));
        cpuPanel.addView(text("EXPERIMENTAL X86-32 CPU CORE", 12, CYAN, true));
        addGap(cpuPanel, 8);
        cpuPanel.addView(text(NativeBridge.getCpuCoreInfo(), 10, TEXT, false));
        addGap(cpuPanel, 8);
        cpuPanel.addView(text("Experimental x86-32 interpreter: integer arithmetic, rotate/shift, multiply/divide, string/REP, bit operations, conditional instructions and an x87 precision/exception foundation. Binary80 arithmetic is still host-long-double limited; full #MF vector delivery, MMX/SSE, complete Pentium III behavior, XBE boot and Xbox game execution are not implemented yet.",
                10, MUTED, false));
        addGap(cpuPanel, 10);
        cpuPanel.addView(actionButton("RUN X86 INTERPRETER SELF-TEST", true, () -> {
            String result = NativeBridge.runCpuCoreSelfTest();
            new AlertDialog.Builder(this)
                    .setTitle("x86 interpreter self-test")
                    .setMessage(result)
                    .setPositiveButton("OK", null)
                    .show();
        }));
        addGap(cpuPanel, 8);
        cpuPanel.addView(actionButton("RUN EXTENDED INTEGER SELF-TEST", false, () -> {
            String result = NativeBridge.runCpuExtendedSelfTest();
            new AlertDialog.Builder(this)
                    .setTitle("x86 extended integer self-test")
                    .setMessage(result)
                    .setPositiveButton("OK", null)
                    .show();
        }));
        addGap(cpuPanel, 8);
        cpuPanel.addView(actionButton("RUN STRING / REP SELF-TEST", false, () -> {
            String result = NativeBridge.runCpuStringSelfTest();
            new AlertDialog.Builder(this)
                    .setTitle("x86 string / REP self-test")
                    .setMessage(result)
                    .setPositiveButton("OK", null)
                    .show();
        }));
        addGap(cpuPanel, 8);
        cpuPanel.addView(actionButton("RUN BIT / CONDITIONAL SELF-TEST", false, () -> {
            String result = NativeBridge.runCpuBitOpsSelfTest();
            new AlertDialog.Builder(this)
                    .setTitle("x86 Stage 3D self-test")
                    .setMessage(result)
                    .setPositiveButton("OK", null)
                    .show();
        }));
        addGap(cpuPanel, 8);
        cpuPanel.addView(actionButton("RUN X87 FPU SELF-TEST", false, () -> {
            String result = NativeBridge.runCpuX87SelfTest();
            new AlertDialog.Builder(this)
                    .setTitle("x87 FPU self-test")
                    .setMessage(result)
                    .setPositiveButton("OK", null)
                    .show();
        }));
        addGap(cpuPanel, 8);
        cpuPanel.addView(actionButton("RUN X87 PRECISION / EXCEPTION TEST", false, () -> {
            String result = NativeBridge.runCpuX87PrecisionSelfTest();
            new AlertDialog.Builder(this)
                    .setTitle("x87 precision and exception self-test")
                    .setMessage(result)
                    .setPositiveButton("OK", null)
                    .show();
        }));
        screenContent.addView(cpuPanel, matchWrap());
    }

    private void showAbout() {
        screenContent.removeAllViews();
        addText(screenContent, "ABOUT OGX MOBILE", 25, TEXT, true);
        addText(screenContent, "Original Xbox emulator project for Android ARM64.",
                12, MUTED, false);
        addGap(screenContent, 14);
        LinearLayout card = panel();
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.addView(text("STAGE 3F — X86 INTEGER AND X87 PRECISION / EXCEPTION FOUNDATION", 13, CYAN, true));
        addGap(card, 8);
        card.addView(text(NativeBridge.getBuildInfo(), 11, TEXT, false));
        addGap(card, 12);
        card.addView(text("IMPLEMENTED IN THIS BUILD", 10, MUTED, true));
        addBullet(card, "Landscape dashboard and tab navigation");
        addBullet(card, "Game file import through Android Storage Access Framework");
        addBullet(card, "Local game library metadata and remove/rescan actions");
        addBullet(card, "Vulkan instance, Android surface, swapchain and graphics pipeline");
        addBullet(card, "OpenGL ES 3.x EGL context and GLSL diagnostic triangle");
        addBullet(card, "Native render thread, frame pacing and renderer status reporting");
        addBullet(card, "C++20 JNI bridge and ARM64 build configuration");
        addBullet(card, "Initial x86-32 interpreter subset: MOV, integer ALU, flags, ModRM/SIB, stack, branches and HLT");
        addBullet(card, "Group-2 ROL/ROR/RCL/RCR and SHL/SHR/SAR, including immediate, one and CL counts");
        addBullet(card, "Group-3 MUL/IMUL/DIV/IDIV with checked divide faults");
        addBullet(card, "MOVS/STOS/LODS/CMPS/SCAS byte, word and dword forms");
        addBullet(card, "BT/BTS/BTR/BTC, BSF/BSR, BSWAP, SETcc/CMOVcc, SHLD/SHRD and extended IMUL");
        addBullet(card, "REP/REPE/REPNE, DF-aware index updates, ES destination and source segment overrides");
        addBullet(card, "Bounded guest-memory reads/writes with explicit memory-fault results");
        addBullet(card, "Initial x87 stack with 80-bit extended load/store, arithmetic and compare subset");
        addBullet(card, "x87 TOP/tag/control/status words and initial stack/divide exception flags");
        addGap(card, 12);
        card.addView(text("NOT IMPLEMENTED YET", 10, MUTED, true));
        addBullet(card, "MMX/SSE/SSE2, full x87 instruction set and deterministic soft-float exception/rounding semantics");
        addBullet(card, "ARM64 dynamic recompiler (JIT), 16-bit address-size mode, paging, interrupt and exception delivery");
        addBullet(card, "Xbox kernel compatibility, XBE execution and Xbox guest memory map");
        addBullet(card, "NV2A/Direct3D translation, MCPX audio and in-game rendering");
        addGap(card, 10);
        card.addView(text("Imported game files are only listed in the library. The CPU interpreter subset is not connected to an XBE loader; Playable status is never inferred from a successful import.",
                11, TEXT, false));
        screenContent.addView(card, matchWrap());
    }

    private void addBullet(LinearLayout parent, String value) {
        TextView bullet = text("•  " + value, 11, TEXT, false);
        bullet.setPadding(0, dp(4), 0, dp(4));
        parent.addView(bullet, matchWrap());
    }

    private LinearLayout metricCard(String label, String value, String description) {
        LinearLayout card = panel();
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(9), dp(12), dp(7));
        card.addView(text(label, 9, MUTED, true));
        card.addView(text(value, 18, TEXT, true));
        card.addView(text(description, 9, CYAN, false));
        return card;
    }

    private View gameTile(String title, String sub, String action, Runnable click, int seed) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(13), dp(12), dp(13), dp(12));
        int[][] palettes = {
                {0xFF164C8D, 0xFF101B43}, {0xFF1B667A, 0xFF122B50},
                {0xFF443C85, 0xFF15264D}, {0xFF255C76, 0xFF142344}
        };
        int[] colors = palettes[Math.abs(seed) % palettes.length];
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        bg.setCornerRadius(dp(13));
        bg.setStroke(dp(1), 0x555C9DEB);
        tile.setBackground(bg);
        TextView tileMark = text("OGX  /  XBOX", 9, 0xFFB7D9FF, true);
        tileMark.setLetterSpacing(0.11f);
        tile.addView(tileMark);
        View spacer = new View(this);
        tile.addView(spacer, new LinearLayout.LayoutParams(1, dp(21)));
        TextView titleView = text(title, 14, Color.WHITE, true);
        titleView.setMaxLines(2);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tile.addView(titleView);
        TextView subView = text(sub, 10, 0xFFCDDEF5, false);
        subView.setMaxLines(1);
        subView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tile.addView(subView);
        View gap = new View(this);
        tile.addView(gap, new LinearLayout.LayoutParams(1, dp(12)));
        TextView btn = actionButton(action, false, click);
        btn.setTextSize(9);
        tile.addView(btn);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(205), dp(155));
        lp.setMargins(0, 0, dp(9), 0);
        tile.setLayoutParams(lp);
        return tile;
    }

    private Spinner settingSpinner(String[] options, String key, String defaultValue) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, Arrays.asList(options));
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        String saved = getPreferences(MODE_PRIVATE).getString(key, defaultValue);
        int selected = Arrays.asList(options).indexOf(saved);
        spinner.setSelection(Math.max(0, selected));
        spinner.setPadding(dp(8), dp(3), dp(8), dp(3));
        return spinner;
    }

    private void addSetting(LinearLayout parent, String label, Spinner spinner, String description) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        TextView labelView = text(label, 11, TEXT, true);
        row.addView(labelView);
        LinearLayout controlRow = new LinearLayout(this);
        controlRow.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable spinnerBg = roundRect(0xFF101F3A, dp(8), 0x55527DBB);
        spinner.setBackground(spinnerBg);
        controlRow.addView(spinner, new LinearLayout.LayoutParams(0, dp(44), 1f));
        row.addView(controlRow);
        TextView desc = text(description, 9, MUTED, false);
        row.addView(desc);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = dp(10);
        parent.addView(row, lp);
    }

    private void refreshHardwareInfo() {
        if (hardwareInfoText != null) hardwareInfoText.setText("Checking device…");
        worker.execute(() -> {
            String report = collectHardwareReport();
            String vk = NativeBridge.getVulkanDeviceInfo();
            runOnUiThread(() -> {
                hardwareReport = report;
                vulkanReport = vk;
                if (hardwareInfoText != null) hardwareInfoText.setText(hardwareReport);
                if (activeTab.equals("SETTINGS")) showSettings();
            });
        });
    }

    private String collectHardwareReport() {
        StringBuilder out = new StringBuilder();
        out.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        out.append("Android: ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        out.append("ABI: ").append(Arrays.toString(Build.SUPPORTED_ABIS)).append('\n');

        ActivityManager manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        if (manager != null) {
            ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(memory);
            out.append("Total RAM: ").append(formatBytes(memory.totalMem)).append('\n');
            out.append("Available RAM: ").append(formatBytes(memory.availMem)).append('\n');
            out.append("Low-memory device: ").append(memory.lowMemory ? "Yes" : "No").append('\n');
            ConfigurationInfo config = manager.getDeviceConfigurationInfo();
            int gl = config != null ? config.reqGlEsVersion : 0;
            out.append("Advertised OpenGL ES: ")
                    .append((gl >>> 16) & 0xFFFF).append('.')
                    .append(gl & 0xFFFF).append('\n');
        }

        PackageManager pm = getPackageManager();
        boolean vkLevel = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL);
        boolean vkVersion = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION);
        out.append("Vulkan feature level advertised: ").append(vkLevel ? "Yes" : "No").append('\n');
        out.append("Vulkan version feature advertised: ").append(vkVersion ? "Yes" : "No").append('\n');
        out.append("Native library: ").append(NativeBridge.isLoaded() ? "Loaded" : "Not loaded");
        return out.toString();
    }

    private void launchRenderTest(String backend, String fps, String resolution) {
        Intent intent = new Intent(this, RenderTestActivity.class);
        intent.putExtra("backend", backend);
        intent.putExtra("fps", fps);
        intent.putExtra("resolution", resolution);
        startActivity(intent);
    }

    private void launchGamePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQUEST_IMPORT_GAME);
        } catch (Exception error) {
            toast("File picker could not be opened: " + error.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMPORT_GAME || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        try {
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            getContentResolver().takePersistableUriPermission(uri, flags & Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
            // Some document providers grant only temporary access. The URI is still added for this session.
        }

        FileMetadata metadata = readMetadata(uri);
        for (GameEntry item : games) {
            if (item.uri.equals(uri.toString())) {
                toast("This file is already in your library.");
                showTab("LIBRARY");
                return;
            }
        }
        GameEntry entry = new GameEntry(metadata.name, uri.toString(), metadata.size, System.currentTimeMillis());
        games.add(entry);
        saveGames();
        toast("Added to library. Game execution is not implemented yet.");
        showTab("LIBRARY");
    }

    private FileMetadata readMetadata(Uri uri) {
        String name = "Imported Xbox file";
        long size = -1;
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE},
                    null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex);
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex);
            }
        } catch (Exception ignored) {
            // Keep fallback metadata when a provider cannot expose file details.
        } finally {
            if (cursor != null) cursor.close();
        }
        return new FileMetadata(name, size);
    }

    private void showGameDetails(GameEntry entry) {
        String extension = entry.formatLabel();
        String message = "File: " + entry.name
                + "\nFormat: " + extension
                + "\nSize: " + formatBytes(entry.size)
                + "\nAdded: " + entry.addedAt
                + "\n\nCompatibility: NOT TESTED"
                + "\n\nThe current build can register and retain this file reference, but it cannot boot or execute Xbox games yet.";
        new AlertDialog.Builder(this)
                .setTitle(entry.name)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .setNeutralButton("REMOVE", (dialog, which) -> removeGame(entry))
                .show();
    }

    private void removeGame(GameEntry entry) {
        games.remove(entry);
        saveGames();
        try {
            Uri uri = Uri.parse(entry.uri);
            getContentResolver().releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
            // Provider may not support persistable permission release.
        }
        toast("Removed from library.");
        showTab("LIBRARY");
    }

    private void rescanLibrary() {
        int accessible = 0;
        int missing = 0;
        for (GameEntry game : games) {
            try (android.os.ParcelFileDescriptor ignored = getContentResolver()
                    .openFileDescriptor(Uri.parse(game.uri), "r")) {
                accessible++;
            } catch (Exception error) {
                missing++;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Library scan complete")
                .setMessage("Readable file references: " + accessible + "\nUnavailable references: " + missing
                        + "\n\nThis scan checks storage access only. It does not validate Xbox game compatibility.")
                .setPositiveButton("OK", null)
                .show();
    }

    private void loadGames() {
        String raw = getPreferences(MODE_PRIVATE).getString(PREF_GAMES, "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.getJSONObject(i);
                games.add(new GameEntry(
                        object.optString("name", "Imported Xbox file"),
                        object.optString("uri", ""),
                        object.optLong("size", -1),
                        object.optLong("added", System.currentTimeMillis())));
            }
        } catch (JSONException ignored) {
            games.clear();
        }
    }

    private void saveGames() {
        JSONArray array = new JSONArray();
        for (GameEntry game : games) {
            JSONObject object = new JSONObject();
            try {
                object.put("name", game.name);
                object.put("uri", game.uri);
                object.put("size", game.size);
                object.put("added", game.added);
                array.put(object);
            } catch (JSONException ignored) {
                // A single malformed row must not stop saving the rest of the library.
            }
        }
        getPreferences(MODE_PRIVATE).edit().putString(PREF_GAMES, array.toString()).apply();
    }

    private LinearLayout panel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setBackground(roundRect(PANEL, dp(13), 0x334C78B8));
        return panel;
    }

    private TextView actionButton(String label, boolean primary, Runnable action) {
        TextView button = new TextView(this);
        button.setText(label);
        button.setTextColor(Color.WHITE);
        button.setTextSize(10);
        button.setGravity(Gravity.CENTER);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        button.setLetterSpacing(0.06f);
        button.setPadding(dp(13), dp(10), dp(13), dp(10));
        GradientDrawable bg = primary
                ? new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{Color.rgb(43, 135, 246), Color.rgb(40, 91, 202)})
                : roundRect(0xFF172B4B, dp(9), 0x885A91D3);
        bg.setCornerRadius(dp(9));
        button.setBackground(bg);
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private TextView pill(String label, int background, int foreground) {
        TextView view = text(label, 9, foreground, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(11), 0, dp(11), 0);
        view.setBackground(roundRect(background, dp(20), 0x55519EE8));
        return view;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif",
                bold ? Typeface.BOLD : Typeface.NORMAL));
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private void addText(LinearLayout parent, String value, int size, int color, boolean bold) {
        parent.addView(text(value, size, color, bold), matchWrap());
    }

    private void addGap(LinearLayout parent, int heightDp) {
        parent.addView(new View(this), new LinearLayout.LayoutParams(1, dp(heightDp)));
    }

    private View horizontalGap(int widthDp) {
        return new View(this);
    }

    private GradientDrawable roundRect(int color, int radiusDp, int strokeColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) bg.setStroke(dp(1), strokeColor);
        return bg;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String formatBytes(long bytes) {
        if (bytes < 0) return "Size unknown";
        if (bytes < 1024) return bytes + " B";
        double value = bytes;
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int unit = 0;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        return String.format(Locale.US, "%.1f %s", value, units[unit]);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (backgroundView != null) backgroundView.setAnimating(true);
    }

    @Override
    protected void onStop() {
        if (backgroundView != null) backgroundView.setAnimating(false);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.onDestroy();
    }

    private static final class FileMetadata {
        final String name;
        final long size;
        FileMetadata(String name, long size) {
            this.name = name;
            this.size = size;
        }
    }

    private static final class GameEntry {
        final String name;
        final String uri;
        final long size;
        final long added;
        final String addedAt;

        GameEntry(String name, String uri, long size, long added) {
            this.name = name == null || name.trim().isEmpty() ? "Imported Xbox file" : name;
            this.uri = uri == null ? "" : uri;
            this.size = size;
            this.added = added;
            this.addedAt = android.text.format.DateFormat.format("yyyy-MM-dd HH:mm", added).toString();
        }

        String formatLabel() {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".xiso")) return "XISO IMAGE";
            if (lower.endsWith(".iso")) return "ISO IMAGE";
            if (lower.endsWith(".xbe")) return "XBE EXECUTABLE";
            return "UNKNOWN FILE TYPE";
        }
    }

    /** Lightweight animated gradient background for the console-inspired dashboard. */
    private static final class AuroraBackgroundView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean animating = true;

        AuroraBackgroundView(Activity context) {
            super(context);
            setWillNotDraw(false);
        }

        void setAnimating(boolean enabled) {
            animating = enabled;
            if (enabled) postInvalidateOnAnimation();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();
            paint.setShader(new LinearGradient(0, 0, width, height,
                    new int[]{Color.rgb(7, 13, 29), Color.rgb(12, 28, 57), Color.rgb(5, 10, 25)},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, width, height, paint);
            paint.setShader(null);

            float phase = (SystemClock.uptimeMillis() % 12000L) / 12000f;
            float x1 = width * (0.72f + 0.08f * (float) Math.sin(phase * Math.PI * 2));
            float y1 = height * 0.28f;
            paint.setShader(new RadialGradient(x1, y1, Math.max(width, height) * 0.70f,
                    new int[]{0x443A8DFF, 0x113A8DFF, 0x003A8DFF},
                    new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, width, height, paint);
            paint.setShader(null);

            paint.setColor(0x123E9CEB);
            paint.setStrokeWidth(1f);
            float baseline = height * 0.78f;
            for (int i = 0; i < 8; i++) {
                float y = baseline + i * dpStatic(getContext(), 18);
                canvas.drawLine(width * 0.50f, y, width, y, paint);
            }
            paint.setColor(0x0D8CCBFF);
            canvas.drawLine(width * 0.58f, 0, width * 0.93f, height, paint);

            if (animating) postInvalidateDelayed(70);
        }

        private static float dpStatic(Activity context, int value) {
            return value * context.getResources().getDisplayMetrics().density;
        }
    }
}
