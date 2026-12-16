package com.example.bilingualreader.ui.lookup;

import android.content.*;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import androidx.annotation.*;
import com.example.bilingualreader.R;
import com.example.bilingualreader.contract.model.AppException;
import com.example.bilingualreader.translation.LookupQuery;
import com.example.bilingualreader.ui.BaseFragment;
import com.example.bilingualreader.viewmodel.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.Future;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.List;

public final class LookupFragment extends BaseFragment {
  private static final ExecutorService MORPHOLOGY = Executors.newSingleThreadExecutor();
  private LookupViewModel vm;
  private EditText input;
  private final Handler suggestionsHandler=new Handler(Looper.getMainLooper());
  private Future<?> suggestionsTask;
  private long suggestionsGeneration;
  private String analyzedText;
  private int analyzedDirection;
  private String analyzedLanguage;
  private List<EastAsianLookup.Candidate> analyzedCandidates;

  public LookupFragment() {
    super(R.layout.fragment_lookup);
  }

  @Override
  public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
    super.onViewCreated(view, state);
    vm = models().get(LookupViewModel.class);
    input = view.findViewById(R.id.lookup_input);
    input.setText(vm.input);
    // Discard history saved by older builds; this screen is memory-only.
    requireContext().getSharedPreferences("lookup_history", Context.MODE_PRIVATE).edit().clear().apply();
    bindLanguageButtons(view);
    input.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          public void onTextChanged(CharSequence s, int start, int before, int count) {
            if (!vm.input.contentEquals(s)) {
              vm.input = s.toString();
              vm.invalidate();
              dismissConfirmation();
              suggest();
            }
            input.setError(
                s.toString().codePointCount(0, s.length()) > 4000 ? "最多 4000 个字符" : null);
            view.findViewById(R.id.lookup_clear)
                .setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
          }

