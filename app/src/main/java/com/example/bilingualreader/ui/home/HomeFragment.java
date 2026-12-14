package com.example.bilingualreader.ui.home;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.annotation.*;
import androidx.lifecycle.*;
import com.example.bilingualreader.R;
import com.example.bilingualreader.ui.BaseFragment;
import com.example.bilingualreader.ui.reader.ReaderLocalStore;
import com.example.bilingualreader.viewmodel.*;
import java.util.Locale;

public final class HomeFragment extends BaseFragment {
  private HomeViewModel vm;
  private String coverPath;

  public HomeFragment() {
    super(R.layout.fragment_home);
  }

  @Override
  public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
    super.onViewCreated(view, state);
    vm =
        new ViewModelProvider(
                this,
                new ViewModelProvider.Factory() {
                  @NonNull
                  public <T extends ViewModel> T create(@NonNull Class<T> type) {
                    return type.cast(new HomeViewModel(graph(), requireContext()));
                  }
                })
            .get(HomeViewModel.class);
    BookshelfViewModel library = models().get(BookshelfViewModel.class);
    library.books.observe(
        getViewLifecycleOwner(),
        s -> {
          if (s.data != null) vm.books(s.data);
        });
    view.findViewById(R.id.home_lookup).setOnClickListener(v -> host().openLookup());
    view.findViewById(R.id.home_sample).setOnClickListener(v -> vm.openSample(requireContext()));
    view.findViewById(R.id.home_import).setOnClickListener(v -> host().openBookImport());
    vm.sample.observe(getViewLifecycleOwner(), result -> {
      boolean busy = result != null && result.status == UiState.Status.LOADING;
      view.findViewById(R.id.home_sample).setEnabled(!busy);
      ((TextView) view.findViewById(R.id.home_sample)).setText(busy ? "正在准备短文…" : "开始阅读这篇短文");
      if (result == null || busy) return;
      vm.sample.setValue(null);
      if (result.status == UiState.Status.SUCCESS)
        host().openReader(result.data.getBookId(), result.data.getTitle(), null, null);
      else Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show();
    });
    view.findViewById(R.id.home_library).setOnClickListener(v -> host().openBookshelf(false));
    view.findViewById(R.id.home_videos).setOnClickListener(v -> host().openVideoLibrary());
    view.findViewById(R.id.home_video)
        .setOnClickListener(
            v -> {
              HomeViewModel.Summary s = vm.summary.getValue();
              if (s != null && s.video.videoUri != null) host().openVideoProject(s.video.videoUri);
              else host().openVideoLibrary();
            });
    view.findViewById(R.id.home_book)
        .setOnClickListener(
            v -> {
              HomeViewModel.Summary s = vm.summary.getValue();
              if (s != null && s.book != null)
                host().openReader(s.book.getBookId(), s.book.getTitle(), null, null);
              else host().openBookshelf(false);
            });
    vm.summary.observe(
        getViewLifecycleOwner(),
        s -> {
          boolean hasBook = s.book != null;
          boolean hasVideo = s.video.videoUri != null;
          view.findViewById(R.id.home_continue_heading).setVisibility(hasBook || hasVideo ? View.VISIBLE : View.GONE);
          view.findViewById(R.id.home_book).setVisibility(hasBook ? View.VISIBLE : View.GONE);
          view.findViewById(R.id.home_video).setVisibility(hasVideo ? View.VISIBLE : View.GONE);
          view.findViewById(R.id.home_welcome).setVisibility(hasBook || hasVideo ? View.GONE : View.VISIBLE);
          ((TextView) view.findViewById(R.id.home_intro)).setText(hasBook || hasVideo
              ? "从上次停下的地方，继续一点点。" : "从一个故事，开始走近另一种语言。");
          showBookCover(view, s.book == null ? null : s.book.getCoverPath());
          ((TextView) view.findViewById(R.id.home_book_title))
              .setText(s.book == null ? "还没有阅读记录" : s.book.getTitle());
          ((TextView) view.findViewById(R.id.home_book_position))
              .setText(s.book == null ? "" : s.chapter);
          ((TextView) view.findViewById(R.id.home_book_action))
              .setText(s.book == null ? "打开书架 →" : "继续阅读 →");
          android.content.SharedPreferences prefs =
              new ReaderLocalStore(requireContext()).preferences();
          ProgressBar progress = view.findViewById(R.id.home_book_progress);
          boolean has = s.book != null && prefs.contains("progress:" + s.book.getBookId());
          progress.setVisibility(has ? View.VISIBLE : View.GONE);
          if (has)
            progress.setProgress(
                Math.max(0, Math.min(100, prefs.getInt("progress:" + s.book.getBookId(), 0))));
          boolean video = s.video.videoUri != null;
          ((TextView) view.findViewById(R.id.home_video_title))
              .setText(
                  video ? (s.video.videoName == null ? "上次的视频" : s.video.videoName) : "还没有观看记录");
          long seconds = s.video.positionMs / 1000;
          ((TextView) view.findViewById(R.id.home_video_position))
              .setText(
                  s.warning != null
                      ? "记录暂时无法读取，可重新选择视频"
                      : video
                          ? String.format(Locale.CHINA, "看到 %02d:%02d", seconds / 60, seconds % 60)
                          : "");
          ((TextView) view.findViewById(R.id.home_video_action))
              .setText(video ? "继续观看 →" : "打开视频 →");
        });
  }

  private void showBookCover(View root, String path) {
    ImageView cover = root.findViewById(R.id.home_book_cover);
    if (java.util.Objects.equals(coverPath, path)) return;
    coverPath = path;
    cover.setImageResource(R.drawable.ic_home_library);
    if (path == null || path.isEmpty()) return;
    graph().io.execute(() -> {
      android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
      options.inJustDecodeBounds = true;
      android.graphics.BitmapFactory.decodeFile(path, options);
      options.inSampleSize = 1;
      while (options.outWidth / options.inSampleSize > 288
          || options.outHeight / options.inSampleSize > 384) options.inSampleSize *= 2;
      options.inJustDecodeBounds = false;
      android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(path, options);
      if (bitmap == null) return;
      new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
        if (getView() == root && path.equals(coverPath)) cover.setImageBitmap(bitmap);
        else bitmap.recycle();
      });
    });
  }

  @Override public void onDestroyView() {
    coverPath = null;
    super.onDestroyView();
  }

  @Override
  public void onResume() {
    super.onResume();
    host().page("轻阅", false);
    if (vm != null) vm.refresh();
  }
}
