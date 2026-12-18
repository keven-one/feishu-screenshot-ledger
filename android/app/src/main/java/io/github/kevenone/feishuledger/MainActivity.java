package io.github.kevenone.feishuledger;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;

import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;

import java.io.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private static final int INK = 0xff152f2d,
            GREEN = 0xff006657,
            MUTED = 0xff4e6561,
            BG = 0xfff3f6f4,
            GREY = 0xffe1eae6;
    private static final String[] CATS = {
        "餐饮", "购物", "日用生鲜", "交通出行", "医疗健康", "居家缴费", "教育育儿", "休闲娱乐", "旅行住宿", "其他", "工资", "其他收入"
    };
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextRecognizer ocr;
    private RuleEngine rules;
    private LinearLayout body;
    private ScrollView scroll;
    private int ticket;
    private static final String STAGE = "ledger.stage";
    private static final int IDLE = 0, REVIEW = 1, SUBMITTED = 2, CONFIRMED = 3;
    private int stage;
    private List<RuleEngine.Draft> results;
    private final ArrayList<CheckBox> boxes = new ArrayList<>();
    private CheckBox all;
    private TextView summary;
    private boolean changing, editing, busy, locked;
    private TextView submit;
    private String lastError = "";
    private LedgerConfig config;
    private LedgerStore store;
    private LedgerClient.Batch batch;
    private Bitmap preview;
    LedgerClient client = new LedgerClient(new HttpsTransport());
    private static final String GUIDE =
            "https://github.com/keven-one/feishu-screenshot-ledger/blob/main/docs/setup.md";

    private boolean resumed;
    private boolean uninterrupted;

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
    }

    @Override
    protected void onPause() {
        resumed = false;
        uninterrupted = false;
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) uninterrupted = false;
    }

    final boolean foreground() {
        KeyguardManager guard = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        return resumed
                && hasWindowFocus()
                && !isFinishing()
                && !isDestroyed()
                && guard != null
                && !guard.isKeyguardLocked();
    }

    // Only the non-exported activity overrides this. An ACTION_SEND or URL cannot request capture.
    boolean startFrame() {
        return false;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        boolean restored =
                saved != null
                        || (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
                                != 0;
        if (!restored && startFrame()) return;
        setupUi();
        Intent i = getIntent();
        // A restored Activity still carries the old SEND intent. It is not a new user share.
        if (restored) {
            int previous = saved == null ? IDLE : saved.getInt(STAGE, IDLE);
            if (previous == CONFIRMED) home("上次已完成记账，可打开收支明细查看。");
            else if (previous == SUBMITTED) home("上次可能只写入了部分明细，请先查看飞书流水，再补记缺少的订单。");
            else if (previous == REVIEW || Intent.ACTION_SEND.equals(i.getAction()))
                home("页面已重新打开，未再次读取原图。需要继续时请重新选图。");
            else home(locked ? "无法读取本机配置，请重新连接飞书。" : "");
            return;
        }
        if (Intent.ACTION_SEND.equals(i.getAction())
                && i.getType() != null
                && i.getType().startsWith("image/")) {
            try {
                Object in = i.getParcelableExtra(Intent.EXTRA_STREAM);
                Uri src = in instanceof Uri ? (Uri) in : null;
                if (src == null && i.getClipData() != null && i.getClipData().getItemCount() == 1)
                    src = i.getClipData().getItemAt(0).getUri();
                receive(src);
            } catch (RuntimeException e) {
                home("未取得这张截图，请从相册重新选择。");
            }
        } else home(locked ? "无法读取本机配置，请重新连接飞书。" : "");
    }

    private void setupUi() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        getWindow().setStatusBarColor(BG);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener(
                (view, insets) -> {
                    view.setPadding(
                            0,
                            insets.getSystemWindowInsetTop(),
                            0,
                            insets.getSystemWindowInsetBottom());
                    return insets;
                });
        body = column();
        body.setPadding(dp(21), dp(26), dp(21), dp(22));
        scroll.addView(body);
        setContentView(scroll);
        ocr = TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
        store = new LedgerStore(this);
        try {
            config = store.read();
        } catch (Exception ex) {
            locked = true;
        }
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher()
                    .registerOnBackInvokedCallback(
                            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
    }

    final void receiveCapture(Bitmap frame) {
        if (scroll == null) setupUi();
        uninterrupted = foreground();
        recognize(null, frame);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        // Retain only the stage. No URI, photo, entered text, order details or credential.
        out.putInt(STAGE, stage);
        super.onSaveInstanceState(out);
    }

    final boolean working() {
        return busy;
    }

    final void refreshCaptureChoice() {
        if (stage == IDLE && !editing && !busy && body != null) home("");
    }

    private void goBack() {
        if (busy) {
            Toast.makeText(this, "正在等待飞书回复，请稍候。", Toast.LENGTH_SHORT).show();
            return;
        }
        if (editing) returnFromSetup();
        else finish();
    }

    // Android 13+ uses the registered OnBackInvokedDispatcher. Retain the legacy callback for API
    // 23–32.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override
    public void onBackPressed() {
        goBack();
    }

    private int dp(int n) {
        return Math.round(getResources().getDisplayMetrics().density * n);
    }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    private LinearLayout row() {
        LinearLayout v = column();
        v.setOrientation(LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    private void add(LinearLayout parent, View v, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top);
        parent.addView(v, p);
    }

    private TextView label(String s, int sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setLineSpacing(dp(2), 1);
        v.setIncludeFontPadding(false);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private void bg(View v, int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        v.setBackground(shape);
    }

    private TextView button(String s, boolean primary, View.OnClickListener listener) {
        TextView b = label(s, 16, primary ? Color.WHITE : GREEN, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(50));
        bg(b, primary ? GREEN : GREY, 14);
        b.setOnClickListener(listener);
        b.setFocusable(true);
        b.setAccessibilityDelegate(
                new View.AccessibilityDelegate() {
                    @Override
                    public void onInitializeAccessibilityNodeInfo(
                            View host, android.view.accessibility.AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(host, info);
                        info.setClassName(Button.class.getName());
                    }
                });
        return b;
    }

    private void header(String title, String subtitle) {
        body.removeAllViews();
        scroll.scrollTo(0, 0);
        add(body, label("截图记账    ·    飞书多维表格", 13, GREEN, true), 0);
        add(body, label(title, 29, INK, true), 13);
        add(body, label(subtitle, 15, MUTED, false), 8);
    }

    private void home(String error) {
        stage = IDLE;
        editing = false;
        results = null;
        batch = null;
        preview = null;
        header(
                "从一张截图开始",
                config == null
                        ? "先试试本机识别。连接自己的账本后，才能把明细和整张图存入飞书。"
                        : "已连接飞书　·　" + (config.member.isEmpty() ? "沿用飞书显示名" : config.member));
        if (!error.isEmpty()) add(body, label(error, 15, 0xff983b19, true), 16);
        LinearLayout card = column();
        card.setPadding(dp(19), dp(20), dp(19), dp(20));
        bg(card, Color.WHITE, 17);
        if (Build.VERSION.SDK_INT >= 24) {
            add(card, label("01   在下拉面板添加「截图记账」", 16, INK, true), 0);
            add(card, label("02   停在付款页，下拉点它并允许截屏", 16, INK, true), 17);
            add(
                    card,
                    label(
                            CaptureSettings.direct(this) || !CaptureSettings.introduced(this)
                                    ? "03   清晰单笔直记，多笔勾选后记账"
                                    : "03   核对明细，点「记入飞书」",
                            16,
                            INK,
                            true),
                    17);
        } else {
            add(card, label("01   截下支付凭证或订单列表", 16, INK, true), 0);
            add(card, label("02   点截图缩略图或相册的分享按钮", 16, INK, true), 17);
            add(card, label("03   选「截图记账」，核对后记入飞书", 16, INK, true), 17);
        }
        add(body, card, 24);
        if (config == null) add(body, button("连接飞书账本", true, v -> setup()), 21);
        if (Build.VERSION.SDK_INT >= 24)
            add(
                    body,
                    button("下拉截屏设置", config != null, v -> CaptureSettings.show(this, null)),
                    config == null ? 10 : 21);
        add(
                body,
                button("选择一张截图", config != null && Build.VERSION.SDK_INT < 24, v -> pick()),
                config == null || Build.VERSION.SDK_INT >= 24 ? 10 : 21);
        if (config != null) {
            add(body, button("打开收支明细", false, v -> open(config.url)), 10);
            add(body, button("账本设置", false, v -> setup()), 10);
        }
        add(
                body,
                label(
                        (Build.VERSION.SDK_INT >= 24
                                        ? "可直接从相册或截图缩略图分享。分享和选图需手动提交。每笔附整张图，账本成员都可看到。"
                                        : "只读你选的图片。点「记入飞书」才向飞书上传明细和完整截图。")
                                + "Google ML Kit 在本机识别文字，并向 Google 发送性能和使用指标。",
                        14,
                        MUTED,
                        false),
                18);
        add(body, button("使用指南与隐私说明", false, v -> open(GUIDE)), 18);
        TextView notice = label("开源许可", 14, GREEN, false);
        notice.setPadding(0, dp(16), 0, dp(16));
        notice.setOnClickListener(v -> licenses());
        add(body, notice, 8);
    }

    private void open(String url) {
        try {
            Intent intent =
                    new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            .addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException ex) {
            Toast.makeText(this, "没有找到能打开此网址的浏览器。", Toast.LENGTH_LONG).show();
        }
    }

    private void tip(String title, String text) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(text)
                .setPositiveButton("知道了", null)
                .show();
    }

    private EditText entry(
            LinearLayout group, String title, String hint, String value, boolean secret) {
        add(group, label(title, 15, INK, true), 18);
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setTextSize(16);
        field.setMinHeight(dp(52));
        field.setTextColor(INK);
        field.setHintTextColor(MUTED);
        int type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        if (secret) type |= InputType.TYPE_TEXT_VARIATION_PASSWORD;
        field.setInputType(type);
        field.setHint(hint);
        field.setText(value);
        field.setSaveEnabled(false);
        if (Build.VERSION.SDK_INT >= 26) {
            field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            field.setImeOptions(
                    field.getImeOptions()
                            | android.view.inputmethod.EditorInfo
                                    .IME_FLAG_NO_PERSONALIZED_LEARNING);
        }
        if (Build.VERSION.SDK_INT >= 30)
            field.setImportantForContentCapture(
                    View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        add(group, field, 2);
        return field;
    }

    private void setup() {
        editing = true;
        header("账本设置", "先在电脑飞书导入 FeishuLedger.base。三项都在你自己的设备上填写。");
        LinearLayout group = column();
        group.setPadding(dp(16), 0, dp(16), dp(17));
        bg(group, Color.WHITE, 16);
        EditText code =
                entry(
                        group,
                        "1   飞书授权码（Key）",
                        config == null ? "粘贴 pt- 开头的整段授权码" : "已保存，留空沿用当前授权码",
                        "",
                        true);
        TextView info = label("ⓘ  去哪里获取授权码？", 14, GREEN, true);
        info.setMinHeight(dp(46));
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setFocusable(true);
        info.setOnClickListener(
                v ->
                        new AlertDialog.Builder(this)
                                .setTitle("获取这份账本的授权码")
                                .setMessage(
                                        "电脑打开你导入的账本，点右上角拼图 → 自定义插件 →"
                                                + " 获取授权码。只有所有者或管理员能生成。请只粘贴到自己的设备。")
                                .setPositiveButton("知道了", null)
                                .setNeutralButton("查看图解", (d, i) -> open(GUIDE + "#key"))
                                .show());
        add(group, info, 0);
        EditText who =
                entry(
                        group,
                        "2   记账人称呼（选填）",
                        "例如小林，留空沿用飞书显示名",
                        config == null ? "" : config.member,
                        false);
        EditText url =
                entry(group, "3   流水表网址", "复制「收支明细」的完整网址", config == null ? "" : config.url, false);
        add(group, label("电脑浏览器打开「家庭流水」→「收支明细」。复制含 /base/ 和 table=tbl… 的地址。", 13, MUTED, false), 4);
        add(body, group, 18);
        TextView status = label("只检查表头，不写入测试账。设置会在本机加密保存。", 14, MUTED, false);
        add(body, status, 13);
        TextView save = button("检查并保存", true, null);
        add(body, save, 15);
        TextView back =
                button(
                        "返回",
                        false,
                        v -> {
                            if (!busy) returnFromSetup();
                        });
        add(body, back, 10);
        TextView remove =
                button(
                        "清除本机设置",
                        false,
                        v -> {
                            if (busy) return;
                            new AlertDialog.Builder(this)
                                    .setTitle("清除本机设置？")
                                    .setMessage("此操作只移除本机的连接信息，飞书里的账单都会保留。")
                                    .setPositiveButton(
                                            "清除",
                                            (d, i) -> {
                                                try {
                                                    store.clear();
                                                    config = null;
                                                    home("");
                                                } catch (Exception e) {
                                                    tip("清除失败", "请在系统设置中清除本应用数据。");
                                                }
                                            })
                                    .setNegativeButton("取消", null)
                                    .show();
                        });
        if (config != null || locked) add(body, remove, 10);
        save.setOnClickListener(
                v -> {
                    if (busy) return;
                    LedgerConfig candidate;
                    try {
                        String token = code.getText().toString().trim();
                        candidate =
                                LedgerConfig.from(
                                        token.isEmpty() && config != null ? config.token : token,
                                        who.getText().toString(),
                                        url.getText().toString());
                        if (batch != null && !batch.canUse(candidate))
                            throw new IllegalArgumentException("这张图已上传。若要换账本，请先结束本次核对。");
                    } catch (IllegalArgumentException e) {
                        status.setTextColor(0xffa14720);
                        status.setText(e.getMessage());
                        return;
                    }
                    busy = true;
                    int id = ++ticket;
                    for (View f : new View[] {code, who, url, save, back, remove})
                        f.setEnabled(false);
                    status.setTextColor(GREEN);
                    status.setText("正在检查流水表字段…");
                    worker.execute(
                            () -> {
                                String error = null;
                                try {
                                    client.check(candidate);
                                    store.write(candidate);
                                } catch (LedgerClient.Failure e) {
                                    error = e.getMessage();
                                } catch (Exception e) {
                                    error = "本机加密保存失败，请检查系统密钥库或清除本机设置后重试。";
                                }
                                final String hint = error;
                                runOnUiThread(
                                        () -> {
                                            if (!active(id)) return;
                                            busy = false;
                                            if (hint == null) {
                                                code.setText("");
                                                config = candidate;
                                                locked = false;
                                                returnFromSetup();
                                            } else {
                                                for (View f :
                                                        new View[] {
                                                            code, who, url, save, back, remove
                                                        }) f.setEnabled(true);
                                                status.setTextColor(0xffa14720);
                                                status.setText(hint);
                                            }
                                        });
                            });
                });
    }

    private void returnFromSetup() {
        editing = false;
        if (results != null) showResults();
        else home("");
    }

    private void licenses() {
        try (BufferedReader r =
                new BufferedReader(new InputStreamReader(getAssets().open("NOTICE.txt")))) {
            StringBuilder t = new StringBuilder();
            String l;
            while ((l = r.readLine()) != null) t.append(l).append('\n');
            new AlertDialog.Builder(this)
                    .setTitle("开源许可与说明")
                    .setMessage(t.toString())
                    .setPositiveButton("关闭", null)
                    .show();
        } catch (IOException ignored) {
        }
    }

    private void pick() {
        Intent i =
                new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .setType("image/*")
                        .addCategory(Intent.CATEGORY_OPENABLE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        try {
            startActivityForResult(i, 48);
        } catch (ActivityNotFoundException ex) {
            home("请在相册里选图，再分享到「截图记账」。");
        }
    }

    @Override
    protected void onActivityResult(int request, int code, Intent data) {
        super.onActivityResult(request, code, data);
        if (request == 48 && code == RESULT_OK && data != null) receive(data.getData());
    }

    private boolean active(int t) {
        return t == ticket && !isFinishing() && !isDestroyed();
    }

    private void message(int t, String m) {
        runOnUiThread(
                () -> {
                    if (active(t)) home(m);
                });
    }

    private void receive(Uri uri) {
        if (uri == null || !"content".equals(uri.getScheme()) || uri.getAuthority() == null) {
            home("没有取得可读图片。请用系统的分享按钮，或从相册重新选择。");
            return;
        }
        recognize(uri, null);
    }

    private void recognize(Uri uri, Bitmap frame) {
        boolean captured = frame != null;
        boolean tryDirect = captured && config != null && CaptureSettings.direct(this);
        int job = ++ticket;
        stage = REVIEW;
        results = null;
        batch = null;
        preview = null;
        lastError = "";
        header("正在读取截图", "本机提取文字，再识别金额、商家和分类。");
        add(body, new ProgressBar(this), 52);
        worker.execute(
                () -> {
                    try (ReceiptImage source =
                            captured
                                    ? ReceiptImage.fromCapture(frame)
                                    : ReceiptImage.open(getContentResolver(), uri)) {
                        if (rules == null) rules = new RuleEngine(getAssets().open("rules.json"));
                        String text = source.recognize(ocr, 1f);
                        if (captured && text.trim().isEmpty()) {
                            message(job, "没有读到文字，页面可能禁止截屏。请换到可截图的订单详情页，或分享已有凭证。");
                            return;
                        }
                        boolean clear = false;
                        List<RuleEngine.Draft> original;
                        try {
                            original = rules.parse(text);
                        } catch (Exception | StackOverflowError badText) {
                            original = new ArrayList<>();
                            original.add(new RuleEngine.Draft("商家未识别", "", "其他", "支出", true));
                        }
                        List<RuleEngine.Draft> chosen = original;
                        boolean reread = captured || original.size() > 1 || text.contains("全部订单");
                        for (RuleEngine.Draft d : original)
                            if (d.amount.matches("[0-9]{3,}") || d.amount.isEmpty()) reread = true;
                        if (reread) {
                            float scale = captured ? source.captureScale() : source.secondScale();
                            if (captured && RuleEngine.mayOverlapSuffix(original))
                                scale = Math.min(.90f, scale);
                            try {
                                String other = source.recognize(ocr, scale);
                                List<RuleEngine.Draft> second = rules.parse(other);
                                boolean matches =
                                        tryDirect
                                                && CapturePolicy.agrees(
                                                        text, original, other, second);
                                if (captured
                                        && CapturePolicy.checkShop(text, original, other, second)) {
                                    // Use a distinct, smaller scale to change character sampling.
                                    String thirdText =
                                            source.recognize(ocr, scale > 1f ? .78f : .92f);
                                    List<RuleEngine.Draft> third = rules.parse(thirdText);
                                    if (CapturePolicy.agrees(other, second, thirdText, third)) {
                                        matches = tryDirect;
                                        original = third;
                                    } else if (CapturePolicy.agrees(
                                            text, original, thirdText, third)) {
                                        matches = tryDirect;
                                        second = third;
                                    }
                                }
                                chosen = RuleEngine.reconcile(original, second, scale > 1);
                                clear =
                                        matches
                                                && chosen.get(0).hint.isEmpty()
                                                && !chosen.get(0).repairedSuffix;
                            } catch (InterruptedException ex) {
                                Thread.currentThread().interrupt();
                                return;
                            } catch (Exception e) {
                                for (RuleEngine.Draft d : original) {
                                    d.review = true;
                                    d.hint = "仅一次读数，请核对";
                                }
                            }
                        } else for (RuleEngine.Draft d : original) RuleEngine.correctSuffix(d);
                        final boolean verified = clear;
                        final List<RuleEngine.Draft> output = chosen;
                        ReceiptImage.Attachment photo = source.attachment();
                        final LedgerClient.Batch fresh = new LedgerClient.Batch(photo.jpeg);
                        runOnUiThread(
                                () -> {
                                    if (active(job)) {
                                        batch = fresh;
                                        preview = photo.preview;
                                        results = output;
                                        if (CapturePolicy.shouldSend(
                                                captured,
                                                config != null,
                                                CaptureSettings.direct(this),
                                                uninterrupted && foreground(),
                                                verified)) save();
                                        else showResults();
                                    }
                                });
                    } catch (ReceiptImage.TooLarge e) {
                        message(job, "图片超出本机处理能力，请分屏截图后逐张分享。");
                    } catch (IOException | SecurityException e) {
                        message(job, "这次分享没有附上可读图片。请点下方按钮从相册选一张图。");
                    } catch (Exception | StackOverflowError e) {
                        message(job, "无法识别这张截图，请换一张清晰的单笔订单图。");
                    }
                });
    }

    private CheckBox check(String name) {
        CheckBox c = new CheckBox(this);
        c.setButtonTintList(ColorStateList.valueOf(GREEN));
        c.setMinHeight(dp(48));
        c.setMinWidth(dp(46));
        c.setContentDescription(name);
        c.setTextColor(GREEN);
        return c;
    }

    private boolean saved(int index) {
        return batch.saved.containsKey(index);
    }

    private void picture() {
        ImageView photo = new ImageView(this);
        photo.setImageBitmap(preview);
        photo.setAdjustViewBounds(true);
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photo.setContentDescription("本次上传的完整截图");
        AlertDialog dialog =
                new AlertDialog.Builder(this)
                        .setView(photo)
                        .setPositiveButton("返回核对", null)
                        .create();
        if (dialog.getWindow() != null)
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }

    private void showResults() {
        header("核对明细", "点一笔可修改。上传整张图，账本成员也能看到未选中的内容。");
        TextView image = label("查看整张截图", 14, GREEN, true);
        image.setMinHeight(dp(44));
        image.setGravity(Gravity.CENTER_VERTICAL);
        image.setOnClickListener(v -> picture());
        add(body, image, 0);
        if (!batch.saved.isEmpty()) {
            add(body, label("已写入 " + batch.saved.size() + " 笔，重试会跳过这些记录。", 15, GREEN, true), 8);
        }
        if (!lastError.isEmpty()) {
            add(body, label(lastError, 15, 0xff993e15, true), 12);
            if (config != null) add(body, button("先查看飞书流水", false, v -> open(config.url)), 10);
        }
        boxes.clear();
        all = null;
        changing = true;
        if (results.size() > 1) {
            all = check("全选");
            all.setText("全选");
            all.setTextSize(16);
            all.setTypeface(Typeface.DEFAULT_BOLD);
            all.setOnCheckedChangeListener(
                    (v, checked) -> {
                        if (changing) return;
                        changing = true;
                        for (int i = 0; i < boxes.size(); i++)
                            if (!saved(i)) {
                                results.get(i).selected = checked;
                                boxes.get(i).setChecked(checked);
                            }
                        changing = false;
                        refresh();
                    });
            add(body, all, 0);
        }
        for (int index = 0; index < results.size(); index++) {
            RuleEngine.Draft d = results.get(index);
            boolean done = saved(index);
            if (done) d.selected = false;
            LinearLayout card = row();
            card.setPadding(dp(6), dp(14), dp(13), dp(14));
            bg(card, done ? GREY : Color.WHITE, 16);
            CheckBox c = check("选择" + d.shop);
            c.setChecked(d.selected);
            c.setEnabled(!done);
            c.setOnCheckedChangeListener(
                    (v, checked) -> {
                        d.selected = checked;
                        if (!changing) refresh();
                    });
            boxes.add(c);
            card.addView(c, new LinearLayout.LayoutParams(dp(46), dp(50)));
            LinearLayout center = column();
            TextView name = label(d.shop, 16, INK, true);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            add(center, name, 0);
            add(
                    center,
                    label(
                            done ? "已入账" : d.flow + " · " + d.category + (d.review ? " · 请核对" : ""),
                            13,
                            done ? GREEN : d.review ? 0xff99511e : MUTED,
                            false),
                    5);
            if (!done && batch.failedIndex == index)
                add(
                        center,
                        label(batch.unconfirmed ? "待核实 · 请先查飞书" : "写入失败", 13, 0xff993e15, true),
                        5);
            if (!done && !d.hint.isEmpty()) add(center, label(d.hint, 12, 0xff99511e, false), 5);
            card.addView(center, new LinearLayout.LayoutParams(0, -2, 1));
            TextView a =
                    label(
                            d.amount.isEmpty()
                                    ? (d.amountOptions.isEmpty() ? "补金额" : "选金额")
                                    : "¥" + d.amount,
                            18,
                            GREEN,
                            true);
            a.setPadding(dp(7), 0, 0, 0);
            card.addView(a);
            if (!done) card.setOnClickListener(v -> openDraft(d));
            add(body, card, 10);
            if (!done && !d.amountOptions.isEmpty()) addAmounts(d);
        }
        summary = label("", 17, INK, true);
        add(body, summary, 21);
        if (config != null)
            add(
                    body,
                    label(
                            "记账人　" + (config.member.isEmpty() ? "飞书显示名" : config.member),
                            14,
                            MUTED,
                            false),
                    6);
        submit =
                button(
                        config == null ? "连接飞书账本" : "记入飞书",
                        true,
                        v -> {
                            if (config == null) setup();
                            else save();
                        });
        add(body, submit, 17);
        changing = false;
        refresh();
        if (config != null) add(body, button("账本设置", false, v -> setup()), 10);
        add(body, button("重新选图", false, v -> pick()), 10);
        add(body, label("同一笔消费若从不同页面记过，请取消勾选。", 13, MUTED, false), 15);
    }

    private void chooseAmount(RuleEngine.Draft d, String price) {
        if (!d.amountOptions.contains(price) || busy) return;
        d.amount = price;
        d.selected = true;
        if (d.hint.startsWith("点选要记的金额") || d.hint.startsWith("已填入候选金额")) d.hint = "";
        showResults();
    }

    private void openDraft(RuleEngine.Draft d) {
        if (d.amount.isEmpty() && !d.amountOptions.isEmpty()) amountDialog(d);
        else edit(d);
    }

    private void amountDialog(RuleEngine.Draft d) {
        int count = d.amountOptions.size();
        String[] items = new String[count + 1];
        for (int i = 0; i < count; i++) items[i] = "¥" + d.amountOptions.get(i);
        items[count] = "手动输入";
        AlertDialog dialog =
                new AlertDialog.Builder(this)
                        .setTitle("选择要记的金额")
                        .setItems(
                                items,
                                (ignored, i) -> {
                                    if (i == count) edit(d);
                                    else chooseAmount(d, d.amountOptions.get(i));
                                })
                        .setNegativeButton("取消", null)
                        .create();
        if (dialog.getWindow() != null)
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }

    // Keep the first choices in view. A long receipt can still open the full list.
    private void addAmounts(RuleEngine.Draft d) {
        int count = d.amountOptions.size();
        boolean more = count > 5;
        int prices = more ? 4 : count;
        int total = prices + (more ? 2 : 1);
        LinearLayout line = null;
        for (int i = 0; i < total; i++) {
            if (i % 2 == 0) {
                line = row();
                add(body, line, 6);
            }
            TextView choice;
            if (i < prices) {
                String price = d.amountOptions.get(i);
                boolean chosen =
                        !d.amount.isEmpty()
                                && new BigDecimal(price).compareTo(new BigDecimal(d.amount)) == 0;
                choice = button("¥" + price, chosen, v -> chooseAmount(d, price));
                choice.setSelected(chosen);
                choice.setContentDescription((chosen ? "已选金额 " : "选择金额 ") + price + " 元");
            } else if (i == total - 1) {
                choice = button("手动输入", false, v -> edit(d));
            } else {
                choice = button("全部 " + count + " 个金额", false, v -> amountDialog(d));
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            if (i % 2 != 0) p.leftMargin = dp(6);
            line.addView(choice, p);
        }
    }

    private void refresh() {
        int selected = 0, unknown = 0;
        BigDecimal paid = BigDecimal.ZERO, received = BigDecimal.ZERO;
        for (int i = 0; i < results.size(); i++) {
            RuleEngine.Draft d = results.get(i);
            if (saved(i) || !d.selected) continue;
            selected++;
            if (!LedgerClient.valid(d)) {
                unknown++;
                continue;
            }
            BigDecimal v = new BigDecimal(d.amount);
            if (d.flow.equals("收入")) received = received.add(v);
            else paid = paid.add(v);
        }
        changing = true;
        if (all != null)
            all.setChecked(selected > 0 && selected == results.size() - batch.saved.size());
        changing = false;
        summary.setText(
                getString(
                        R.string.summary,
                        selected,
                        paid.setScale(2).toPlainString(),
                        received.signum() > 0 ? "　收入 ¥" + received.setScale(2).toPlainString() : "",
                        unknown > 0 ? "\n有 " + unknown + " 笔待补全，请点开修改" : ""));
        if (config != null) {
            submit.setText(selected > 0 ? "记入飞书 · " + selected + " 笔" : "请勾选明细");
            submit.setEnabled(selected > 0);
            submit.setAlpha(selected > 0 ? 1f : .55f);
        }
    }

    private void save() {
        if (busy || config == null || batch == null) return;
        for (RuleEngine.Draft d : results)
            if (d.selected && !LedgerClient.valid(d)) {
                openDraft(d);
                return;
            }
        int job = ++ticket;
        busy = true;
        stage = SUBMITTED;
        LedgerConfig target = config;
        LedgerClient.Batch sending = batch;
        List<RuleEngine.Draft> items = results;
        header("正在记账", "正在将整张截图和选中的明细发送至飞书。请等到出现回执。");
        add(body, new ProgressBar(this), 44);
        worker.execute(
                () -> {
                    String issue = "";
                    try {
                        client.save(target, sending, items);
                    } catch (LedgerClient.Failure e) {
                        issue = e.getMessage();
                    } catch (RuntimeException e) {
                        issue = "未能确认全部结果，请先查看飞书，再决定是否重试。";
                    }
                    final String text = issue;
                    runOnUiThread(
                            () -> {
                                if (!active(job)) return;
                                busy = false;
                                lastError = text;
                                if (!text.isEmpty()) {
                                    showResults();
                                    return;
                                }
                                stage = CONFIRMED;
                                String destination = batch.url(target);
                                header("已记账 " + batch.saved.size() + " 笔", "飞书已确认写入，每笔都附有这张截图。");
                                for (Integer i : batch.saved.keySet()) {
                                    RuleEngine.Draft d = results.get(i);
                                    add(
                                            body,
                                            label(
                                                    d.shop + "　" + d.flow + " ¥" + d.amount,
                                                    17,
                                                    INK,
                                                    true),
                                            16);
                                }
                                add(body, button("查看账单", true, v -> open(destination)), 26);
                                add(body, button("完成", false, v -> finish()), 10);
                                add(body, button("再记一张", false, v -> home("")), 10);
                                results = null;
                                batch = null;
                                preview = null;
                            });
                });
    }

    private void edit(RuleEngine.Draft d) {
        LinearLayout box = column();
        box.setPadding(dp(22), dp(8), dp(22), 0);
        EditText shop = new EditText(this);
        shop.setHint("商家");
        shop.setText(d.shop);
        shop.setSingleLine();
        add(box, shop, 0);
        EditText amount = new EditText(this);
        amount.setHint("金额");
        amount.setText(d.amount);
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        add(box, amount, 8);
        Spinner cat = new Spinner(this);
        cat.setAdapter(
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, CATS));
        cat.setSelection(Math.max(0, Arrays.asList(CATS).indexOf(d.category)));
        add(box, cat, 12);
        AlertDialog alert =
                new AlertDialog.Builder(this)
                        .setTitle("修改明细")
                        .setView(box)
                        .setPositiveButton("确定", null)
                        .setNegativeButton("取消", null)
                        .show();
        if (alert.getWindow() != null)
            alert.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        alert.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(
                        v -> {
                            String num = amount.getText().toString().trim(),
                                    store = shop.getText().toString().trim();
                            if (!num.matches("[0-9]{1,8}(?:\\.[0-9]{1,2})?")
                                    || new BigDecimal(num).signum() < 0) {
                                amount.setError("请输入非负金额，最多两位小数");
                                return;
                            }
                            if (store.isEmpty() || store.length() > 80) {
                                shop.setError("请填写不超过 80 个字的商家");
                                return;
                            }
                            d.shop = store;
                            d.amount = new BigDecimal(num).setScale(2).toPlainString();
                            d.category = (String) cat.getSelectedItem();
                            d.flow = cat.getSelectedItemPosition() >= 10 ? "收入" : "支出";
                            d.review = false;
                            d.amountOptions.clear();
                            d.hint = "";
                            d.selected = true;
                            alert.dismiss();
                            showResults();
                        });
    }

    @Override
    protected void onDestroy() {
        ticket++;
        if (ocr != null) ocr.close();
        worker.shutdownNow();
        super.onDestroy();
    }
}
