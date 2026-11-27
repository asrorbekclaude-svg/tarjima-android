package uz.tarjima.subtitr;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_PERMS = 10;
    private static final int REQ_PROJECTION = 11;

    private RadioButton srcPhone, srcMic, engGoogle, engVosk;
    private Spinner srcSpin, dstSpin;
    private CheckBox showOriginal;
    private SeekBar sizeBar;
    private TextView sizeLabel, status;
    private ProgressBar progress;
    private Button startBtn, stopBtn, modelBtn;
    private SharedPreferences prefs;
    private boolean downloading;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        buildUi();
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView title(LinearLayout parent, String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(16);
        tv.setTextColor(Color.DKGRAY);
        tv.setPadding(0, dp(14), 0, dp(4));
        parent.addView(tv);
        return tv;
    }

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(12), dp(18), dp(24));
        sv.addView(col);

        TextView head = new TextView(this);
        head.setText("Videodagi nutqni (ruscha, inglizcha, turkcha, o'zbekcha) jonli eshitib, tanlangan tilda subtitr qilib ko'rsatadi.");
        head.setTextSize(15);
        col.addView(head);

        title(col, "Video tili (nima eshitiladi)");
        srcSpin = makeSpinner(Langs.SRC_NAMES, Langs.indexOf(Langs.SRC_CODES, prefs.getString("lang", "ru")));
        col.addView(srcSpin);
        title(col, "Subtitr tili (nimaga tarjima qilinadi)");
        dstSpin = makeSpinner(Langs.DST_NAMES, Langs.indexOf(Langs.DST_CODES, prefs.getString("target", "uz")));
        col.addView(dstSpin);

        title(col, "Qaysi ovozni eshitsin");
        RadioGroup sg = new RadioGroup(this);
        srcPhone = new RadioButton(this);
        srcPhone.setText("Telefondagi video ovozi (tavsiya)");
        srcPhone.setId(View.generateViewId());
        srcMic = new RadioButton(this);
        srcMic.setText("Mikrofon (televizor, kompyuter va h.k.)");
        srcMic.setId(View.generateViewId());
        sg.addView(srcPhone);
        sg.addView(srcMic);
        col.addView(sg);
        boolean canCapture = Build.VERSION.SDK_INT >= 29;
        srcPhone.setEnabled(canCapture);
        if (!canCapture || prefs.getBoolean("mic", false)) srcMic.setChecked(true); else srcPhone.setChecked(true);
        if (!canCapture) srcPhone.setText("Telefondagi video ovozi (Android 10+ kerak)");

        title(col, "Nutqni tanish usuli");
        RadioGroup eg = new RadioGroup(this);
        engGoogle = new RadioButton(this);
        engGoogle.setText("Google — aniqroq (Android 13+)");
        engGoogle.setId(View.generateViewId());
        engVosk = new RadioButton(this);
        engVosk.setText("Vosk — oflayn, model yuklanadi");
        engVosk.setId(View.generateViewId());
        eg.addView(engGoogle);
        eg.addView(engVosk);
        col.addView(eg);
        boolean canGoogle = Build.VERSION.SDK_INT >= 33;
        engGoogle.setEnabled(canGoogle);
        if (!canGoogle) engGoogle.setText("Google — aniqroq (Android 13+ kerak)");
        if (canGoogle && "google".equals(prefs.getString("engine", "google"))) engGoogle.setChecked(true);
        else engVosk.setChecked(true);
        eg.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup g, int id) {
                prefs.edit().putString("engine", engGoogle.isChecked() ? "google" : "vosk").apply();
                refresh();
            }
        });

        title(col, "Subtitr o'lchami");
        sizeLabel = new TextView(this);
        col.addView(sizeLabel);
        sizeBar = new SeekBar(this);
        sizeBar.setMax(26);
        sizeBar.setProgress(prefs.getInt("size", 20) - 12);
        sizeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                sizeLabel.setText((p + 12) + " sp");
            }

            public void onStartTrackingTouch(SeekBar s) {
            }

            public void onStopTrackingTouch(SeekBar s) {
                prefs.edit().putInt("size", s.getProgress() + 12).apply();
            }
        });
        sizeLabel.setText((sizeBar.getProgress() + 12) + " sp");
        col.addView(sizeBar);

        showOriginal = new CheckBox(this);
        showOriginal.setText("Asl matnni ham kichik qilib ko'rsatish");
        showOriginal.setChecked(prefs.getBoolean("orig", true));
        col.addView(showOriginal);

        modelBtn = new Button(this);
        modelBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                downloadModel();
            }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(16);
        col.addView(modelBtn, mlp);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        col.addView(progress);

        startBtn = new Button(this);
        startBtn.setText("▶  Boshlash");
        startBtn.setTextSize(18);
        startBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                start();
            }
        });
        col.addView(startBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)));

        stopBtn = new Button(this);
        stopBtn.setText("■  To'xtatish");
        stopBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startService(new Intent(MainActivity.this, SubtitleService.class).setAction(SubtitleService.ACTION_STOP));
                v.postDelayed(new Runnable() {
                    public void run() {
                        refresh();
                    }
                }, 500);
            }
        });
        col.addView(stopBtn);

        status = new TextView(this);
        status.setPadding(0, dp(12), 0, 0);
        status.setGravity(Gravity.START);
        col.addView(status);

        TextView help = new TextView(this);
        help.setTextSize(13);
        help.setTextColor(Color.GRAY);
        help.setPadding(0, dp(16), 0, 0);
        help.setText("Qanday ishlatiladi:\n"
                + "1) Video tilini tanlang. «Google» usuli eng aniq; «Vosk» uchun modelni bir marta yuklab oling.\n"
                + "2) «Boshlash» ni bosing va ruxsatlarni bering.\n"
                + "3) YouTube yoki boshqa ilovada videoni oching. Subtitr ekranning pastida chiqadi; "
                + "uni barmoq bilan yuqoriga-pastga surish mumkin.\n\n"
                + "Eslatma: nutqni tanish telefonning o'zida ishlaydi, tarjima uchun internet kerak. "
                + "Ba'zi ilovalar (masalan Netflix, ayrim brauzerlar) o'z ovozini ushlashga ruxsat bermaydi. "
                + "Unda «Mikrofon» rejimini tanlang.");
        col.addView(help);

        setContentView(sv);
    }

    private String lang() {
        return Langs.SRC_CODES[Math.max(0, srcSpin.getSelectedItemPosition())];
    }

    private String target() {
        return Langs.DST_CODES[Math.max(0, dstSpin.getSelectedItemPosition())];
    }

    private Spinner makeSpinner(String[] names, int sel) {
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad);
        sp.setSelection(sel);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (srcSpin == null || dstSpin == null || engGoogle == null) return;
                prefs.edit().putString("lang", lang()).putString("target", target()).apply();
                refresh();
            }

            public void onNothingSelected(AdapterView<?> p) {
            }
        });
        return sp;
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        boolean modelReady = ModelManager.isReady(this, lang());
        boolean google = engGoogle.isChecked();
        boolean ready = google || modelReady;
        String name = Langs.SRC_NAMES[Langs.indexOf(Langs.SRC_CODES, lang())].toLowerCase();
        modelBtn.setText(modelReady ? "Vosk model tayyor (" + name + ") — qayta yuklash"
                : "⬇  Vosk " + name + " modelni yuklab olish (" + ModelManager.sizeLabel(lang()) + ")"
                + (google ? "\n(ixtiyoriy: Google ishlamasa zaxira)" : ""));
        modelBtn.setEnabled(!downloading);
        startBtn.setEnabled(ready && !downloading && !SubtitleService.running);
        stopBtn.setEnabled(SubtitleService.running);
        if (SubtitleService.running) status.setText("Ishlayapti. Endi videoni oching.");
        else if (!ready) status.setText("Avval modelni yuklab oling (internet kerak, faqat bir marta).");
        else status.setText("Tayyor.");
    }

    private void downloadModel() {
        downloading = true;
        progress.setProgress(0);
        progress.setVisibility(View.VISIBLE);
        status.setText("Yuklanmoqda…");
        refresh();
        final String lg = lang();
        final Context ctx = getApplicationContext();
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                try {
                    ModelManager.download(ctx, lg, new ModelManager.Progress() {
                        public void onProgress(final int p) {
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    progress.setProgress(p);
                                    status.setText(p < 90 ? "Yuklanmoqda… " + p + "%" : "Ochilmoqda…");
                                }
                            });
                        }
                    });
                } catch (Exception e) {
                    err = e.getMessage();
                }
                final String fe = err;
                runOnUiThread(new Runnable() {
                    public void run() {
                        downloading = false;
                        progress.setVisibility(View.GONE);
                        refresh();
                        if (fe != null) status.setText("Xato: " + fe + "\nInternetni tekshirib, qayta urinib ko'ring.");
                    }
                });
            }
        }).start();
    }

    private void start() {
        prefs.edit().putBoolean("mic", srcMic.isChecked()).putBoolean("orig", showOriginal.isChecked()).apply();

        List<String> need = new ArrayList<String>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("askedNotif", false)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
            prefs.edit().putBoolean("askedNotif", true).apply();
        }
        if (!need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), REQ_PERMS);
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            status.setText("«Boshqa ilovalar ustida ko'rsatish» ruxsatini yoqing, keyin qaytib «Boshlash» ni bosing.");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        if (srcMic.isChecked()) {
            launchService(Activity.RESULT_OK, null, true);
        } else {
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            status.setText("Keyingi oynada «Hozir boshlash» ni bosing.");
            startActivityForResult(mpm.createScreenCaptureIntent(), REQ_PROJECTION);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_PERMS) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            start();
        } else {
            status.setText("Ovozni eshitish uchun «Mikrofon/ovoz yozish» ruxsati kerak.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PROJECTION) return;
        if (resultCode == Activity.RESULT_OK && data != null) {
            launchService(resultCode, data, false);
        } else {
            status.setText("Ruxsat berilmadi.");
        }
    }

    private void launchService(int code, Intent data, boolean mic) {
        Intent i = new Intent(this, SubtitleService.class)
                .setAction(SubtitleService.ACTION_START)
                .putExtra(SubtitleService.EXTRA_RESULT_CODE, code)
                .putExtra(SubtitleService.EXTRA_USE_MIC, mic)
                .putExtra(SubtitleService.EXTRA_LANG, lang())
                .putExtra(SubtitleService.EXTRA_TARGET, target())
                .putExtra(SubtitleService.EXTRA_ENGINE, engGoogle.isChecked() ? "google" : "vosk")
                .putExtra(SubtitleService.EXTRA_TEXT_SIZE, (float) (sizeBar.getProgress() + 12))
                .putExtra(SubtitleService.EXTRA_SHOW_ORIGINAL, showOriginal.isChecked());
        if (data != null) i.putExtra(SubtitleService.EXTRA_DATA, data);
        startForegroundService(i);
        status.setText("Ishga tushdi. Endi videoni oching.");
        startBtn.setEnabled(false);
        stopBtn.setEnabled(true);
        moveTaskToBack(true);
    }
}
