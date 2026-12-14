package com.example.bilingualreader.ui.settings;

import android.content.Context;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.bilingualreader.ui.reader.TextPronunciation;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.Locale;

final class PronunciationDialog {
  static void show(Context context) {
    LinearLayout rows = new LinearLayout(context);
    rows.setOrientation(LinearLayout.VERTICAL);
    int padding = Math.round(24 * context.getResources().getDisplayMetrics().density);
    rows.setPadding(padding, 0, padding, 0);
    Locale[] languages = {Locale.US, Locale.JAPAN, Locale.KOREA};
    String[] labels = {"英语", "日语", "韩语"};
    String[] samples = {"Hello", "コーヒー", "안녕하세요"};
    TextPronunciation[] voices = new TextPronunciation[languages.length];
    for (int i = 0; i < languages.length; i++) {
      int index = i;
      Button preview = new Button(context);
      preview.setText("试听" + labels[i] + " · " + samples[i]);
      TextView status = new TextView(context);
      status.setText("未检测");
      voices[i] = new TextPronunciation(context, languages[i], state -> {
        switch (state) {
          case PREPARING: status.setText("正在准备"); break;
          case SPEAKING: status.setText("语音可用 · 正在播放"); break;
          case UNAVAILABLE: status.setText("缺少可用语音，请打开语音设置"); break;
          case ERROR: status.setText("播放失败，请重试"); break;
          case IDLE:
            if ("语音可用 · 正在播放".contentEquals(status.getText())) status.setText("语音可用");
            break;
        }
      });
      preview.setOnClickListener(v -> {
        for (TextPronunciation voice : voices) if (voice != voices[index]) voice.stop();
        voices[index].play(samples[index]);
      });
      rows.addView(preview);
      rows.addView(status);
    }
    new MaterialAlertDialogBuilder(context)
        .setTitle("语音与发音")
        .setView(rows)
        .setNeutralButton("打开语音设置", (dialog, which) -> voices[0].openVoiceSettings(context))
        .setPositiveButton("关闭", null)
        .setOnDismissListener(dialog -> {
          for (TextPronunciation voice : voices) voice.close();
        }).show();
  }
}
