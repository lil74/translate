package com.example.bilingualreader.ui.lookup;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.annotation.*;
import com.example.bilingualreader.R;
import com.example.bilingualreader.ui.BaseFragment;
import com.example.bilingualreader.ui.reader.TextPronunciation;
import com.example.bilingualreader.viewmodel.*;
import java.util.concurrent.Future;

/** A separate destination; the search page and its input remain on the back stack. */
public final class WordDetailFragment extends BaseFragment {
  private Future<?> pending;
  private TextPronunciation voice;
  private LookupViewModel vm;
  public WordDetailFragment(){super(R.layout.fragment_word_detail);}
  public static WordDetailFragment create(String word){
    return create(word, com.example.bilingualreader.translation.LookupQuery.EN_TO_ZH);
  }
  public static WordDetailFragment create(String word, int direction){
    WordDetailFragment page=new WordDetailFragment();Bundle args=new Bundle();args.putString("word",word);args.putInt("direction",direction);page.setArguments(args);return page;
  }
  @Override public void onViewCreated(@NonNull View view,@Nullable Bundle state){
    super.onViewCreated(view,state);
    String word=requireArguments().getString("word","");
    ((TextView)view.findViewById(R.id.word_title)).setText(word);
    vm=models().get(LookupViewModel.class);
    boolean dictionary = direction() == 1;
    java.util.Locale locale = pronunciationLocale(word);
    ImageButton speak = view.findViewById(R.id.word_speak);
    if (locale != null) {
    voice=new TextPronunciation(requireContext(),locale,status->{
      if(getView()!=view)return;
      boolean playing = status == TextPronunciation.State.SPEAKING;
      speak.setImageResource(playing ? R.drawable.ic_stop_pronounce : R.drawable.ic_pronounce);
      speak.setContentDescription(playing ? "停止" : "朗读");
      if(status==TextPronunciation.State.UNAVAILABLE)
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setMessage("请在手机文字转语音设置中安装"
                +locale.getDisplayLanguage(java.util.Locale.SIMPLIFIED_CHINESE)+"语音")
            .setNegativeButton("取消", null)
            .setPositiveButton("打开设置", (dialog, which) -> {
              if (!voice.openVoiceSettings(requireContext()))
                Toast.makeText(requireContext(), R.string.selection_voice_settings_missing,
                    Toast.LENGTH_LONG).show();
            }).show();
      if(status==TextPronunciation.State.ERROR)
        Toast.makeText(requireContext(),R.string.selection_voice_error,Toast.LENGTH_SHORT).show();
    });
    speak.setOnClickListener(v->voice.play(word));
    } else {
      speak.setVisibility(View.GONE);
    }
    if (!dictionary) {
      ((TextView)view.findViewById(R.id.word_meaning_label)).setText("译文");
      view.findViewById(R.id.word_phonetic).setVisibility(View.GONE);
      view.findViewById(R.id.word_tags).setVisibility(View.GONE);
    }
    view.findViewById(R.id.word_retry).setOnClickListener(v->online(word));
    vm.result.observe(getViewLifecycleOwner(),result->{
      if(result==null)return;
      boolean loading=result.status==UiState.Status.LOADING;
      view.findViewById(R.id.word_loading).setVisibility(loading?View.VISIBLE:View.GONE);
      view.findViewById(R.id.word_retry).setVisibility(result.status==UiState.Status.ERROR?View.VISIBLE:View.GONE);
      ((TextView)view.findViewById(R.id.word_meaning)).setText(loading?"正在查询…":result.status==UiState.Status.SUCCESS?(vm.submitted!=null && vm.submitted.binding.demo?"【模拟译文】\n":"")+DictionaryText.format(DictionaryText.chineseOnly(result.data)):result.message);
    });
    if (vm.result.getValue() != null) return;
    if (!dictionary) { online(word); return; }
    pending=LocalDictionary.find(requireContext(),word,entry->{
      if(getView()!=view)return;
      if(entry==null){online(word);return;}
      view.findViewById(R.id.word_loading).setVisibility(View.GONE);
      ((TextView)view.findViewById(R.id.word_phonetic)).setText(entry.phonetic.isEmpty()?"":"/"+entry.phonetic+"/");
      showTags(view.findViewById(R.id.word_tags), tags(entry.tags));
      ((TextView)view.findViewById(R.id.word_meaning)).setText(DictionaryText.format(entry.meaning));
    },error->{if(getView()==view)online(word);});
  }
  private void showTags(com.google.android.material.chip.ChipGroup group, String labels) {
    for (String label : labels.trim().split("\\s+")) {
      if (label.isEmpty()) continue;
      com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(requireContext());
      chip.setText(label);
      chip.setClickable(false);
      chip.setFocusable(false);
      chip.setChipBackgroundColorResource(android.R.color.transparent);
      int color = com.google.android.material.color.MaterialColors.getColor(group, R.attr.paletteMuted);
      chip.setTextColor(color);
      chip.setChipStrokeColor(android.content.res.ColorStateList.valueOf(color));
      chip.setChipStrokeWidth(getResources().getDisplayMetrics().density);
      group.addView(chip);
    }
    group.setVisibility(group.getChildCount() > 0 ? View.VISIBLE : View.GONE);
  }

  private static String tags(String tags){
    return tags.replace("cet4","四级").replace("cet6","六级").replace("gk","高考").replace("zk","中考").replace("ky","考研").replace("ielts","雅思").replace("toefl","托福").replace("gre","GRE");
  }
  private java.util.Locale pronunciationLocale(String word) {
    try {
      String language = com.example.bilingualreader.translation.LookupQuery.source(word, direction());
      return java.util.Locale.forLanguageTag("en".equals(language) ? "en-US" : language);
    } catch (com.example.bilingualreader.contract.model.AppException ignored) {
      return null;
    }
  }

  private int direction() { return requireArguments().getInt("direction", 1); }
  private void online(String word){
    try{vm.input=word;vm.direction=direction();vm.translate(vm.prepare());}
    catch(com.example.bilingualreader.contract.model.AppException error){vm.result.setValue(UiState.error(error.getUserMessage()));}
  }
  @Override public void onResume(){super.onResume();requireActivity().findViewById(R.id.toolbar).setVisibility(View.VISIBLE);host().page("单词详情",true);}
  @Override public void onStop(){if(voice!=null)voice.stop();if(!requireActivity().isChangingConfigurations())vm.stop();super.onStop();}
  @Override public void onDestroyView(){if(pending!=null)pending.cancel(true);if(voice!=null)voice.close();voice=null;super.onDestroyView();}
}