          public void afterTextChanged(Editable e) {}
        });
    view.findViewById(R.id.lookup_clear)
        .setVisibility(vm.input.isEmpty() ? View.GONE : View.VISIBLE);
    view.findViewById(R.id.lookup_clear)
        .setOnClickListener(
            v -> {
              input.setText("");
              input.requestFocus();
            });
    View search = view.findViewById(R.id.lookup_submit);
    search.setOnClickListener(v -> submit());
    input.setOnEditorActionListener(
        (v, action, event) -> {
          if (action == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
            if (search.isEnabled()) search.performClick();
            return true;
          }
          return false;
        });
    view.findViewById(R.id.lookup_retry).setOnClickListener(v -> submit());
    view.findViewById(R.id.lookup_exit)
        .setOnClickListener(
            v -> {
              hideKeyboard();
              requireActivity().getOnBackPressedDispatcher().onBackPressed();
            });
    view.findViewById(R.id.lookup_cancel).setOnClickListener(v -> vm.stop());
    view.findViewById(R.id.lookup_copy)
        .setOnClickListener(
            v -> {
              UiState<String> result = vm.result.getValue();
              if (result != null && result.status == UiState.Status.SUCCESS) {
                ClipboardManager clipboard =
                    (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("译文", result.data));
                Toast.makeText(requireContext(), "已复制", Toast.LENGTH_SHORT).show();
              }
            });
    vm.result.observe(
        getViewLifecycleOwner(),
        value -> {
          boolean loading = value != null && value.status == UiState.Status.LOADING;
          boolean success = value != null && value.status == UiState.Status.SUCCESS;
          boolean error = value != null && value.status == UiState.Status.ERROR;
          view.findViewById(R.id.lookup_loading).setVisibility(loading ? View.VISIBLE : View.GONE);
          view.findViewById(R.id.lookup_cancel).setVisibility(loading ? View.VISIBLE : View.GONE);
          view.findViewById(R.id.lookup_output_panel)
              .setVisibility(success || error ? View.VISIBLE : View.GONE);
          view.findViewById(R.id.lookup_copy).setVisibility(success ? View.VISIBLE : View.GONE);
          view.findViewById(R.id.lookup_retry).setVisibility(error ? View.VISIBLE : View.GONE);
          ((TextView) view.findViewById(R.id.lookup_result))
              .setText(value == null ? "" : success ? DictionaryText.format(DictionaryText.chineseOnly(value.data)) : value.message);
          boolean demo = vm.submitted != null && vm.submitted.binding.demo;
          TextView label = view.findViewById(R.id.lookup_result_label);
          boolean dictionary=vm.submitted!=null && vm.submitted.request.getPurpose()==com.example.bilingualreader.contract.translation.TranslationBatchRequest.Purpose.DICTIONARY;
          label.setText(demo?"模拟译文，非真实翻译":"词典释义 · 按来源词性分组");
          label.setVisibility(success && (demo || dictionary) ? View.VISIBLE : View.GONE);
          view.findViewById(R.id.lookup_submit).setEnabled(!loading);
        });
    suggest();
    if (vm.input.equals(analyzedText) && vm.direction == analyzedDirection && analyzedCandidates != null)
      showMorphology(view, analyzedText, analyzedLanguage, analyzedCandidates);
  }

  private void bindLanguageButtons(View view) {
    TextView button = view.findViewById(R.id.lookup_language);
    String[] labels = {"自动", "英文", "日文", "韩文"};
    String[] shortLabels = {"自", "英", "日", "韩"};
    int[] modes = {LookupQuery.AUTO, LookupQuery.EN_TO_ZH, LookupQuery.JA_TO_ZH, LookupQuery.KO_TO_ZH};
    int selected = 0;
    for (int i = 0; i < modes.length; i++) if (modes[i] == vm.direction) selected = i;
    button.setText(shortLabels[selected]);
    button.setContentDescription("查询语言，" + labels[selected]);
    button.setOnClickListener(v -> {
      int checked = 0;
      for (int i = 0; i < modes.length; i++) if (modes[i] == vm.direction) checked = i;
      new MaterialAlertDialogBuilder(requireContext())
          .setTitle("查询语言")
          .setSingleChoiceItems(labels, checked, (dialog, position) -> {
            if (vm.direction != modes[position]) {
              vm.direction = modes[position];
              vm.invalidate();
              input.setError(null);
              button.setText(shortLabels[position]);
              button.setContentDescription("查询语言，" + labels[position]);
              suggest();
            }
            dialog.dismiss();
          }).show();
    });
  }
  private void dismissConfirmation() {
    // Queries start directly when explicitly submitted; no second confirmation dialog.
  }

  private boolean dictionaryInput(){
    return (vm.direction == LookupQuery.AUTO || vm.direction == LookupQuery.EN_TO_ZH || vm.direction == LookupQuery.JA_TO_ZH || vm.direction == LookupQuery.KO_TO_ZH)
        && vm.input.trim().matches("[A-Za-z]+(?:[ '-][A-Za-z]*)*") && vm.input.trim().length()<=100;
  }

  private void suggest(){
    suggestionsHandler.removeCallbacksAndMessages(null);
    if(suggestionsTask!=null)suggestionsTask.cancel(true);
    long generation=++suggestionsGeneration;
    View view=getView();if(view==null)return;
    LinearLayout list=view.findViewById(R.id.lookup_suggestions);list.removeAllViews();
    TextView status=view.findViewById(R.id.lookup_suggestion_status);
    status.setVisibility(View.GONE);
    view.findViewById(R.id.lookup_empty_hint).setVisibility(vm.input.trim().isEmpty() ? View.VISIBLE : View.GONE);
    if(!dictionaryInput())return;
    status.setText("正在查找候选词…");status.setVisibility(View.VISIBLE);
    suggestionsHandler.postDelayed(()->{
      if(getView()!=view)return;
      suggestionsTask=LocalDictionary.search(requireContext(),vm.input,entries->{
        if(getView()!=view || generation!=suggestionsGeneration)return;
        status.setText(entries.isEmpty()?"未找到前缀匹配，点击搜索可查询当前输入":"点击单词查看释义");
        for(LocalDictionary.Entry entry:entries){
          LinearLayout row=new LinearLayout(requireContext());row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,16,0,16);
          TextView word=new TextView(requireContext());word.setText(entry.word);word.setTextSize(18);word.setTypeface(null,android.graphics.Typeface.BOLD);word.setTextColor(input.getCurrentTextColor());
          word.setMaxWidth((int)(getResources().getDisplayMetrics().widthPixels*.45));
          TextView meaning=new TextView(requireContext());meaning.setText(entry.meaning.replace('\n',' '));meaning.setTextSize(15);meaning.setTextColor(getResources().getColor(R.color.muted,null));meaning.setMaxLines(2);meaning.setEllipsize(android.text.TextUtils.TruncateAt.END);meaning.setPadding(16,0,0,0);
          row.addView(word,new LinearLayout.LayoutParams(-2,-2));row.addView(meaning,new LinearLayout.LayoutParams(0,-2,1));
          row.setMinimumHeight((int)(64*getResources().getDisplayMetrics().density));row.setBackgroundResource(android.R.drawable.list_selector_background);
          row.setFocusable(true);row.setContentDescription(entry.word+"，"+entry.meaning);row.setOnClickListener(v->{hideKeyboard();host().openWord(entry.word);});list.addView(row);
        }
      },message->{if(getView()==view && generation==suggestionsGeneration)status.setText(message);});
    },180);
  }

  private void hideKeyboard() {
    if (input != null)
      ((InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE))
          .hideSoftInputFromWindow(input.getWindowToken(), 0);
  }

  private void submit() {
    input.setError(null);
    try {
      int direction = LookupQuery.searchDirection(vm.input, vm.direction);
      LookupViewModel.Snapshot snapshot = vm.prepare(direction);
      if(snapshot.request.getPurpose()==com.example.bilingualreader.contract.translation.TranslationBatchRequest.Purpose.DICTIONARY) {
        hideKeyboard();host().openWord(vm.input.trim());return;
      }
      String sourceLanguage = snapshot.request.getSourceLanguage();
      if (sourceLanguage.matches("ja|ko")) {
        analyzeLookup(snapshot, sourceLanguage);
        return;
      }
      if (snapshot.request.getTargetLanguage().matches("ja|ko")) {
        hideKeyboard();
        host().openLookupDetail(vm.input, direction);
        return;
      }
      if (!snapshot.binding.demo) {
        if (graph().translationConfig != null)
          graph()
              .translationConfig
              .validate(graph().translationConfig.mode(), graph().translationConfig.endpoint());
      }
      start(snapshot);
    } catch (AppException e) {
      input.setError(e.getUserMessage());
    }
  }

  private void analyzeLookup(LookupViewModel.Snapshot snapshot, String language) {
    View view = requireView();
    String query = vm.input;
    int direction = vm.direction;
    hideKeyboard();
    if (suggestionsTask != null) suggestionsTask.cancel(true);
    long generation = ++suggestionsGeneration;
    TextView status = view.findViewById(R.id.lookup_suggestion_status);
    status.setText("正在分析词形…");
    status.setVisibility(View.VISIBLE);
    suggestionsTask = MORPHOLOGY.submit(() -> {
      List<EastAsianLookup.Candidate> candidates;
      try {
        candidates = EastAsianLookup.analyze(query.trim(), language);
      } catch (RuntimeException | LinkageError unavailable) {
        android.util.Log.w("Lookup", "Morphology unavailable", unavailable);
        candidates = java.util.Collections.emptyList();
      }
      List<EastAsianLookup.Candidate> result = candidates;
      suggestionsHandler.post(() -> {
        if (getView() != view || generation != suggestionsGeneration) return;
        analyzedText = query;
        analyzedDirection = direction;
        analyzedLanguage = language;
        analyzedCandidates = result;
        showMorphology(view, query, language, result);
        start(snapshot);
      });
    });
  }

  private void showMorphology(View view, String query, String language,
      List<EastAsianLookup.Candidate> candidates) {
    LinearLayout list = view.findViewById(R.id.lookup_suggestions);
    TextView status = view.findViewById(R.id.lookup_suggestion_status);
    View output = view.findViewById(R.id.lookup_output_panel);
    LinearLayout parent = (LinearLayout) list.getParent();
    boolean wordsFirst = EastAsianLookup.preferCandidates(query.trim(), candidates);
    parent.removeView(status);
    parent.removeView(list);
    int index = wordsFirst ? parent.indexOfChild(view.findViewById(R.id.lookup_loading))
        : parent.indexOfChild(output) + 1;
    parent.addView(status, index);
    parent.addView(list, index + 1);
    list.removeAllViews();
    status.setText("词条候选");
    status.setVisibility(candidates.isEmpty() ? View.GONE : View.VISIBLE);
    int direction = "ja".equals(language) ? LookupQuery.JA_TO_ZH : LookupQuery.KO_TO_ZH;
    for (EastAsianLookup.Candidate candidate : candidates) {
      TextView row = new TextView(requireContext(), null, 0, R.style.HomeRow);
      row.setText(candidate.headword + (candidate.headword.equals(candidate.surface)
          ? "" : "   ·   原文 " + candidate.surface) + "   ›");
      row.setFocusable(true);
      row.setOnClickListener(v -> host().openLookupDetail(candidate.headword, direction));
      list.addView(row);
    }
  }

  private void start(LookupViewModel.Snapshot snapshot) {
    ((InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE))
        .hideSoftInputFromWindow(input.getWindowToken(), 0);
    input.clearFocus();
    vm.translate(snapshot);
  }

  @Override
  public void onResume() {
    super.onResume();
    requireActivity().findViewById(R.id.toolbar).setVisibility(View.GONE);
    if (vm.input.isEmpty()) input.requestFocus();
  }

  @Override
  public void onStop() {
    dismissConfirmation();
    requireActivity().findViewById(R.id.toolbar).setVisibility(View.VISIBLE);
    if (!requireActivity().isChangingConfigurations()) vm.stop();
    super.onStop();
  }

  @Override
  public void onDestroyView() {
    suggestionsGeneration++;
    suggestionsHandler.removeCallbacksAndMessages(null);
    if(suggestionsTask!=null)suggestionsTask.cancel(true);
    input = null;
    super.onDestroyView();
  }
}
