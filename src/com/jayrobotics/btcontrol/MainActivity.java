package com.jayrobotics.btcontrol;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothSocket;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.InputType;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.Locale;
import java.util.UUID;

public class MainActivity extends Activity implements SensorEventListener {

    // ---------- theme ----------
    static final int C_BG = 0xFF0D0D0D, C_CARD = 0xFF1C1C1C, C_CARD2 = 0xFF2A2A2A,
            C_GOLD = 0xFFE8B931, C_GOLD_D = 0xFFA77D1E, C_TXT = 0xFFF2F2F2, C_MUTED = 0xFF9A9A9A,
            C_RED = 0xFFD84343, C_GREEN = 0xFF3CC46B, C_RX = 0xFF8EE6A8;

    // ---------- bluetooth UUIDs ----------
    static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    static final UUID NUS_SVC = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e");
    static final UUID NUS_RX = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e");
    static final UUID NUS_TX = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e");
    static final UUID HM_SVC = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb");
    static final UUID HM_CH = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb");

    // ---------- keys ----------
    static final String[] KEY_NAMES = {"Forward", "Backward", "Left", "Right", "Stop",
            "Extra 1", "Extra 2", "Extra 3", "Extra 4", "Extra 5", "Extra 6"};
    static final String[] KEY_DEF = {"a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k"};
    static final int K_FWD = 0, K_BACK = 1, K_LEFT = 2, K_RIGHT = 3, K_STOP = 4, NKEYS = 11;
    static final String DEF_VOICE = "[[\"move forward\",\"a\"],[\"go forward\",\"a\"],[\"forward\",\"a\"],"
            + "[\"move backward\",\"b\"],[\"go back\",\"b\"],[\"backward\",\"b\"],"
            + "[\"turn left\",\"c\"],[\"left\",\"c\"],[\"turn right\",\"d\"],[\"right\",\"d\"],[\"stop\",\"e\"]]";
    static final String[] LANG_CODES = {"en-IN", "en-US", "en-GB", "ta-IN", "hi-IN"};
    static final String[] LANG_NAMES = {"English (India)", "English (US)", "English (UK)", "Tamil", "Hindi"};
    static final String[] LE_NAMES = {"None", "\\n  (newline / LF)", "\\r\\n  (CR + LF)", "\\r  (CR)"};
    static final String[] LE_VALS = {"", "\n", "\r\n", "\r"};

    static final int RQ_BT = 11, RQ_MIC = 12, RQ_EN = 13, RQ_VOICE = 14;

    SharedPreferences sp;
    final Handler ui = new Handler(Looper.getMainLooper());
    HandlerThread writerThread;
    Handler writer;
    BluetoothAdapter bt;

    // ---------- UI ----------
    FrameLayout content;
    LinearLayout tabBar;
    TextView[] tabs = new TextView[4];
    View[] pages = new View[4];
    int curTab = 0;
    boolean inSettings = false;
    TextView statusTv, connBtn;
    View statusDot;

    // ---------- connection ----------
    int connType = 0; // 0 none, 1 classic, 2 BLE
    boolean connecting = false;
    int connGen = 0;
    String connName = "";
    volatile BluetoothSocket socket;
    volatile OutputStream out;
    BluetoothGatt gatt;
    BluetoothGattCharacteristic wChar;
    final LinkedList<byte[]> bleQ = new LinkedList<byte[]>();
    boolean bleBusy = false;
    long bleT = 0;
    int bleFails = 0;

    // ---------- connect dialog ----------
    AlertDialog dlg;
    boolean dlgClassic = true;
    final ArrayList<BluetoothDevice> dlgDevs = new ArrayList<BluetoothDevice>();
    final ArrayList<String> dlgLabels = new ArrayList<String>();
    ArrayAdapter<String> dlgAdapter;
    TextView dlgInfo, dlgAction, dlgBtnC, dlgBtnL;
    boolean scanning = false;

    // ---------- terminal ----------
    final SpannableStringBuilder logBuf = new SpannableStringBuilder();
    TextView termLog;
    ScrollView termScroll;

    // ---------- voice ----------
    SpeechRecognizer sr;
    boolean voiceWanted = false;
    TextView micBtn, voiceState, heardTv, sentTv;

    // ---------- tilt ----------
    SensorManager sensorMgr;
    Sensor accel;
    boolean tiltOn = false;
    final float[] g = new float[3];
    boolean gInit = false;
    int calCount = 0;
    boolean needCal = false;
    float calF = 0, calR = 0;
    int lastTiltCmd = -1;
    TiltView tiltView;
    TextView tiltCmdTv, tiltBtn;

    // ---------- settings editors ----------
    EditText[] setLetter = new EditText[NKEYS];
    EditText[] setLabel = new EditText[NKEYS];
    LinearLayout voiceRowsBox;
    final ArrayList<EditText[]> voiceRows = new ArrayList<EditText[]>();

    long lastToast = 0;

