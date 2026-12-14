package com.example.bilingualreader.ui.home;

import android.content.Context;
import android.net.Uri;
import com.example.bilingualreader.contract.model.Book;
import com.example.bilingualreader.di.AppContainer;
import java.io.*;

/** Uses the normal importer, including hash deduplication and reading progress. */
public final class ReadingSample {
  private ReadingSample() {}

  public static Book open(Context context, AppContainer graph) throws Exception {
    File file = new File(context.getCacheDir(), "A Little Time for Yourself.txt");
    try (InputStream input = context.getAssets().open("first_read.txt");
         OutputStream output = new FileOutputStream(file)) {
      byte[] buffer = new byte[4096];
      int count;
      while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
    }
    return graph.books.importBook(Uri.fromFile(file)).getBook();
  }
}