    // =====================================================================
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("jrc", MODE_PRIVATE);
        BluetoothManager bm = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        bt = bm != null ? bm.getAdapter() : null;
        writerThread = new HandlerThread("bt-writer");
        writerThread.start();
        writer = new Handler(writerThread.getLooper());
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(C_BG);
        getWindow().setNavigationBarColor(0xFF141414);
        sensorMgr = (SensorManager) getSystemService(SENSOR_SERVICE);
        accel = sensorMgr != null ? sensorMgr.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) : null;
        buildUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopTilt(true);
        stopVoice();
    }

    @Override
    protected void onDestroy() {
        stopScan();
        disconnect(null);
        if (sr != null) try { sr.destroy(); } catch (Exception e) { }
        writerThread.quit();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (inSettings) { closeSettings(); return; }
        super.onBackPressed();
    }

    // =====================================================================
    // helpers
    int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    LinearLayout vbox() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }

    LinearLayout hbox() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); return l; }

    LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    LinearLayout.LayoutParams lp(int w, int h, float wt) { return new LinearLayout.LayoutParams(w, h, wt); }

    LinearLayout.LayoutParams lpm(int w, int h, float wt, int l, int t, int r, int bm) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, wt);
        p.setMargins(l, t, r, bm);
        return p;
    }

    static final int MP = ViewGroup.LayoutParams.MATCH_PARENT, WC = ViewGroup.LayoutParams.WRAP_CONTENT;

    TextView tv(String t, float size, int color) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(size);
        v.setTextColor(color);
        return v;
    }

    TextView title(String t) {
        TextView v = tv(t, 21, C_GOLD);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    GradientDrawable round(int c, int r) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(c);
        d.setCornerRadius(r);
        return d;
    }

    GradientDrawable roundStroke(int c, int r, int stroke) {
        GradientDrawable d = round(c, r);
        d.setStroke(dp(1.5f), stroke);
        return d;
    }

    int mix(int a, int b, float f) {
        return Color.rgb((int) (Color.red(a) * (1 - f) + Color.red(b) * f),
                (int) (Color.green(a) * (1 - f) + Color.green(b) * f),
                (int) (Color.blue(a) * (1 - f) + Color.blue(b) * f));
    }

    StateListDrawable sel(int c, int r) {
        StateListDrawable s = new StateListDrawable();
        int pressed = (c == C_GOLD || c == C_RED || c == C_GREEN) ? mix(c, 0xFF000000, 0.3f) : mix(c, C_GOLD, 0.4f);
        s.addState(new int[]{android.R.attr.state_pressed}, round(pressed, r));
        s.addState(new int[]{}, round(c, r));
        return s;
    }

    TextView btn(String t, int bg, int fg, float size) {
        TextView v = tv(t, size, fg);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(14), dp(10), dp(14), dp(10));
        v.setClickable(true);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setBackground(sel(bg, dp(12)));
        return v;
    }

    EditText edit(String val, String hint) {
        EditText e = new EditText(this);
        e.setText(val);
        e.setHint(hint);
        e.setTextColor(C_TXT);
        e.setHintTextColor(0xFF666666);
        e.setTextSize(15);
        e.setSingleLine(true);
        e.setBackground(roundStroke(C_CARD2, dp(8), 0xFF3A3A3A));
        e.setPadding(dp(10), dp(8), dp(10), dp(8));
        return e;
    }

    Switch sw(String t, boolean checked) {
        Switch s = new Switch(this);
        s.setText(t);
        s.setTextColor(C_TXT);
        s.setTextSize(14);
        s.setChecked(checked);
        s.setPadding(0, dp(8), 0, dp(8));
        return s;
    }

    View card(View inner) {
        inner.setBackground(round(C_CARD, dp(14)));
        inner.setPadding(dp(14), dp(12), dp(14), dp(12));
        return inner;
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    void toastOnce(String s) {
        long n = SystemClock.uptimeMillis();
        if (n - lastToast > 2500) { lastToast = n; toast(s); }
    }

    String letter(int i) { return sp.getString("kL" + i, KEY_DEF[i]); }

    String label(int i) { return i < 5 ? KEY_NAMES[i] : sp.getString("kN" + i, "F" + (i - 4)); }

    String lineEnd() {
        int i = sp.getInt("lineEnd", 1);
        return (i >= 0 && i < LE_VALS.length) ? LE_VALS[i] : "\n";
    }

    String lang() { return sp.getString("lang", "en-IN"); }

    static String vis(String s) { return s.replace("\r", "\\r").replace("\n", "\\n"); }

    static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("\\p{Punct}", " ").replaceAll("\\s+", " ").trim();
    }

    boolean has(String perm) {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    String devName(BluetoothDevice d) {
        String n = null;
        try { n = d.getName(); } catch (SecurityException e) { }
        return (n == null || n.length() == 0) ? "(no name)" : n;
    }

    // =====================================================================
    // main UI
    void buildUi() {
        LinearLayout root = vbox();
        root.setBackgroundColor(C_BG);

        LinearLayout head = hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(12), dp(10), dp(6));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.header);
        logo.setAdjustViewBounds(true);
        logo.setScaleType(ImageView.ScaleType.FIT_START);
        head.addView(logo, lp(0, dp(42), 1));
        TextView gear = btn("⚙", C_CARD, C_GOLD, 22);
        gear.setPadding(dp(12), dp(4), dp(12), dp(4));
        gear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openSettings(); }
        });
        head.addView(gear, lp(WC, dp(44)));
        root.addView(head, lp(MP, WC));

        LinearLayout st = hbox();
        st.setGravity(Gravity.CENTER_VERTICAL);
        st.setPadding(dp(14), dp(4), dp(10), dp(10));
        statusDot = new View(this);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(C_RED);
        statusDot.setBackground(dot);
        st.addView(statusDot, lp(dp(12), dp(12)));
        statusTv = tv("Not connected", 14, C_MUTED);
        statusTv.setPadding(dp(8), 0, dp(8), 0);
        statusTv.setSingleLine(true);
        st.addView(statusTv, lp(0, WC, 1));
        connBtn = btn("CONNECT", C_GOLD, 0xFF111111, 14);
        connBtn.setPadding(dp(18), dp(8), dp(18), dp(8));
        connBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (connType != 0 || connecting) disconnect("Disconnected");
                else startConnectFlow(false);
            }
        });
        st.addView(connBtn, lp(WC, WC));
        root.addView(st, lp(MP, WC));

        View line = new View(this);
        line.setBackgroundColor(C_GOLD_D);
        root.addView(line, lp(MP, dp(1)));

        content = new FrameLayout(this);
        root.addView(content, lp(MP, 0, 1));

        tabBar = hbox();
        tabBar.setBackgroundColor(0xFF141414);
        String[] tl = {"🎤\nVoice", "⌨\nTerminal", "✈\nTilt", "✚\nKeys"};
        for (int i = 0; i < 4; i++) {
            TextView t = tv(tl[i], 13, C_MUTED);
            t.setGravity(Gravity.CENTER);
            t.setClickable(true);
            final int idx = i;
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showTab(idx); }
            });
            tabs[i] = t;
            tabBar.addView(t, lp(0, dp(62), 1));
        }
        root.addView(tabBar, lp(MP, WC));
        setContentView(root);
        buildPages();
        showTab(0);
    }

    void buildPages() {
        pages[0] = buildVoice();
        pages[1] = buildTerminal();
        pages[2] = buildTilt();
        pages[3] = buildKeys();
    }

    void showTab(int i) {
        if (curTab == 2 && i != 2) stopTilt(true);
        if (curTab == 0 && i != 0) stopVoice();
        curTab = i;
        content.removeAllViews();
        content.addView(pages[i], new FrameLayout.LayoutParams(MP, MP));
        for (int k = 0; k < 4; k++) {
            tabs[k].setTextColor(k == i ? C_GOLD : C_MUTED);
            tabs[k].setTypeface(k == i ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            tabs[k].setBackgroundColor(k == i ? 0xFF221C0C : 0);
        }
        if (i == 1) scrollLog();
    }

    // =====================================================================
    // VOICE page
    View buildVoice() {
        ScrollView sv = new ScrollView(this);
        LinearLayout v = vbox();
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setPadding(dp(16), dp(16), dp(16), dp(24));
        sv.addView(v);
        v.addView(title("Voice Control"));
        TextView h = tv("Tap the mic and say a command, e.g. “move forward”", 14, C_MUTED);
        h.setGravity(Gravity.CENTER);
        v.addView(h, lpm(MP, WC, 0, 0, dp(4), 0, 0));

        micBtn = tv("🎤", 64, 0xFF111111);
        micBtn.setGravity(Gravity.CENTER);
        micBtn.setClickable(true);
        setMicLook(false);
        micBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { toggleVoice(); }
        });
        v.addView(micBtn, lpm(dp(170), dp(170), 0, 0, dp(26), 0, dp(10)));

        voiceState = tv("Tap to speak", 16, C_TXT);
        voiceState.setGravity(Gravity.CENTER);
        v.addView(voiceState, lpm(MP, WC, 0, 0, dp(6), 0, 0));
        heardTv = tv("", 22, C_GOLD);
        heardTv.setGravity(Gravity.CENTER);
        heardTv.setTypeface(Typeface.DEFAULT_BOLD);
        v.addView(heardTv, lpm(MP, WC, 0, 0, dp(10), 0, 0));
        sentTv = tv("", 16, C_GREEN);
        sentTv.setGravity(Gravity.CENTER);
        v.addView(sentTv, lpm(MP, WC, 0, 0, dp(4), 0, dp(10)));

        Switch cont = sw("Continuous listening (hands-free, keeps listening after each command)",
                sp.getBoolean("continuous", false));
        cont.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean c) { sp.edit().putBoolean("continuous", c).apply(); }
        });
        v.addView(cont, lp(MP, WC));

        TextView stop = btn("■  STOP  (" + letter(K_STOP) + ")", C_RED, 0xFFFFFFFF, 18);
        stop.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { send(letter(K_STOP)); }
        });
        v.addView(stop, lpm(MP, dp(56), 0, 0, dp(10), 0, dp(14)));

        LinearLayout c = vbox();
        TextView ct = tv("Voice commands", 16, C_GOLD);
        ct.setTypeface(Typeface.DEFAULT_BOLD);
        c.addView(ct);
        StringBuilder sb = new StringBuilder();
        try {
            JSONArray a = new JSONArray(sp.getString("voice", DEF_VOICE));
            for (int i = 0; i < a.length(); i++) {
                JSONArray p = a.getJSONArray(i);
                sb.append("“").append(p.getString(0)).append("”  →  ").append(p.getString(1)).append('\n');
            }
        } catch (Exception e) { }
        c.addView(tv(sb.toString().trim(), 14, C_TXT), lpm(MP, WC, 0, 0, dp(6), 0, 0));
        c.addView(tv("Change these in ⚙ Settings. Language: " + langName(), 12, C_MUTED), lpm(MP, WC, 0, 0, dp(8), 0, 0));
        v.addView(card(c), lp(MP, WC));
        return sv;
    }

    String langName() {
        String l = lang();
        for (int i = 0; i < LANG_CODES.length; i++) if (LANG_CODES[i].equals(l)) return LANG_NAMES[i];
        return l;
    }

    void setMicLook(boolean on) {
        if (micBtn == null) return;
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(on ? C_RED : C_GOLD);
        d.setStroke(dp(4), on ? 0xFFFF8A8A : 0xFFFFE08A);
        micBtn.setBackground(d);
        if (!on) { micBtn.setScaleX(1f); micBtn.setScaleY(1f); }
    }

    void toggleVoice() {
        if (voiceWanted) { stopVoice(); return; }
        if (!has(android.Manifest.permission.RECORD_AUDIO)) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, RQ_MIC);
            return;
        }
        voiceWanted = true;
        startListen();
    }

    Intent voiceIntent() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang());
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a robot command");
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
        return i;
    }

    void startListen() {
        if (!voiceWanted) return;
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            voiceWanted = false;
            try {
                startActivityForResult(voiceIntent(), RQ_VOICE);
            } catch (ActivityNotFoundException e) {
                voiceState.setText("No speech engine on this phone. Install / enable the Google app (Speech Services by Google).");
            }
            return;
        }
        if (sr == null) {
            sr = SpeechRecognizer.createSpeechRecognizer(this);
            sr.setRecognitionListener(listener);
        }
        try {
            sr.startListening(voiceIntent());
            setMicLook(true);
            voiceState.setText("Starting mic…");
        } catch (Exception e) {
            voiceWanted = false;
            setMicLook(false);
            voiceState.setText("Mic error: " + e.getMessage());
        }
    }

    void stopVoice() {
        voiceWanted = false;
        ui.removeCallbacks(restartListen);
        if (sr != null) try { sr.cancel(); } catch (Exception e) { }
        setMicLook(false);
        if (voiceState != null) voiceState.setText("Tap to speak");
    }

    final Runnable restartListen = new Runnable() {
        public void run() { startListen(); }
    };

    final RecognitionListener listener = new RecognitionListener() {
        public void onReadyForSpeech(Bundle p) { voiceState.setText("Listening… speak now"); }

        public void onBeginningOfSpeech() { }

        public void onRmsChanged(float rms) {
            float s = 1f + Math.max(0f, Math.min(10f, rms)) / 40f;
            micBtn.setScaleX(s);
            micBtn.setScaleY(s);
        }

        public void onBufferReceived(byte[] b) { }

        public void onEndOfSpeech() { voiceState.setText("Processing…"); }

        public void onError(int code) {
            boolean cont = sp.getBoolean("continuous", false);
            if (voiceWanted && cont && (code == SpeechRecognizer.ERROR_NO_MATCH
                    || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY)) {
                voiceState.setText("Listening…");
                ui.postDelayed(restartListen, code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ? 700 : 250);
                return;
            }
            voiceWanted = false;
            setMicLook(false);
            voiceState.setText(errText(code));
        }

        public void onResults(Bundle b) {
            handleVoice(b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION));
            if (voiceWanted && sp.getBoolean("continuous", false)) {
                voiceState.setText("Listening…");
                ui.postDelayed(restartListen, 250);
            } else {
                voiceWanted = false;
                setMicLook(false);
                voiceState.setText("Tap to speak");
            }
        }

        public void onPartialResults(Bundle b) {
            ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (l != null && !l.isEmpty() && l.get(0).length() > 0) heardTv.setText("“" + l.get(0) + "…”");
        }

        public void onEvent(int t, Bundle b) { }
    };

    String errText(int c) {
        switch (c) {
            case SpeechRecognizer.ERROR_NO_MATCH: return "Didn't catch that. Tap and try again.";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "No speech heard. Tap and try again.";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "Network problem. Voice needs internet (or the offline speech pack for your language).";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "Microphone permission is needed.";
            case SpeechRecognizer.ERROR_AUDIO: return "Microphone error.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "Speech engine busy. Try again.";
            default: return "Tap to speak";
        }
    }

    void handleVoice(ArrayList<String> alts) {
        if (alts == null || alts.isEmpty()) { sentTv.setText(""); return; }
        heardTv.setText("“" + alts.get(0) + "”");
        ArrayList<String[]> cmds = new ArrayList<String[]>();
        try {
            JSONArray a = new JSONArray(sp.getString("voice", DEF_VOICE));
            for (int i = 0; i < a.length(); i++) {
                JSONArray p = a.getJSONArray(i);
                String ph = norm(p.getString(0));
                if (ph.length() > 0) cmds.add(new String[]{ph, p.getString(1), p.getString(0)});
            }
        } catch (Exception e) { }
        Collections.sort(cmds, new Comparator<String[]>() {
            public int compare(String[] x, String[] y) { return y[0].length() - x[0].length(); }
        });
        for (String alt : alts) {
            String na = " " + norm(alt) + " ";
            for (String[] c : cmds) {
                if (na.contains(" " + c[0] + " ")) {
                    heardTv.setText("“" + alt + "”");
                    send(c[1]);
                    sentTv.setTextColor(C_GREEN);
                    sentTv.setText("“" + c[2] + "”  →  sent  " + vis(c[1]));
                    return;
                }
            }
        }
        if (sp.getBoolean("rawVoice", false)) {
            send(alts.get(0) + lineEnd());
            sentTv.setTextColor(C_GOLD);
            sentTv.setText("No command matched — sent the text as-is");
        } else {
            sentTv.setTextColor(C_RED);
            sentTv.setText("No matching command (nothing sent). Add it in ⚙ Settings.");
        }
    }

    // =====================================================================
    // TERMINAL page
    View buildTerminal() {
        LinearLayout v = vbox();
        v.setPadding(dp(12), dp(12), dp(12), dp(10));
        LinearLayout top = hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(title("Terminal"), lp(0, WC, 1));
        TextView clr = btn("Clear", C_CARD2, C_TXT, 13);
        clr.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { logBuf.clear(); termLog.setText(logBuf); }
        });
        top.addView(clr, lp(WC, WC));
        v.addView(top, lp(MP, WC));
        v.addView(tv("Gold = sent by phone   ·   Green = received from robot   ·   Line ending: "
                + LE_NAMES[Math.max(0, Math.min(3, sp.getInt("lineEnd", 1)))].trim(), 12, C_MUTED), lpm(MP, WC, 0, 0, dp(4), 0, dp(8)));

        termScroll = new ScrollView(this);
        termScroll.setBackground(round(0xFF050505, dp(12)));
        termScroll.setPadding(dp(10), dp(8), dp(10), dp(8));
        termLog = tv("", 14, C_TXT);
        termLog.setTypeface(Typeface.MONOSPACE);
        termLog.setTextIsSelectable(true);
        termLog.setText(logBuf);
        termScroll.addView(termLog);
        v.addView(termScroll, lp(MP, 0, 1));

        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        final EditText inp = edit("", "Type text to send…");
        inp.setImeOptions(EditorInfo.IME_ACTION_SEND);
        inp.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        row.addView(inp, lp(0, dp(50), 1));
        TextView s = btn("SEND", C_GOLD, 0xFF111111, 15);
        final Runnable doSend = new Runnable() {
            public void run() {
                String t = inp.getText().toString();
                if (t.length() == 0) return;
                send(t + lineEnd());
                inp.setText("");
            }
        };
        s.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { doSend.run(); }
        });
        inp.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView x, int a, KeyEvent e) { doSend.run(); return true; }
        });
        row.addView(s, lpm(WC, dp(50), 0, dp(8), 0, 0, 0));
        v.addView(row, lpm(MP, WC, 0, 0, dp(10), 0, 0));
        return v;
    }

    void appendLog(final String s, final int color) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            ui.post(new Runnable() { public void run() { appendLog(s, color); } });
            return;
        }
        int st = logBuf.length();
        logBuf.append(s);
        logBuf.setSpan(new ForegroundColorSpan(color), st, logBuf.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (logBuf.length() > 20000) logBuf.delete(0, logBuf.length() - 15000);
        if (termLog != null) { termLog.setText(logBuf); scrollLog(); }
    }

    void scrollLog() {
        if (termScroll == null) return;
        termScroll.post(new Runnable() { public void run() { termScroll.fullScroll(View.FOCUS_DOWN); } });
    }

    void logTx(String s, boolean ok) {
        String pre = (logBuf.length() > 0 && logBuf.charAt(logBuf.length() - 1) != '\n') ? "\n" : "";
        appendLog(pre + "» " + vis(s) + (ok ? "" : "   (not connected)") + "\n", ok ? C_GOLD : C_MUTED);
    }

    // =====================================================================
    // TILT page
    View buildTilt() {
        ScrollView sv = new ScrollView(this);
        LinearLayout v = vbox();
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setPadding(dp(16), dp(16), dp(16), dp(24));
        sv.addView(v);
        v.addView(title("Tilt Control"));
        TextView h = tv("Hold the phone comfortably and press START — that position = STOP.\n"
                + "Then tilt it like flying a plane: nose down = Forward, nose up = Backward, bank left / right = turn.", 13, C_MUTED);
        h.setGravity(Gravity.CENTER);
        v.addView(h, lpm(MP, WC, 0, 0, dp(4), 0, dp(12)));
        tiltView = new TiltView(this);
        v.addView(tiltView, lp(dp(250), dp(250)));
        tiltCmdTv = tv(accel == null ? "No accelerometer on this phone" : "OFF", 26, C_GOLD);
        tiltCmdTv.setTypeface(Typeface.DEFAULT_BOLD);
        tiltCmdTv.setGravity(Gravity.CENTER);
        v.addView(tiltCmdTv, lpm(MP, WC, 0, 0, dp(12), 0, dp(12)));

        LinearLayout row = hbox();
        tiltBtn = btn("▶  START TILT", C_GOLD, 0xFF111111, 17);
        tiltBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { if (tiltOn) stopTilt(true); else startTilt(); }
        });
        row.addView(tiltBtn, lp(0, dp(56), 1));
        TextView cal = btn("⟳ Re-level", C_CARD2, C_TXT, 15);
        cal.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                if (tiltOn) { needCal = true; calCount = 0; toast("Hold still… setting this position as STOP"); }
                else toast("Press START first");
            }
        });
        row.addView(cal, lpm(WC, dp(56), 0, dp(10), 0, 0, 0));
        v.addView(row, lp(MP, WC));

        LinearLayout c = vbox();
        c.addView(tv("Sends:  Forward " + letter(K_FWD) + "  ·  Backward " + letter(K_BACK) + "  ·  Left "
                + letter(K_LEFT) + "  ·  Right " + letter(K_RIGHT) + "  ·  Stop " + letter(K_STOP), 14, C_TXT));
        c.addView(tv("Sensitivity: tilt more than " + sp.getInt("tiltTh", 20)
                + "° to move. A letter is sent only when the direction changes. Letters and sensitivity are in ⚙ Settings.", 12, C_MUTED),
                lpm(MP, WC, 0, 0, dp(6), 0, 0));
        v.addView(card(c), lpm(MP, WC, 0, 0, dp(16), 0, 0));
        return sv;
    }

    void startTilt() {
        if (accel == null) { toast("This phone has no accelerometer"); return; }
        tiltOn = true;
        gInit = false;
        needCal = true;
        calCount = 0;
        lastTiltCmd = -1;
        sensorMgr.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME);
        tiltBtn.setText("■  STOP TILT");
        tiltBtn.setBackground(sel(C_RED, dp(12)));
        tiltBtn.setTextColor(0xFFFFFFFF);
        tiltCmdTv.setText("Hold still…");
    }

    void stopTilt(boolean sendStop) {
        if (!tiltOn) return;
        tiltOn = false;
        sensorMgr.unregisterListener(this);
        if (sendStop) send(letter(K_STOP));
        lastTiltCmd = -1;
        if (tiltBtn != null) {
            tiltBtn.setText("▶  START TILT");
            tiltBtn.setBackground(sel(C_GOLD, dp(12)));
            tiltBtn.setTextColor(0xFF111111);
        }
        if (tiltCmdTv != null) tiltCmdTv.setText("OFF");
        if (tiltView != null) tiltView.set(0, 0, sp.getInt("tiltTh", 20) / 45f, -1, false);
    }

    public void onAccuracyChanged(Sensor s, int a) { }

    public void onSensorChanged(SensorEvent e) {
        if (!tiltOn) return;
        if (!gInit) {
            g[0] = e.values[0]; g[1] = e.values[1]; g[2] = e.values[2];
            gInit = true;
        } else {
            for (int i = 0; i < 3; i++) g[i] = 0.8f * g[i] + 0.2f * e.values[i];
        }
        float n = (float) Math.sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2]);
        if (n < 1f) return;
        float f = (float) Math.toDegrees(Math.asin(clamp(-g[1] / n)));  // + = nose (top edge) down
        float r = (float) Math.toDegrees(Math.asin(clamp(-g[0] / n)));  // + = right edge down
        if (needCal) {
            if (++calCount >= 10) { calF = f; calR = r; needCal = false; }
            return;
        }
        f -= calF;
        r -= calR;
        int th = sp.getInt("tiltTh", 20);
        float eff = (lastTiltCmd >= 0 && lastTiltCmd != K_STOP) ? th - 4 : th;
        int cmd;
        float af = Math.abs(f), ar = Math.abs(r);
        if (Math.max(af, ar) < eff) cmd = K_STOP;
        else if (af >= ar) cmd = f > 0 ? K_FWD : K_BACK;
        else cmd = r > 0 ? K_RIGHT : K_LEFT;
        tiltView.set(r / 45f, -f / 45f, th / 45f, cmd, true);
        if (cmd != lastTiltCmd) {
            lastTiltCmd = cmd;
            send(letter(cmd));
            tiltCmdTv.setText(KEY_NAMES[cmd].toUpperCase(Locale.ROOT) + "   (" + letter(cmd) + ")");
            tiltCmdTv.setTextColor(cmd == K_STOP ? C_RED : C_GREEN);
        }
    }

    static float clamp(float x) { return Math.max(-1f, Math.min(1f, x)); }

    class TiltView extends View {
        float x, y, th = 20 / 45f;
        int cmd = -1;
        boolean active;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        TiltView(Context c) { super(c); }

        void set(float x, float y, float th, int cmd, boolean active) {
            this.x = Math.max(-1, Math.min(1, x));
            this.y = Math.max(-1, Math.min(1, y));
            this.th = th;
            this.cmd = cmd;
            this.active = active;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2, R = Math.min(w, h) / 2 - dp(6);
            p.setStyle(Paint.Style.FILL);
            p.setColor(C_CARD);
            c.drawCircle(cx, cy, R, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(C_GOLD_D);
            c.drawCircle(cx, cy, R, p);
            p.setColor(0xFF444444);
            p.setStrokeWidth(dp(1));
            c.drawLine(cx - R, cy, cx + R, cy, p);
            c.drawLine(cx, cy - R, cx, cy + R, p);
            p.setColor(0xFF666666);
            c.drawCircle(cx, cy, R * Math.min(1f, th), p);
            p.setStyle(Paint.Style.FILL);
            p.setTextSize(dp(13));
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(cmd == K_FWD ? C_GREEN : C_MUTED);
            c.drawText("FWD", cx, cy - R + dp(18), p);
            p.setColor(cmd == K_BACK ? C_GREEN : C_MUTED);
            c.drawText("BACK", cx, cy + R - dp(8), p);
            p.setColor(cmd == K_LEFT ? C_GREEN : C_MUTED);
            c.drawText("L", cx - R + dp(12), cy - dp(6), p);
            p.setColor(cmd == K_RIGHT ? C_GREEN : C_MUTED);
            c.drawText("R", cx + R - dp(12), cy - dp(6), p);
            p.setColor(active ? C_GOLD : 0xFF555555);
            c.drawCircle(cx + x * R, cy + y * R, dp(16), p);
        }
    }

    // =====================================================================
    // KEYS page
    View buildKeys() {
        ScrollView sv = new ScrollView(this);
        LinearLayout v = vbox();
        v.setGravity(Gravity.CENTER_HORIZONTAL);
        v.setPadding(dp(16), dp(16), dp(16), dp(24));
        sv.addView(v);
        v.addView(title("Arrow Keys"));
        boolean rel = sp.getBoolean("stopRelease", true);
        TextView h = tv(rel ? "Hold a button to move — release sends Stop (" + letter(K_STOP) + ")"
                : "Tap a button to send its letter", 13, C_MUTED);
        h.setGravity(Gravity.CENTER);
        v.addView(h, lpm(MP, WC, 0, 0, dp(4), 0, dp(14)));

        int s = dp(96), m = dp(6);
        String[][] grid = {{null, "▲"}, {"◀", "■", "▶"}, {null, "▼"}};
        int[][] ids = {{-1, K_FWD, -1}, {K_LEFT, K_STOP, K_RIGHT}, {-1, K_BACK, -1}};
        String[] sym = {"▲", "▼", "◀", "▶", "■"};
        for (int r = 0; r < 3; r++) {
            LinearLayout row = hbox();
            for (int c = 0; c < 3; c++) {
                int id = ids[r][c];
                if (id < 0) { row.addView(new View(this), lpm(s, s, 0, m, m, m, m)); continue; }
                row.addView(dirBtn(id, sym[id]), lpm(s, s, 0, m, m, m, m));
            }
            v.addView(row, lp(WC, WC));
        }

        TextView ex = tv("Extra buttons", 15, C_GOLD);
        ex.setTypeface(Typeface.DEFAULT_BOLD);
        v.addView(ex, lpm(MP, WC, 0, 0, dp(20), 0, dp(6)));
        for (int r = 0; r < 2; r++) {
            LinearLayout row = hbox();
            for (int c = 0; c < 3; c++) {
                final int id = 5 + r * 3 + c;
                TextView b = btn(label(id) + "\n" + letter(id), C_CARD2, C_GOLD, 15);
                b.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) { send(letter(id)); }
                });
                row.addView(b, lpm(0, dp(70), 1, dp(4), dp(4), dp(4), dp(4)));
            }
            v.addView(row, lp(MP, WC));
        }
        v.addView(tv("Rename buttons and change letters in ⚙ Settings", 12, C_MUTED), lpm(WC, WC, 0, 0, dp(10), 0, 0));
        return sv;
    }

    View dirBtn(final int id, String symbol) {
        final boolean isStop = id == K_STOP;
        final int bg = isStop ? C_RED : C_CARD;
        final int fg = isStop ? 0xFFFFFFFF : C_GOLD;
        final TextView b = tv(symbol + "\n" + letter(id), 26, fg);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(roundStroke(bg, dp(18), isStop ? C_RED : C_GOLD_D));
        b.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View x, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    b.setBackground(roundStroke(isStop ? 0xFF8E2020 : C_GOLD, dp(18), C_GOLD));
                    b.setTextColor(isStop ? 0xFFFFFFFF : 0xFF111111);
                    send(letter(id));
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    b.setBackground(roundStroke(bg, dp(18), isStop ? C_RED : C_GOLD_D));
                    b.setTextColor(fg);
                    if (!isStop && sp.getBoolean("stopRelease", true)) send(letter(K_STOP));
                }
                return true;
            }
        });
        return b;
    }

    // =====================================================================
    // SETTINGS page
    void openSettings() {
        stopTilt(true);
        stopVoice();
        inSettings = true;
        tabBar.setVisibility(View.GONE);
        content.removeAllViews();
        content.addView(buildSettings(), new FrameLayout.LayoutParams(MP, MP));
    }

    void closeSettings() {
        inSettings = false;
        tabBar.setVisibility(View.VISIBLE);
        buildPages();
        showTab(curTab);
    }

    TextView section(String t) {
        TextView v = tv(t, 17, C_GOLD);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(0, dp(20), 0, dp(8));
        return v;
    }

    View buildSettings() {
        ScrollView sv = new ScrollView(this);
        final LinearLayout v = vbox();
        v.setPadding(dp(16), dp(12), dp(16), dp(30));
        sv.addView(v);

        LinearLayout top = hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = btn("← Back", C_CARD2, C_TXT, 14);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { closeSettings(); }
        });
        top.addView(back);
        TextView t = title("   Settings");
        top.addView(t, lp(0, WC, 1));
        v.addView(top, lp(MP, WC));

        // ---- buttons
        v.addView(section("Button letters"));
        v.addView(tv("Each button sends the text in its box (usually one small letter).", 12, C_MUTED));
        for (int i = 0; i < NKEYS; i++) {
            LinearLayout row = hbox();
            row.setGravity(Gravity.CENTER_VERTICAL);
            if (i < 5) {
                setLabel[i] = null;
                row.addView(tv(KEY_NAMES[i], 15, C_TXT), lp(0, WC, 1));
            } else {
                setLabel[i] = edit(label(i), "Button name");
                row.addView(setLabel[i], lp(0, dp(46), 1));
            }
            setLetter[i] = edit(letter(i), "letter");
            setLetter[i].setGravity(Gravity.CENTER);
            row.addView(setLetter[i], lpm(dp(96), dp(46), 0, dp(10), 0, 0, 0));
            v.addView(row, lpm(MP, WC, 0, 0, dp(4), 0, dp(4)));
        }
        final Switch rel = sw("Send Stop letter when a direction button is released", sp.getBoolean("stopRelease", true));
        v.addView(rel, lp(MP, WC));

        // ---- voice
        v.addView(section("Voice commands"));
        v.addView(tv("If the spoken sentence contains the phrase, its letter is sent. Longer phrases are checked first.", 12, C_MUTED));
        voiceRowsBox = vbox();
        voiceRows.clear();
        v.addView(voiceRowsBox, lp(MP, WC));
        try {
            JSONArray a = new JSONArray(sp.getString("voice", DEF_VOICE));
            for (int i = 0; i < a.length(); i++) {
                JSONArray p = a.getJSONArray(i);
                addVoiceRow(p.getString(0), p.getString(1));
            }
        } catch (Exception e) { }
        TextView add = btn("+  Add voice command", C_CARD2, C_GOLD, 14);
        add.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { addVoiceRow("", ""); }
        });
        v.addView(add, lpm(MP, WC, 0, 0, dp(6), 0, 0));
        final Switch raw = sw("If no command matches, send the spoken text as-is (+ line ending)", sp.getBoolean("rawVoice", false));
        v.addView(raw, lp(MP, WC));
        v.addView(tv("Voice language", 14, C_TXT), lpm(MP, WC, 0, 0, dp(6), 0, 0));
        final Spinner langSp = spinner(LANG_NAMES);
        int li = 0;
        for (int i = 0; i < LANG_CODES.length; i++) if (LANG_CODES[i].equals(lang())) li = i;
        langSp.setSelection(li);
        v.addView(langSp, lp(MP, dp(48)));

        // ---- tilt
        v.addView(section("Tilt (accelerometer)"));
        final TextView thTv = tv("", 14, C_TXT);
        v.addView(thTv);
        final SeekBar th = new SeekBar(this);
        th.setMax(35);
        th.setProgress(sp.getInt("tiltTh", 20) - 10);
        thTv.setText("Tilt angle needed to move: " + (th.getProgress() + 10) + "°   (smaller = more sensitive)");
        th.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                thTv.setText("Tilt angle needed to move: " + (p + 10) + "°   (smaller = more sensitive)");
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        v.addView(th, lpm(MP, WC, 0, 0, dp(6), 0, 0));
        v.addView(tv("Tilt uses the same Forward / Backward / Left / Right / Stop letters as the buttons.", 12, C_MUTED));

        // ---- terminal
        v.addView(section("Terminal"));
        v.addView(tv("Line ending added to terminal text (and raw voice text)", 14, C_TXT));
        final Spinner leSp = spinner(LE_NAMES);
        leSp.setSelection(Math.max(0, Math.min(3, sp.getInt("lineEnd", 1))));
        v.addView(leSp, lpm(MP, dp(48), 0, 0, dp(4), 0, 0));

        // ---- save
        TextView save = btn("SAVE", C_GOLD, 0xFF111111, 17);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                SharedPreferences.Editor ed = sp.edit();
                for (int i = 0; i < NKEYS; i++) {
                    ed.putString("kL" + i, setLetter[i].getText().toString());
                    if (setLabel[i] != null) ed.putString("kN" + i, setLabel[i].getText().toString().trim());
                }
                ed.putBoolean("stopRelease", rel.isChecked());
                JSONArray a = new JSONArray();
                for (EditText[] r : voiceRows) {
                    String ph = r[0].getText().toString().trim();
                    if (ph.length() == 0) continue;
                    JSONArray p = new JSONArray();
                    p.put(ph);
                    p.put(r[1].getText().toString());
                    a.put(p);
                }
                ed.putString("voice", a.toString());
                ed.putBoolean("rawVoice", raw.isChecked());
                ed.putString("lang", LANG_CODES[langSp.getSelectedItemPosition()]);
                ed.putInt("tiltTh", th.getProgress() + 10);
                ed.putInt("lineEnd", leSp.getSelectedItemPosition());
                ed.apply();
                toast("Saved");
                closeSettings();
            }
        });
        v.addView(save, lpm(MP, dp(56), 0, 0, dp(26), 0, 0));
        TextView reset = btn("Reset everything to defaults", C_CARD2, C_TXT, 14);
        reset.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Reset settings?")
                        .setMessage("All letters, button names and voice commands go back to defaults.")
                        .setPositiveButton("Reset", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                int lt = sp.getInt("lastType", 1);
                                sp.edit().clear().putInt("lastType", lt).apply();
                                toast("Defaults restored");
                                openSettings();
                            }
                        }).setNegativeButton("Cancel", null).show();
            }
        });
        v.addView(reset, lpm(MP, WC, 0, 0, dp(10), 0, 0));

        ImageView lk = new ImageView(this);
        lk.setImageResource(R.drawable.lockup);
        lk.setAdjustViewBounds(true);
        v.addView(lk, lpm(dp(220), WC, 0, 0, dp(30), 0, dp(6)));
        ((LinearLayout.LayoutParams) lk.getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;
        TextView ab = tv("Jay Robotics Bluetooth Controller  v1.0\nClassic (HC-05 / HC-06 / ESP32) + BLE (HM-10 / ESP32 BLE)", 12, C_MUTED);
        ab.setGravity(Gravity.CENTER);
        v.addView(ab, lp(MP, WC));
        return sv;
    }

    Spinner spinner(String[] items) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        s.setBackground(roundStroke(C_CARD2, dp(8), 0xFF3A3A3A));
        return s;
    }

    void addVoiceRow(String phrase, String let) {
        final LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        final EditText p = edit(phrase, "say this… e.g. move forward");
        final EditText l = edit(let, "letter");
        l.setGravity(Gravity.CENTER);
        final EditText[] pair = {p, l};
        row.addView(p, lp(0, dp(46), 1));
        row.addView(l, lpm(dp(80), dp(46), 0, dp(8), 0, 0, 0));
        TextView del = btn("✕", C_CARD2, C_RED, 15);
        del.setPadding(dp(12), dp(6), dp(12), dp(6));
        del.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { voiceRowsBox.removeView(row); voiceRows.remove(pair); }
        });
        row.addView(del, lpm(WC, dp(46), 0, dp(6), 0, 0, 0));
        voiceRows.add(pair);
        voiceRowsBox.addView(row, lpm(MP, WC, 0, 0, dp(4), 0, dp(4)));
    }

    // =====================================================================
    // CONNECTION FLOW
    void startConnectFlow(boolean asked) {
        if (bt == null) { toast("This phone has no Bluetooth"); return; }
        ArrayList<String> need = new ArrayList<String>();
        if (Build.VERSION.SDK_INT >= 31) {
            if (!has("android.permission.BLUETOOTH_CONNECT")) need.add("android.permission.BLUETOOTH_CONNECT");
            if (!has("android.permission.BLUETOOTH_SCAN")) need.add("android.permission.BLUETOOTH_SCAN");
        }
        if (Build.VERSION.SDK_INT >= 23 && !has(android.Manifest.permission.ACCESS_FINE_LOCATION))
            need.add(android.Manifest.permission.ACCESS_FINE_LOCATION);
        if (!asked && !need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), RQ_BT);
            return;
        }
        if (Build.VERSION.SDK_INT >= 31 && !has("android.permission.BLUETOOTH_CONNECT")) {
            toast("Bluetooth permission is needed to connect. Allow 'Nearby devices' in app settings.");
            return;
        }
        boolean on = false;
        try { on = bt.isEnabled(); } catch (Exception e) { }
        if (!on) {
            try { startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), RQ_EN); }
            catch (Exception e) { toast("Please turn ON Bluetooth"); }
            return;
        }
        showConnectDialog();
    }

    @Override
    public void onRequestPermissionsResult(int rq, String[] perms, int[] res) {
        if (rq == RQ_BT) startConnectFlow(true);
        else if (rq == RQ_MIC) {
            if (has(android.Manifest.permission.RECORD_AUDIO)) { voiceWanted = true; startListen(); }
            else toast("Microphone permission is needed for voice control");
        }
    }

    @Override
    protected void onActivityResult(int rq, int res, Intent data) {
        super.onActivityResult(rq, res, data);
        if (rq == RQ_EN) {
            boolean on = false;
            try { on = bt.isEnabled(); } catch (Exception e) { }
            if (on) showConnectDialog();
        } else if (rq == RQ_VOICE && res == RESULT_OK && data != null) {
            handleVoice(data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS));
        }
    }

    void showConnectDialog() {
        LinearLayout v = vbox();
        v.setPadding(dp(16), dp(8), dp(16), dp(4));
        LinearLayout seg = hbox();
        dlgBtnC = btn("Classic\nHC-05 · HC-06 · ESP32 BT", C_CARD2, C_TXT, 13);
        dlgBtnL = btn("BLE\nHM-10 · ESP32 BLE", C_CARD2, C_TXT, 13);
        dlgBtnC.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { setDlgMode(true); }
        });
        dlgBtnL.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { setDlgMode(false); }
        });
        seg.addView(dlgBtnC, lpm(0, WC, 1, 0, 0, dp(4), 0));
        seg.addView(dlgBtnL, lpm(0, WC, 1, dp(4), 0, 0, 0));
        v.addView(seg, lp(MP, WC));
        dlgInfo = tv("", 13, C_MUTED);
        v.addView(dlgInfo, lpm(MP, WC, 0, 0, dp(10), 0, dp(6)));
        ListView lv = new ListView(this);
        dlgAdapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, dlgLabels) {
            @Override
            public View getView(int pos, View cv, ViewGroup parent) {
                TextView t = (TextView) super.getView(pos, cv, parent);
                t.setTextColor(C_TXT);
                t.setTextSize(15);
                return t;
            }
        };
        lv.setAdapter(dlgAdapter);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> a, View x, int pos, long id) {
                if (pos < 0 || pos >= dlgDevs.size()) return;
                BluetoothDevice d = dlgDevs.get(pos);
                stopScan();
                if (dlg != null) dlg.dismiss();
                if (dlgClassic) connectClassic(d); else connectBle(d);
            }
        });
        v.addView(lv, lp(MP, dp(280)));
        dlgAction = btn("", C_GOLD, 0xFF111111, 14);
        dlgAction.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                if (dlgClassic) {
                    try { startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
                    catch (Exception e) { toast("Open Bluetooth settings manually"); }
                } else setDlgMode(false);
            }
        });
        v.addView(dlgAction, lpm(MP, WC, 0, 0, dp(8), 0, 0));
        dlg = new AlertDialog.Builder(this).setTitle("Connect to robot").setView(v)
                .setNegativeButton("Close", null).create();
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface d) { stopScan(); }
        });
        dlg.show();
        setDlgMode(sp.getInt("lastType", 1) != 2);
    }

    void setDlgMode(boolean classic) {
        dlgClassic = classic;
        stopScan();
        dlgBtnC.setBackground(sel(classic ? C_GOLD : C_CARD2, dp(12)));
        dlgBtnC.setTextColor(classic ? 0xFF111111 : C_TXT);
        dlgBtnL.setBackground(sel(!classic ? C_GOLD : C_CARD2, dp(12)));
        dlgBtnL.setTextColor(!classic ? 0xFF111111 : C_TXT);
        dlgDevs.clear();
        dlgLabels.clear();
        if (classic) {
            try {
                for (BluetoothDevice d : bt.getBondedDevices()) {
                    if (d.getType() == BluetoothDevice.DEVICE_TYPE_LE) continue;
                    dlgDevs.add(d);
                    dlgLabels.add(devName(d) + "\n" + d.getAddress());
                }
            } catch (SecurityException e) { toast("Bluetooth permission missing"); }
            dlgInfo.setText(dlgDevs.isEmpty()
                    ? "No paired devices. Pair your HC-05/HC-06/ESP32 first in phone Bluetooth settings (PIN usually 1234 or 0000), then come back."
                    : "Paired devices. Tap your robot. Not here? Pair it first in Bluetooth settings (PIN 1234 / 0000).");
            dlgAction.setText("Open Bluetooth settings (pair new)");
        } else {
            dlgInfo.setText("Scanning for BLE devices… (keep phone Location ON)");
            dlgAction.setText("Scan again");
            startScan();
        }
        dlgAdapter.notifyDataSetChanged();
    }

    final ScanCallback scanCb = new ScanCallback() {
        @Override
        public void onScanResult(int type, final ScanResult r) {
            ui.post(new Runnable() { public void run() { addBle(r); } });
        }

        @Override
        public void onScanFailed(final int code) {
            ui.post(new Runnable() {
                public void run() { scanning = false; if (dlgInfo != null) dlgInfo.setText("BLE scan failed (code " + code + "). Turn Bluetooth off/on and try again."); }
            });
        }
    };

    final Runnable scanTimeout = new Runnable() {
        public void run() {
            stopScan();
            if (dlgInfo != null && !dlgClassic)
                dlgInfo.setText(dlgDevs.isEmpty()
                        ? "Nothing found. Check: robot powered, not connected to another phone, phone Location ON, Location permission allowed."
                        : "Scan finished. Tap your robot.");
        }
    };

    void startScan() {
        try {
            BluetoothLeScanner s = bt.getBluetoothLeScanner();
            if (s == null) { dlgInfo.setText("BLE not available — is Bluetooth ON?"); return; }
            scanning = true;
            s.startScan(scanCb);
            ui.removeCallbacks(scanTimeout);
            ui.postDelayed(scanTimeout, 12000);
        } catch (SecurityException e) {
            dlgInfo.setText("Permission missing for BLE scan. Allow 'Nearby devices' / 'Location' for this app.");
        } catch (Exception e) {
            dlgInfo.setText("BLE scan error: " + e.getMessage());
        }
    }

    void stopScan() {
        ui.removeCallbacks(scanTimeout);
        if (!scanning) return;
        scanning = false;
        try {
            BluetoothLeScanner s = bt.getBluetoothLeScanner();
            if (s != null) s.stopScan(scanCb);
        } catch (Exception e) { }
    }

    void addBle(ScanResult r) {
        if (dlgClassic || dlgAdapter == null) return;
        BluetoothDevice d = r.getDevice();
        String name = null;
        if (r.getScanRecord() != null) name = r.getScanRecord().getDeviceName();
        if (name == null || name.length() == 0) name = devName(d);
        String lab = name + "\n" + d.getAddress() + "   " + r.getRssi() + " dBm";
        for (int i = 0; i < dlgDevs.size(); i++) {
            if (dlgDevs.get(i).getAddress().equals(d.getAddress())) {
                dlgLabels.set(i, lab);
                dlgAdapter.notifyDataSetChanged();
                return;
            }
        }
        // named devices first
        if (!name.equals("(no name)")) {
            int at = 0;
            while (at < dlgLabels.size() && !dlgLabels.get(at).startsWith("(no name)")) at++;
            dlgDevs.add(at, d);
            dlgLabels.add(at, lab);
        } else {
            dlgDevs.add(d);
            dlgLabels.add(lab);
        }
        dlgAdapter.notifyDataSetChanged();
    }

    // ---------------- status UI ----------------
    void setStatus(String text, int dotColor, String btnText, int btnColor) {
        statusTv.setText(text);
        statusTv.setTextColor(dotColor == C_GREEN ? C_TXT : C_MUTED);
        ((GradientDrawable) statusDot.getBackground()).setColor(dotColor);
        connBtn.setText(btnText);
        connBtn.setBackground(sel(btnColor, dp(12)));
        connBtn.setTextColor(btnColor == C_GOLD ? 0xFF111111 : 0xFFFFFFFF);
    }

    void onConnected(String name, int type) {
        connecting = false;
        connType = type;
        connName = name;
        sp.edit().putInt("lastType", type).apply();
        setStatus("Connected: " + name + (type == 2 ? "  (BLE)" : "  (Classic)"), C_GREEN, "DISCONNECT", C_RED);
        appendLog("— Connected to " + name + " —\n", C_MUTED);
        toast("Connected to " + name);
    }

    void onLost(int gen, String msg) {
        if (gen != connGen) return;
        connGen++;
        closeLinks();
        setStatus(msg, C_RED, "CONNECT", C_GOLD);
        appendLog("— " + msg + " —\n", C_MUTED);
        toast(msg);
    }

    void closeLinks() {
        connecting = false;
        connType = 0;
        BluetoothSocket s = socket;
        socket = null;
        out = null;
        if (s != null) try { s.close(); } catch (Exception e) { }
        if (gatt != null) {
            try { gatt.disconnect(); } catch (Exception e) { }
            try { gatt.close(); } catch (Exception e) { }
            gatt = null;
        }
        wChar = null;
        bleQ.clear();
        bleBusy = false;
    }

    void disconnect(String msg) {
        boolean was = connType != 0 || connecting;
        if (connType == 1) {
            // stop the robot before leaving
            sendNow(letter(K_STOP));
        } else if (connType == 2 && gatt != null && wChar != null) {
            final BluetoothGatt g = gatt;
            try {
                wChar.setValue(letter(K_STOP).getBytes("UTF-8"));
                g.writeCharacteristic(wChar);
            } catch (Exception e) { }
            gatt = null;
            ui.postDelayed(new Runnable() {
                public void run() {
                    try { g.disconnect(); } catch (Exception e) { }
                    try { g.close(); } catch (Exception e) { }
                }
            }, 250);
        }
        connGen++;
        final BluetoothSocket s = socket;
        socket = null;
        if (s != null) {
            writer.postDelayed(new Runnable() {
                public void run() { try { s.close(); } catch (Exception e) { } }
            }, 150);
        }
        out = null;
        closeLinks();
        if (msg != null && statusTv != null) {
            setStatus(was ? msg : "Not connected", C_RED, "CONNECT", C_GOLD);
            if (was) appendLog("— " + msg + " —\n", C_MUTED);
        }
    }

    // ---------------- Classic SPP ----------------
    void connectClassic(final BluetoothDevice d) {
        disconnect(null);
        final int gen = ++connGen;
        connecting = true;
        final String name = devName(d);
        setStatus("Connecting to " + name + "…", C_GOLD, "CANCEL", C_CARD2);
        new Thread() {
            public void run() {
                BluetoothSocket s = null;
                try { bt.cancelDiscovery(); } catch (Exception e) { }
                try {
                    s = d.createRfcommSocketToServiceRecord(SPP);
                    s.connect();
                } catch (Exception e) {
                    try { if (s != null) s.close(); } catch (Exception x) { }
                    s = null;
                    try {
                        s = (BluetoothSocket) d.getClass().getMethod("createRfcommSocket", int.class).invoke(d, 1);
                        s.connect();
                    } catch (Exception e2) {
                        try { if (s != null) s.close(); } catch (Exception x) { }
                        s = null;
                    }
                }
                if (s == null) {
                    ui.post(new Runnable() { public void run() { onLost(gen, "Could not connect to " + name + ". Is it powered and in range?"); } });
                    return;
                }
                if (gen != connGen) { try { s.close(); } catch (Exception x) { } return; }
                final BluetoothSocket fs = s;
                InputStream in;
                try {
                    out = s.getOutputStream();
                    in = s.getInputStream();
                } catch (IOException e) {
                    ui.post(new Runnable() { public void run() { onLost(gen, "Connection failed"); } });
                    return;
                }
                socket = fs;
                ui.post(new Runnable() { public void run() { if (gen == connGen) onConnected(name, 1); } });
                byte[] buf = new byte[512];
                while (true) {
                    try {
                        int n = in.read(buf);
                        if (n < 0) throw new IOException("eof");
                        if (n > 0) appendLog(new String(buf, 0, n), C_RX);
                    } catch (IOException e) {
                        ui.post(new Runnable() { public void run() { onLost(gen, "Connection lost"); } });
                        return;
                    }
                }
            }
        }.start();
    }

    // ---------------- BLE GATT ----------------
    void connectBle(final BluetoothDevice d) {
        disconnect(null);
        final int gen = ++connGen;
        connecting = true;
        final String name = devName(d);
        setStatus("Connecting to " + name + " (BLE)…", C_GOLD, "CANCEL", C_CARD2);
        try {
            if (Build.VERSION.SDK_INT >= 23) gatt = d.connectGatt(this, false, gattCb(gen, name), BluetoothDevice.TRANSPORT_LE);
            else gatt = d.connectGatt(this, false, gattCb(gen, name));
        } catch (SecurityException e) {
            onLost(gen, "Bluetooth permission missing");
            return;
        }
        ui.postDelayed(new Runnable() {
            public void run() { if (gen == connGen && connecting) onLost(gen, "BLE connection timed out"); }
        }, 15000);
    }

    BluetoothGattCallback gattCb(final int gen, final String name) {
        return new BluetoothGattCallback() {
            @Override
            public void onConnectionStateChange(final BluetoothGatt g, int status, int state) {
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    try { g.discoverServices(); } catch (SecurityException e) { }
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    ui.post(new Runnable() {
                        public void run() {
                            if (gen == connGen) onLost(gen, connType == 2 ? "Connection lost" : "Could not connect to " + name);
                            else try { g.close(); } catch (Exception e) { }
                        }
                    });
                }
            }

            @Override
            public void onServicesDiscovered(final BluetoothGatt g, int status) {
                BluetoothGattCharacteristic w = null, n = null;
                BluetoothGattService s = g.getService(NUS_SVC);
                if (s != null) { w = s.getCharacteristic(NUS_RX); n = s.getCharacteristic(NUS_TX); }
                if (w == null) {
                    s = g.getService(HM_SVC);
                    if (s != null) { w = s.getCharacteristic(HM_CH); n = w; }
                }
                if (w == null) {
                    for (BluetoothGattService sv : g.getServices()) {
                        String u = sv.getUuid().toString();
                        if (u.startsWith("00001800") || u.startsWith("00001801") || u.startsWith("0000180a")) continue;
                        for (BluetoothGattCharacteristic ch : sv.getCharacteristics()) {
                            int p = ch.getProperties();
                            if (w == null && (p & (BluetoothGattCharacteristic.PROPERTY_WRITE
                                    | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0) w = ch;
                            if (n == null && (p & (BluetoothGattCharacteristic.PROPERTY_NOTIFY
                                    | BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0) n = ch;
                        }
                        if (w != null) break;
                    }
                }
                final BluetoothGattCharacteristic fw = w, fn = n;
                ui.post(new Runnable() {
                    public void run() {
                        if (gen != connGen) return;
                        if (fw == null) { onLost(gen, name + " has no writable serial characteristic"); return; }
                        wChar = fw;
                        if (fn != null) {
                            try {
                                g.setCharacteristicNotification(fn, true);
                                BluetoothGattDescriptor desc = fn.getDescriptor(CCCD);
                                if (desc != null) {
                                    boolean ind = (fn.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0;
                                    desc.setValue(ind ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                                            : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                                    if (g.writeDescriptor(desc)) { bleBusy = true; bleT = SystemClock.uptimeMillis(); }
                                }
                            } catch (SecurityException e) { }
                        }
                        onConnected(name, 2);
                    }
                });
            }

            @Override
            public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
                ui.post(new Runnable() { public void run() { bleBusy = false; pumpBle(); } });
            }

            @Override
            public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
                ui.post(new Runnable() { public void run() { bleBusy = false; pumpBle(); } });
            }

            @Override
            public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
                byte[] v = c.getValue();
                if (v != null && v.length > 0) appendLog(new String(v), C_RX);
            }
        };
    }

    final Runnable pumpR = new Runnable() { public void run() { pumpBle(); } };

    void pumpBle() {
        if (gatt == null || wChar == null) { bleQ.clear(); return; }
        if (bleBusy && SystemClock.uptimeMillis() - bleT < 400) return;
        bleBusy = false;
        byte[] d = bleQ.poll();
        if (d == null) return;
        boolean ok = false;
        try {
            wChar.setValue(d);
            int p = wChar.getProperties();
            wChar.setWriteType((p & BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                    ? BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE : BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
            ok = gatt.writeCharacteristic(wChar);
        } catch (Exception e) { }
        if (ok) {
            bleFails = 0;
            bleBusy = true;
            bleT = SystemClock.uptimeMillis();
            ui.removeCallbacks(pumpR);
            ui.postDelayed(pumpR, 450);
        } else {
            if (++bleFails < 25) bleQ.addFirst(d); else bleFails = 0;
            ui.removeCallbacks(pumpR);
            ui.postDelayed(pumpR, 40);
        }
    }

    // ---------------- sending ----------------
    void send(String s) {
        if (s == null || s.length() == 0) return;
        if (connType == 0) {
            logTx(s, false);
            toastOnce(connecting ? "Still connecting…" : "Not connected — tap CONNECT");
            return;
        }
        logTx(s, true);
        sendNow(s);
    }

    void sendNow(String s) {
        if (s == null || s.length() == 0) return;
        byte[] data;
        try { data = s.getBytes("UTF-8"); } catch (Exception e) { data = s.getBytes(); }
        if (connType == 1) {
            final OutputStream o = out;
            final byte[] fd = data;
            final int gen = connGen;
            if (o == null) return;
            writer.post(new Runnable() {
                public void run() {
                    try { o.write(fd); o.flush(); }
                    catch (IOException e) {
                        ui.post(new Runnable() { public void run() { onLost(gen, "Connection lost"); } });
                    }
                }
            });
        } else if (connType == 2) {
            for (int i = 0; i < data.length; i += 20) {
                int n = Math.min(20, data.length - i);
                byte[] c = new byte[n];
                System.arraycopy(data, i, c, 0, n);
                bleQ.add(c);
            }
            pumpBle();
        }
    }
}
